#!/usr/bin/env python3
"""Hosted development RLS/role matrix for CL-031 (DEVELOPMENT ONLY).

Reads only the untracked publishable URL/key from repo-root local.properties,
uses the synthetic demo accounts documented in supabase/seeds/README.md, and
prints pass/fail markers without printing tokens or keys. Requires the hosted
project to be seeded with supabase/seeds/seed_dev.py and the delete-account
Edge Function deployed. It does not modify accepted fixture rows; the single
disposable unassigned Auth account is deleted at the end via the function.
"""
import json, secrets, urllib.error, urllib.request, uuid

props = {}
from pathlib import Path as _Path
props_path = _Path(__file__).resolve().parents[3] / 'local.properties'
for line in open(props_path):
    line=line.strip()
    if line and not line.startswith('#') and '=' in line:
        k,v=line.split('=',1); props[k.strip()]=v.strip()
URL=props['supabase.url'].rstrip('/'); KEY=props['supabase.publishableKey']

def call(method, path, body=None, token=None, headers=None):
    h={'apikey':KEY,'Content-Type':'application/json'}
    if token: h['Authorization']=f'Bearer {token}'
    if headers: h.update(headers)
    if path.startswith('/rest/v1') and method in ('POST','PATCH'):
        h['Prefer'] = 'return=representation'
    data=None if body is None else json.dumps(body).encode()
    req=urllib.request.Request(URL+path, data=data, headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=45) as r:
            raw=r.read().decode()
            try: return r.status, (json.loads(raw) if raw else None)
            except Exception: return r.status, raw
    except urllib.error.HTTPError as e:
        raw=e.read().decode()
        try: p=json.loads(raw) if raw else None
        except Exception: p=raw
        return e.code, p

def login(email):
    st,d=call('POST','/auth/v1/token?grant_type=password',{'email':email,'password':'CatchLogDemo123!'})
    assert st==200 and d.get('access_token'), f'login {email} failed {st}'
    return d['access_token'], d['user']['id']

checks=[]
def check(name, cond, detail=''):
    assert cond, f'FAIL {name}: {detail}'
    checks.append(name); print('PASS', name)

# 0. anonymous denied
st,d=call('GET','/rest/v1/vessels?select=id')
check('anonymous vessels denied', st in (401,403) or (st==200 and d==[]), (st,str(d)[:80]))
st,d=call('POST','/rest/v1/trips',{'id':str(uuid.uuid4()),'business_id':'10000000-0000-4000-8000-0000000000a1','trip_reference':'TR-20261220-NOOPEN','vessel_id':'30000000-0000-4000-8000-0000000000a1','captain_id':str(uuid.uuid4()),'captain_name_snapshot':'x','status':'DRAFT','departure_at':'2026-12-20T10:00:00Z'})
check('anonymous trip insert denied', st in (401,403), (st,str(d)[:80]))

oa_tok, oa_id = login('owner.a@catchlog.test')
ca_tok, ca_id = login('captain.a@catchlog.test')
ob_tok, ob_id = login('owner.b@catchlog.test')
cb_tok, cb_id = login('captain.b@catchlog.test')
A='10000000-0000-4000-8000-0000000000a1'; B='10000000-0000-4000-8000-0000000000b1'

def ids(tok, path):
    st,d=call('GET',path,token=tok); assert st==200, (path,st,str(d)[:120]); return {r['id'] for r in (d or [])}, d

# 1. Business isolation reads
a_vessels,_=ids(oa_tok,'/rest/v1/vessels?select=id')
check('Owner A sees own business vessels only', a_vessels=={'30000000-0000-4000-8000-0000000000a1','30000000-0000-4000-8000-0000000000a2'}, a_vessels)
b_vessels,_=ids(ob_tok,'/rest/v1/vessels?select=id')
check('Owner B sees own business vessels only', b_vessels=={'30000000-0000-4000-8000-0000000000b1'}, b_vessels)
st,d=call('GET',f'/rest/v1/vessels?business_id=eq.{B}&select=id',token=oa_tok)
check('Owner A cannot read B vessels', st==200 and d==[], (st,str(d)[:80]))
st,d=call('GET',f'/rest/v1/vessels?business_id=eq.{A}&select=id',token=cb_tok)
check('Captain B cannot read A vessels', st==200 and d==[], (st,str(d)[:80]))

