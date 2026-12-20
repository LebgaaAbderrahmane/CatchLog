#!/usr/bin/env python3
"""Synthetic development seed for the linked CatchLog Supabase project.

DEVELOPMENT ONLY — never run against production customer data.
Requires environment variables:
  SUPABASE_URL                e.g. https://<ref>.supabase.co
  SUPABASE_SERVICE_ROLE_KEY   server/admin key; NEVER put this in Android or Git

The script is idempotent for the fixed demo emails/business ids: it removes the
previous demo fixtures through the Auth Admin API and recreates them. No keys
or tokens are printed. All users/data are synthetic test fixtures.
"""

import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone

DEMO_PASSWORD = "CatchLogDemo123!"

BUSINESS_A_ID = "10000000-0000-4000-8000-0000000000a1"
BUSINESS_B_ID = "10000000-0000-4000-8000-0000000000b1"

ACCOUNTS = [
    {
        "key": "owner_a",
        "email": "owner.a@catchlog.test",
        "full_name": "Owner A",
        "business_id": BUSINESS_A_ID,
        "role": "OWNER",
    },
    {
        "key": "captain_a",
        "email": "captain.a@catchlog.test",
        "full_name": "Captain A",
        "business_id": BUSINESS_A_ID,
        "role": "CAPTAIN",
    },
    {
        "key": "owner_b",
        "email": "owner.b@catchlog.test",
        "full_name": "Owner B",
        "business_id": BUSINESS_B_ID,
        "role": "OWNER",
    },
    {
        "key": "captain_b",
        "email": "captain.b@catchlog.test",
        "full_name": "Captain B",
        "business_id": BUSINESS_B_ID,
        "role": "CAPTAIN",
    },
]

URL = os.environ.get("SUPABASE_URL", "").strip().rstrip("/")
SERVICE_KEY = os.environ.get("SUPABASE_SERVICE_ROLE_KEY", "").strip()
if not URL or not SERVICE_KEY:
    print("Set SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY before running this dev seed.", file=sys.stderr)
    sys.exit(2)


