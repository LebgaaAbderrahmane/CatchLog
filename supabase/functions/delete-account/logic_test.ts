import { decideAccountDeletion, bearerToken } from "./logic.ts";

function assert(condition: boolean, message: string): void {
  if (!condition) throw new Error(message);
}

Deno.test("bearerToken requires a non-empty Bearer token", () => {
  assert(bearerToken(null) === null, "null header");
  assert(bearerToken("Basic abc") === null, "non-bearer header");
  assert(bearerToken("Bearer   ") === null, "blank bearer");
  assert(bearerToken("Bearer token-123") === "token-123", "valid bearer");
});

Deno.test("owners and unassigned users may delete", () => {
  assert(decideAccountDeletion({ role: "OWNER" }, 0).allow, "owner");
  assert(decideAccountDeletion({ role: null }, 0).allow, "unassigned");
  assert(decideAccountDeletion(null, 0).allow, "missing profile");
});

Deno.test("captain deletion is blocked by open trips", () => {
  const decision = decideAccountDeletion({ role: "CAPTAIN" }, 2);
  assert(!decision.allow, "must block");
  if (!decision.allow) {
    assert(decision.status === 409, "status");
    assert(decision.error === "open_trips_exist", "error");
  }
  assert(decideAccountDeletion({ role: "CAPTAIN" }, 0).allow, "no open trips");
});