# 2. Cross-business writes denied
new_vid=str(uuid.uuid4())
st,d=call('POST','/rest/v1/vessels',{'id':new_vid,'business_id':A,'name':'Intruder'},token=ob_tok)
check('Owner B cannot create vessel in A', st in (401,403), (st,str(d)[:120]))
st,d=call('PATCH',f'/rest/v1/vessels?id=eq.30000000-0000-4000-8000-0000000000a1',{'name':'Hijacked'},token=ob_tok)
check('Owner B cannot update A vessel', st in (403,404) or d==[], (st,str(d)[:120]))
st,d=call('POST','/rest/v1/vessels',{'id':str(uuid.uuid4()),'business_id':A,'name':'Captain Intruder'},token=ca_tok)
check('Captain A cannot create vessel (Owner-only)', st in (401,403), (st,str(d)[:120]))

# 3. Owner read-only trips; Captain cannot touch other captain's trip
st,d=call('PATCH','/rest/v1/trips?id=eq.40000000-0000-4000-8000-0000000000a1',{'general_area':'Owner edit'},token=oa_tok)
check('Owner A cannot update trip', st in (401,403) or d==[], (st,str(d)[:120]))
st,d=call('PATCH','/rest/v1/trips?id=eq.40000000-0000-4000-8000-0000000000b1',{'general_area':'Cross edit'},token=ca_tok)
check('Captain A cannot update B trip', st in (403,404) or d==[], (st,str(d)[:120]))
st,d=call('PATCH','/rest/v1/trips?id=eq.40000000-0000-4000-8000-0000000000a3',{'general_area':'Submitted edit'},token=ca_tok)
check('Captain A cannot edit submitted trip', st in (400,403,404) or d==[], (st,str(d)[:120]))
st,d=call('PATCH',f'/rest/v1/profiles?id=eq.{ca_id}',{'role':'OWNER'},token=ca_tok)
check('Captain cannot change own role', st in (403,404) or d==[], (st,str(d)[:120]))

# 4. Unassigned authenticated user denied operational access
un_email=f'qa.unassigned.{secrets.token_hex(4)}@catchlog.test'
st,d=call('POST','/auth/v1/signup',{'email':un_email,'password':'QaUnassigned123!','data':{'full_name':'QA Unassigned'}})
assert st in (200,201) and d.get('access_token'), f'unassigned signup failed {st} {str(d)[:100]}'
un_tok=d['access_token']; un_id=d['user']['id']
try:
    st,d=call('GET','/rest/v1/vessels?select=id',token=un_tok)
    check('Unassigned sees no vessels', st==200 and d==[], (st,str(d)[:80]))
    st,d=call('GET','/rest/v1/profiles?select=id',token=un_tok)
    check('Unassigned sees no foreign profiles', st==200 and d==[], (st,str(d)[:80]))
    st,d=call('POST','/rest/v1/trips',{'id':str(uuid.uuid4()),'business_id':A,'trip_reference':'TR-20261220-UNASSG','vessel_id':'30000000-0000-4000-8000-0000000000a1','captain_id':un_id,'captain_name_snapshot':'QA Unassigned','status':'DRAFT','departure_at':'2026-12-20T10:00:00Z'},token=un_tok)
    check('Unassigned cannot insert trip', st in (401,403), (st,str(d)[:120]))
    st,d=call('POST',f'/rest/v1/businesses',{'id':str(uuid.uuid4()),'owner_id':un_id,'name':'Rogue','currency_code':'DZD'},token=un_tok)
    check('Unassigned cannot create business directly', st in (401,403), (st,str(d)[:120]))
finally:
    st,d=call('POST','/functions/v1/delete-account',{},token=un_tok)
    check('Disposable unassigned account deleted via secured function', st==200 and isinstance(d,dict) and d.get('deleted') is True, (st,str(d)[:100]))

print(f'HOSTED_CL031_RLS_MATRIX_OK ({len(checks)} checks)')
