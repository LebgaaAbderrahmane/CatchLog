import base64, hashlib, hmac, json, time, urllib.request, urllib.error, sys

BASE = "http://127.0.0.1:3000"
SECRET = b"super-secret-jwt-token-with-at-least-32-characters-long"
OWNER_A = "00000000-0000-0000-0000-0000000000a1"
CAP_A1 = "00000000-0000-0000-0000-0000000000c1"
CAP_A2 = "00000000-0000-0000-0000-0000000000c2"
OWNER_B = "00000000-0000-0000-0000-0000000000b1"
CAP_B1 = "00000000-0000-0000-0000-0000000000b2"
CAP_U = "00000000-0000-0000-0000-0000000000d1"
BUS_A = "10000000-0000-0000-0000-0000000000a1"
V_A1 = "30000000-0000-0000-0000-0000000000a1"
V_A2 = "30000000-0000-0000-0000-0000000000a2"
V_A3 = "30000000-0000-0000-0000-0000000000a3"
V_A4 = "30000000-0000-0000-0000-0000000000a4"
V_B1 = "30000000-0000-0000-0000-0000000000b1"
T_DRAFT1 = "40000000-0000-0000-0000-0000000000a1"
T_ACTIVE1 = "40000000-0000-0000-0000-0000000000a2"
T_SUBMITTED1 = "40000000-0000-0000-0000-0000000000a3"
T_DRAFT2 = "40000000-0000-0000-0000-0000000000a4"
T_DELETED = "40000000-0000-0000-0000-0000000000a5"
T_B1 = "40000000-0000-0000-0000-0000000000b1"
C_DRAFT1 = "50000000-0000-0000-0000-0000000000a1"

def b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()

def token(sub=None, role="authenticated"):
    header = b64(json.dumps({"alg":"HS256","typ":"JWT"}, separators=(",",":")).encode())
    payload = {"role": role, "exp": int(time.time()) + 3600}
    if sub: payload["sub"] = sub
    body = b64(json.dumps(payload, separators=(",",":")).encode())
    sig = b64(hmac.new(SECRET, f"{header}.{body}".encode(), hashlib.sha256).digest())
    return f"{header}.{body}.{sig}"

def req(method, path, sub=None, role="authenticated", payload=None, prefer=None):
    headers = {}
    if role is not None:
        headers["Authorization"] = "Bearer " + token(sub, role)
    if payload is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(payload).encode()
    else:
        data = None
    if prefer: headers["Prefer"] = prefer
    r = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(r) as resp:
            raw = resp.read().decode()
            return resp.status, (json.loads(raw) if raw else None), raw
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        return e.code, None, raw

def expect(cond, msg):
    if not cond:
        raise AssertionError(msg)

def is_error(status, raw, fragment):
    expect(status >= 400, f"expected error containing {fragment!r}, got {status} {raw[:300]}")
    expect(fragment.lower() in raw.lower(), f"expected fragment {fragment!r} in {raw[:300]}")

# --- reads / scoping
s, data, raw = req("GET", "/vessels?select=id", sub=OWNER_A)
expect(s == 200 and len(data) == 4, f"Owner A vessels: {s} {raw[:200]}")
expect(all(x["id"] != V_B1 for x in data), "Owner A saw Business B vessel")

s, data, raw = req("GET", "/trips?select=id", sub=OWNER_A)
expect(s == 200 and len(data) == 5, f"Owner A trips: {s} {raw[:200]}")

s, data, raw = req("GET", "/trips?select=id", sub=CAP_A1)
expect(s == 200 and len(data) == 4 and all(x["id"] != T_DRAFT2 and x["id"] != T_B1 for x in data), f"Captain A1 trips: {s} {raw[:200]}")

s, data, raw = req("GET", "/trips?select=id", sub=CAP_A2)
expect(s == 200 and [x["id"] for x in data] == [T_DRAFT2], f"Captain A2 trips: {s} {raw[:200]}")

s, data, raw = req("GET", "/catch_entries?select=id", sub=CAP_A1)
expect(s == 200 and len(data) == 4, f"Captain A1 catches: {s} {raw[:200]}")

s, data, raw = req("GET", "/trips?select=id", sub=CAP_B1)
expect(s == 200 and [x["id"] for x in data] == [T_B1], f"Captain B1 trips: {s} {raw[:200]}")

s, data, raw = req("GET", "/vessels?select=id", sub=OWNER_B)
expect(s == 200 and [x["id"] for x in data] == [V_B1], f"Owner B vessels: {s} {raw[:200]}")

