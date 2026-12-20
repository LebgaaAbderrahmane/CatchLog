export interface ProfileRoleRow {
  role?: string | null;
  business_id?: string | null;
}

export type DeletionDecision =
  | { allow: true }
  | { allow: false; status: number; error: string };

export function bearerToken(header: string | null): string | null {
  if (!header) return null;
  const match = /^Bearer\s+(.+)$/i.exec(header.trim());
  const token = match?.[1]?.trim();
  return token ? token : null;
}

export function decideAccountDeletion(
  profile: ProfileRoleRow | null,
  openTripCount: number,
): DeletionDecision {
  if (profile?.role === "CAPTAIN" && openTripCount > 0) {
    return { allow: false, status: 409, error: "open_trips_exist" };
  }
  return { allow: true };
}