def request(method, path, body=None, headers=None):
    data = None if body is None else json.dumps(body).encode("utf-8")
    req_headers = {
        "apikey": SERVICE_KEY,
        "Authorization": f"Bearer {SERVICE_KEY}",
        "Content-Type": "application/json",
        "Accept": "application/json",
    }
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(URL + path, data=data, headers=req_headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            raw = resp.read().decode("utf-8")
            return resp.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8")
        try:
            payload = json.loads(raw) if raw else None
        except Exception:
            payload = raw
        safe = json.dumps(payload) if isinstance(payload, (dict, list)) else str(payload)
        safe = safe.replace(SERVICE_KEY, "<redacted>")
        raise RuntimeError(f"{method} {path} failed ({exc.code}): {safe[:500]}") from None


def insert(table, rows):
    status, data = request(
        "POST",
        f"/rest/v1/{table}",
        rows,
        headers={"Prefer": "return=representation"},
    )
    if status not in (200, 201):
        raise RuntimeError(f"insert {table} failed: {status}")
    return data


def update(table, query, body):
    status, data = request(
        "PATCH",
        f"/rest/v1/{table}?{query}",
        body,
        headers={"Prefer": "return=representation"},
    )
    if status not in (200, 204):
        raise RuntimeError(f"update {table} failed: {status}")
    return data


def select(path):
    status, data = request("GET", path)
    if status != 200:
        raise RuntimeError(f"select {path} failed: {status}")
    return data


def delete_demo_users():
    # Delete fixed demo businesses first so their cascades remove trips and
    # entries before Auth users are removed. Deleting a Captain Auth user while
    # assigned DRAFT/ACTIVE trips exist is correctly rejected by the CL-026
    # captain_id lifecycle guard; fixture reset must not bypass that policy.
    request(
        "DELETE",
        f"/rest/v1/businesses?id=in.({BUSINESS_A_ID},{BUSINESS_B_ID})",
    )
    _, data = request("GET", "/auth/v1/admin/users?per_page=1000")
    users = data.get("users", data if isinstance(data, list) else [])
    demo_emails = {a["email"].lower() for a in ACCOUNTS}
    removed = 0
    for user in users:
        email = (user.get("email") or "").lower()
        if email in demo_emails:
            uid = user.get("id")
            status, _ = request("DELETE", f"/auth/v1/admin/users/{uid}")
            if status not in (200, 204, 404):
                raise RuntimeError(f"delete demo user failed: {status}")
            removed += 1
    return removed


def create_demo_users():
    ids = {}
    for account in ACCOUNTS:
        status, data = request(
            "POST",
            "/auth/v1/admin/users",
            {
                "email": account["email"],
                "password": DEMO_PASSWORD,
                "email_confirm": True,
                "user_metadata": {"full_name": account["full_name"]},
            },
        )
        if status not in (200, 201):
            raise RuntimeError(f"create user {account['email']} failed: {status}")
        ids[account["key"]] = data["id"]
    return ids


def iso(value):
    return value.astimezone(timezone.utc).isoformat()


def main():
    now = datetime(2026, 12, 20, 12, 0, tzinfo=timezone.utc)
    removed = delete_demo_users()
    ids = create_demo_users()

    insert(
        "businesses",
        [
            {
                "id": BUSINESS_A_ID,
                "owner_id": ids["owner_a"],
                "name": "Atlantic Fleet",
                "currency_code": "DZD",
            },
            {
                "id": BUSINESS_B_ID,
                "owner_id": ids["owner_b"],
                "name": "Harbor Trawlers",
                "currency_code": "MAD",
            },
        ],
    )
    insert(
        "profiles",
        [
            {
                "id": ids[a["key"]],
                "full_name": a["full_name"],
                "phone": None,
                "business_id": a["business_id"],
                "role": a["role"],
            }
            for a in ACCOUNTS
        ],
    )

    vessels = [
        {
            "id": "30000000-0000-4000-8000-0000000000a1",
            "business_id": BUSINESS_A_ID,
            "name": "Amira",
            "registration_number": "DZ-1042",
            "notes": "Primary coastal vessel",
        },
        {
            "id": "30000000-0000-4000-8000-0000000000a2",
            "business_id": BUSINESS_A_ID,
            "name": "Salam",
            "registration_number": "DZ-2098",
            "notes": "Small day boat",
        },
        {
            "id": "30000000-0000-4000-8000-0000000000b1",
            "business_id": BUSINESS_B_ID,
            "name": "Atlas",
            "registration_number": "MA-3105",
            "notes": "Harbor trawler",
        },
    ]
    insert("vessels", vessels)

    trips = [
        {
            "id": "40000000-0000-4000-8000-0000000000a1",
            "business_id": BUSINESS_A_ID,
            "trip_reference": "TR-20261218-A00001",
            "vessel_id": "30000000-0000-4000-8000-0000000000a1",
            "captain_id": ids["captain_a"],
            "captain_name_snapshot": "Captain A",
            "status": "DRAFT",
            "departure_at": iso(now - timedelta(days=2, hours=5)),
            "return_at": None,
            "general_area": "North Bank",
            "notes": "Draft trip prepared for the next outing.",
        },
        {
            "id": "40000000-0000-4000-8000-0000000000a2",
            "business_id": BUSINESS_A_ID,
            "trip_reference": "TR-20261219-A00002",
            "vessel_id": "30000000-0000-4000-8000-0000000000a2",
            "captain_id": ids["captain_a"],
            "captain_name_snapshot": "Captain A",
            "status": "DRAFT",
            "departure_at": iso(now - timedelta(days=1, hours=6)),
            "return_at": None,
            "general_area": "East Shelf",
            "notes": "Active trip with mixed costs and sales.",
        },
        {
            "id": "40000000-0000-4000-8000-0000000000a3",
            "business_id": BUSINESS_A_ID,
            "trip_reference": "TR-20261215-A00003",
            "vessel_id": "30000000-0000-4000-8000-0000000000a1",
            "captain_id": ids["captain_a"],
            "captain_name_snapshot": "Captain A",
            "status": "DRAFT",
            "departure_at": iso(now - timedelta(days=5, hours=4)),
            "return_at": iso(now - timedelta(days=4, hours=3)),
            "general_area": "Offshore Ridge",
            "notes": "Completed and submitted trip with full records.",
        },
        {
            "id": "40000000-0000-4000-8000-0000000000b1",
            "business_id": BUSINESS_B_ID,
            "trip_reference": "TR-20261219-B00001",
            "vessel_id": "30000000-0000-4000-8000-0000000000b1",
            "captain_id": ids["captain_b"],
            "captain_name_snapshot": "Captain B",
            "status": "DRAFT",
            "departure_at": iso(now - timedelta(days=1, hours=4)),
            "return_at": iso(now - timedelta(days=1, hours=1)),
            "general_area": "Harbor Channel",
            "notes": "Second business fixture for isolation testing.",
        },
    ]
    insert("trips", trips)

    insert(
        "catch_entries",
        [
            {
                "id": "50000000-0000-4000-8000-0000000000a1",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a1",
                "species": "Sardine",
                "weight_grams": 45000,
                "quality_grade": "A",
                "notes": "Morning catch",
            },
            {
                "id": "50000000-0000-4000-8000-0000000000a2",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a2",
                "species": "Mackerel",
                "weight_grams": 60000,
                "quality_grade": "A",
                "notes": None,
            },
            {
                "id": "50000000-0000-4000-8000-0000000000a3",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a3",
                "species": "Sardine",
                "weight_grams": 180000,
                "quality_grade": "A",
                "notes": "Main catch",
            },
            {
                "id": "50000000-0000-4000-8000-0000000000a4",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a3",
                "species": "Mackerel",
                "weight_grams": 95000,
                "quality_grade": "B",
                "notes": "Second species",
            },
            {
                "id": "50000000-0000-4000-8000-0000000000b1",
                "business_id": BUSINESS_B_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000b1",
                "species": "Anchovy",
                "weight_grams": 70000,
                "quality_grade": "A",
                "notes": None,
            },
        ],
    )
    insert(
        "expenses",
        [
            {
                "id": "60000000-0000-4000-8000-0000000000a1",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a2",
                "category": "FUEL",
                "amount_minor": 350000,
                "note": "Diesel",
                "incurred_at": iso(now - timedelta(hours=28)),
            },
            {
                "id": "60000000-0000-4000-8000-0000000000a2",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a3",
                "category": "FUEL",
                "amount_minor": 750000,
                "note": "Diesel for offshore trip",
                "incurred_at": iso(now - timedelta(days=5, hours=3)),
            },
            {
                "id": "60000000-0000-4000-8000-0000000000a3",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a3",
                "category": "ICE",
                "amount_minor": 120000,
                "note": "Ice boxes",
                "incurred_at": iso(now - timedelta(days=5, hours=2)),
            },
            {
                "id": "60000000-0000-4000-8000-0000000000a4",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a3",
                "category": "BAIT",
                "amount_minor": 85000,
                "note": "Bait",
                "incurred_at": iso(now - timedelta(days=5, hours=2, minutes=30)),
            },
            {
                "id": "60000000-0000-4000-8000-0000000000b1",
                "business_id": BUSINESS_B_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000b1",
                "category": "OTHER",
                "amount_minor": 90000,
                "note": "Minor repair",
                "incurred_at": iso(now - timedelta(hours=30)),
            },
        ],
    )
    insert(
        "sales",
        [
            {
                "id": "70000000-0000-4000-8000-0000000000a1",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a2",
                "species": "Mackerel",
                "weight_grams": 50000,
                "buyer_name": "Harbor Market",
                "total_amount_minor": 1500000,
                "sold_at": iso(now - timedelta(hours=10)),
            },
            {
                "id": "70000000-0000-4000-8000-0000000000a2",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a3",
                "species": "Sardine",
                "weight_grams": 160000,
                "buyer_name": "Fresh Fish Co.",
                "total_amount_minor": 3840000,
                "sold_at": iso(now - timedelta(days=4, hours=2)),
            },
            {
                "id": "70000000-0000-4000-8000-0000000000a3",
                "business_id": BUSINESS_A_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000a3",
                "species": "Mackerel",
                "weight_grams": 90000,
                "buyer_name": "Fresh Fish Co.",
                "total_amount_minor": 2700000,
                "sold_at": iso(now - timedelta(days=4, hours=1)),
            },
            {
                "id": "70000000-0000-4000-8000-0000000000b1",
                "business_id": BUSINESS_B_ID,
                "trip_id": "40000000-0000-4000-8000-0000000000b1",
                "species": "Anchovy",
                "weight_grams": 65000,
                "buyer_name": "Port Wholesale",
                "total_amount_minor": 1100000,
                "sold_at": iso(now - timedelta(hours=20)),
            },
        ],
    )

    # Move demo trips forward through the legitimate lifecycle.
    update("trips", "id=eq.40000000-0000-4000-8000-0000000000a2", {"status": "ACTIVE"})
    update("trips", "id=eq.40000000-0000-4000-8000-0000000000a3", {"status": "ACTIVE"})
    update("trips", "id=eq.40000000-0000-4000-8000-0000000000a3", {"status": "SUBMITTED"})
    update("trips", "id=eq.40000000-0000-4000-8000-0000000000b1", {"status": "ACTIVE"})

    counts = {}
    for table in ("businesses", "profiles", "vessels", "trips", "catch_entries", "expenses", "sales"):
        _, rows = request("GET", f"/rest/v1/{table}?select=id")
        counts[table] = len(rows or [])

    print(f"Replaced {removed} previous demo users.")
    print("Seeded synthetic development fixtures:")
    for table, count in counts.items():
        print(f"  {table}: {count}")
    print("\nDemo accounts (development-only synthetic credentials):")
    for account in ACCOUNTS:
        print(f"  {account['role']:7} {account['email']}  password: {DEMO_PASSWORD}")
    print("\nBusiness A: Atlantic Fleet (DZD) — Owner A + Captain A")
    print("Business B: Harbor Trawlers (MAD) — Owner B + Captain B")
    print("Trip statuses: Draft, Active, Submitted with catches/expenses/sales.")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"Seed failed: {exc}", file=sys.stderr)
        sys.exit(1)