s, data, raw = req("GET", "/trips?select=id", sub=CAP_U)
expect(s == 200 and data == [], f"Unassigned trips: {s} {raw[:200]}")

s, data, raw = req("GET", "/vessels?select=id", sub=CAP_U)
expect(s == 200 and data == [], f"Unassigned vessels: {s} {raw[:200]}")

s, data, raw = req("GET", "/captain_invites?select=code", sub=OWNER_A)
expect(s == 200 and len(data) == 1, f"Owner A invites: {s} {raw[:200]}")
s, data, raw = req("GET", "/captain_invites?select=code", sub=CAP_A1)
expect(s == 200 and data == [], f"Captain invites leak: {s} {raw[:200]}")
s, data, raw = req("GET", "/captain_invites?select=code", sub=OWNER_B)
expect(s == 200 and len(data) == 1, f"Owner B invites: {s} {raw[:200]}")

# --- anon denial
s, data, raw = req("GET", "/vessels?select=id", role="anon")
is_error(s, raw, "permission denied")
s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A3}", role="anon", payload={"name":"ansi"})
is_error(s, raw, "permission denied")

# --- Owner vessel management / guard / tombstone
s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A2}", sub=OWNER_A, payload={"name":"PostgREST Vessel"}, prefer="return=representation")
expect(s == 200 and len(data) == 1 and data[0]["name"] == "PostgREST Vessel", f"Owner vessel patch: {s} {raw[:200]}")

s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A1}", sub=OWNER_A, payload={"deleted_at":"2026-12-20T12:00:00Z"})
is_error(s, raw, "vessel_in_use")

s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A3}", sub=OWNER_A, payload={"deleted_at":"2026-12-20T12:00:00Z"}, prefer="return=representation")
expect(s == 200 and len(data) == 1 and data[0]["deleted_at"] is not None, f"Owner vessel tombstone: {s} {raw[:200]}")
s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A3}", sub=OWNER_A, payload={"notes":"mutate"})
is_error(s, raw, "tombstone_immutable")
s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A3}", sub=OWNER_A, payload={"deleted_at":None})
is_error(s, raw, "tombstone_immutable")
s, data, raw = req("DELETE", f"/vessels?id=eq.{V_A3}", sub=OWNER_A)
is_error(s, raw, "permission denied")

# Captain cannot write vessels; hidden rows affect 0 rows
s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A1}", sub=CAP_A1, payload={"name":"Captain Rename"}, prefer="return=representation")
expect(s == 200 and data == [], f"Captain vessel patch should affect 0 rows: {s} {raw[:200]}")
s, data, raw = req("POST", "/vessels", sub=CAP_A1, payload={"business_id": BUS_A, "name":"Captain Vessel"})
is_error(s, raw, "row-level security")
s, data, raw = req("PATCH", f"/vessels?id=eq.{V_A1}", sub=OWNER_B, payload={"name":"Owner B Hack"}, prefer="return=representation")
expect(s == 200 and data == [], f"Owner B cross vessel patch: {s} {raw[:200]}")

# --- Trip lifecycle / tampering via HTTP
s, data, raw = req("PATCH", f"/trips?id=eq.{T_DRAFT1}", sub=CAP_A1, payload={"notes":"postgrest edit"}, prefer="return=representation")
expect(s == 200 and len(data) == 1 and data[0]["notes"] == "postgrest edit", f"Captain draft edit: {s} {raw[:200]}")
s, data, raw = req("PATCH", f"/trips?id=eq.{T_DRAFT1}", sub=CAP_A2, payload={"notes":"other captain"}, prefer="return=representation")
expect(s == 200 and data == [], f"Other captain trip patch: {s} {raw[:200]}")
s, data, raw = req("PATCH", f"/trips?id=eq.{T_SUBMITTED1}", sub=CAP_A1, payload={"notes":"hack"})
is_error(s, raw, "submitted_trip_immutable")
s, data, raw = req("PATCH", f"/trips?id=eq.{T_SUBMITTED1}", sub=CAP_A1, payload={"status":"ACTIVE"})
is_error(s, raw, "submitted_trip_immutable")
s, data, raw = req("PATCH", f"/trips?id=eq.{T_ACTIVE1}", sub=CAP_A1, payload={"status":"SUBMITTED"})
is_error(s, raw, "submission_requires_entries")
s, data, raw = req("PATCH", f"/trips?id=eq.{T_DRAFT1}", sub=OWNER_A, payload={"notes":"owner hack"}, prefer="return=representation")
expect(s == 200 and data == [], f"Owner trip patch: {s} {raw[:200]}")

