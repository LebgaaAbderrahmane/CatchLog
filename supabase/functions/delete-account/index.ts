import { createClient } from "npm:@supabase/supabase-js@2";
import { bearerToken, decideAccountDeletion } from "./logic.ts";

const allowedOrigin = Deno.env.get("ALLOWED_ORIGIN");
const corsHeaders: Record<string, string> = {};
if (allowedOrigin) {
  corsHeaders["Access-Control-Allow-Origin"] = allowedOrigin;
  corsHeaders["Vary"] = "Origin";
}

function json(
  body: unknown,
  status: number,
  extraHeaders: Record<string, string> = {},
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      ...corsHeaders,
      ...extraHeaders,
    },
  });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    if (!allowedOrigin) return new Response(null, { status: 403 });
    return new Response(null, {
      status: 204,
      headers: {
        ...corsHeaders,
        "Access-Control-Allow-Headers": "authorization, apikey, content-type",
        "Access-Control-Allow-Methods": "POST, OPTIONS",
      },
    });
  }
  if (req.method !== "POST") {
    return json({ error: "method_not_allowed" }, 405, { Allow: "POST, OPTIONS" });
  }

  const token = bearerToken(req.headers.get("Authorization"));
  if (!token) return json({ error: "authentication_required" }, 401);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceKey) {
    return json({ error: "server_not_configured" }, 500);
  }

  const admin = createClient(supabaseUrl, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data: userData, error: userError } = await admin.auth.getUser(token);
  if (userError || !userData.user) {
    return json({ error: "authentication_required" }, 401);
  }
  const userId = userData.user.id;

  const { data: profile, error: profileError } = await admin
    .from("profiles")
    .select("role, business_id")
    .eq("id", userId)
    .maybeSingle();
  if (profileError) return json({ error: "account_deletion_failed" }, 500);

  let openTripCount = 0;
  if (profile?.role === "CAPTAIN") {
    const { count, error: tripError } = await admin
      .from("trips")
      .select("id", { count: "exact", head: true })
      .eq("captain_id", userId)
      .in("status", ["DRAFT", "ACTIVE"]);
    if (tripError) return json({ error: "account_deletion_failed" }, 500);
    openTripCount = count ?? 0;
  }

  const decision = decideAccountDeletion(profile, openTripCount);
  if (!decision.allow) {
    return json({ error: decision.error }, decision.status);
  }

  // GoTrue deletes auth.users in one DB transaction; FK cascades/set-null and
  // CL-026/CL-014 triggers atomically clean Owner business data, unassign
  // Captains, or preserve submitted Captain history snapshots.
  const { error: deleteError } = await admin.auth.admin.deleteUser(userId);
  if (deleteError) {
    const message = String(deleteError.message ?? "");
    if (
      message.includes("trips_captain_required_when_open") ||
      message.includes("captain_immutable") ||
      message.includes("23514") ||
      message.includes("23503")
    ) {
      return json({ error: "open_trips_exist" }, 409);
    }
    return json({ error: "account_deletion_failed" }, 500);
  }

  return json({ deleted: true }, 200);
});