s, data, raw = req("POST", "/trips", sub=CAP_A1, payload={
    "business_id": BUS_A, "trip_reference":"TR-20261220-0000F9", "vessel_id": V_A2,
    "captain_id": CAP_A1, "captain_name_snapshot":"Captain A1", "status":"DRAFT",
    "departure_at":"2026-12-20T12:00:00Z"
})
expect(s == 201, f"Captain valid trip insert: {s} {raw[:200]}")
s, data, raw = req("POST", "/trips", sub=CAP_A1, payload={
    "business_id": BUS_A, "trip_reference":"TR-20261220-0000FA", "vessel_id": V_A2,
    "captain_id": CAP_A1, "captain_name_snapshot":"Captain A1", "status":"ACTIVE",
    "departure_at":"2026-12-20T12:00:00Z"
})
is_error(s, raw, "row-level security")
s, data, raw = req("POST", "/trips", sub=CAP_A1, payload={
    "business_id": BUS_A, "trip_reference":"TR-20261220-0000FB", "vessel_id": V_A4,
    "captain_id": CAP_A1, "captain_name_snapshot":"Captain A1", "status":"DRAFT",
    "departure_at":"2026-12-20T12:00:00Z"
})
is_error(s, raw, "row-level security")

# --- Entry guards via HTTP
s, data, raw = req("POST", "/catch_entries", sub=CAP_A1, payload={
    "business_id": BUS_A, "trip_id": T_DRAFT1, "species":"Herring", "weight_grams": 500
})
expect(s == 201, f"Captain valid catch insert: {s} {raw[:200]}")
s, data, raw = req("POST", "/catch_entries", sub=CAP_A1, payload={
    "business_id": BUS_A, "trip_id": T_SUBMITTED1, "species":"Hack", "weight_grams": 500
})
is_error(s, raw, "row-level security")
s, data, raw = req("POST", "/catch_entries", sub=CAP_A1, payload={
    "business_id": BUS_A, "trip_id": T_DRAFT2, "species":"Other", "weight_grams": 500
})
is_error(s, raw, "row-level security")
s, data, raw = req("PATCH", f"/catch_entries?id=eq.{C_DRAFT1}", sub=CAP_A1, payload={"notes":"fresh"}, prefer="return=representation")
expect(s == 200 and len(data) == 1 and data[0]["notes"] == "fresh", f"Captain catch edit: {s} {raw[:200]}")
s, data, raw = req("PATCH", f"/catch_entries?id=eq.{C_DRAFT1}", sub=CAP_A1, payload={"trip_id": T_ACTIVE1})
is_error(s, raw, "immutable_field")
s, data, raw = req("PATCH", f"/catch_entries?id=eq.50000000-0000-0000-0000-0000000000a3", sub=CAP_A1, payload={"notes":"submitted hack"})
is_error(s, raw, "submitted_entry_immutable")
s, data, raw = req("DELETE", f"/catch_entries?id=eq.{C_DRAFT1}", sub=CAP_A1)
is_error(s, raw, "permission denied")

# --- Profiles / invite RPC boundaries via HTTP
s, data, raw = req("PATCH", f"/profiles?id=eq.{OWNER_A}", sub=OWNER_A, payload={"full_name":"Owner A PostgREST"}, prefer="return=representation")
expect(s == 200 and len(data) == 1 and data[0]["full_name"] == "Owner A PostgREST", f"Owner profile edit: {s} {raw[:200]}")
s, data, raw = req("PATCH", f"/profiles?id=eq.{OWNER_A}", sub=OWNER_A, payload={"role":"CAPTAIN"})
is_error(s, raw, "permission denied")
s, data, raw = req("PATCH", f"/profiles?id=eq.{OWNER_A}", sub=CAP_A1, payload={"full_name":"cross"}, prefer="return=representation")
expect(s == 200 and data == [], f"Cross profile patch: {s} {raw[:200]}")

s, data, raw = req("POST", "/rpc/create_captain_invite", sub=OWNER_A, payload={})
expect(s == 200 and data.get("code", "").startswith("CL-"), f"Owner invite RPC: {s} {raw[:200]}")
s, data, raw = req("POST", "/rpc/create_captain_invite", sub=CAP_A1, payload={})
is_error(s, raw, "permission_denied")
s, data, raw = req("POST", "/rpc/create_captain_invite", role="anon", payload={})
is_error(s, raw, "permission denied")

print("CL026_POSTGREST_MATRIX_OK (all HTTP/JWT assertions passed)")
