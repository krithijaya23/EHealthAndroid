/**
 * Phase 6 — Full regression + security test suite
 *
 * Covers:
 *   A) Auth & role guards (Phase 1 regression)
 *   B) Patient core features (profiles, records, analytics, summary)
 *   C) Doctor-patient relationships (Phase 2 regression)
 *   D) Access sharing (Phase 3 regression)
 *   E) IDOR / privilege escalation prevention
 *   F) Input validation & error handling
 *   G) No token / expired simulation
 *
 * Run: node scripts/test_phase6_regression.js
 */
const BASE = 'http://localhost:5000/api';
let passed = 0, failed = 0;

const pass = (n) => { passed++; console.log(`  ✅  ${n}`); };
const fail = (n, d) => { failed++; console.error(`  ❌  ${n}: ${d}`); };

async function req(method, path, body, token) {
  const opts = {
    method,
    headers: { 'Content-Type': 'application/json',
               ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    ...(body ? { body: JSON.stringify(body) } : {}),
  };
  const r = await fetch(`${BASE}${path}`, opts);
  const json = await r.json().catch(() => ({}));
  return { status: r.status, body: json };
}

async function mkUser(name, email, role) {
  await req('POST', '/auth/signup', { fullName: name, email, password: 'pass123', role });
  const l = await req('POST', '/auth/login', { email, password: 'pass123' });
  return { token: l.body.token, user: l.body.user, body: l.body };
}

async function verifyDoctor(email) {
  require('dotenv').config();
  const mongoose = require('mongoose');
  await mongoose.connect(process.env.MONGO_URI);
  await mongoose.connection.db.collection('users').updateOne({ email }, { $set: { verificationStatus: 'verified' } });
  await mongoose.disconnect();
}

const future = (ms = 24 * 3600e3) => new Date(Date.now() + ms).toISOString();

async function run() {
  console.log('\n════════════════════════════════════════════════════════');
  console.log('  Phase 6 — Full Regression & Security Test Suite');
  console.log('════════════════════════════════════════════════════════\n');
  const ts = Date.now();

  // ── Setup users ────────────────────────────────────────────────────────────
  const P1 = await mkUser('P6 Patient1', `p6_p1_${ts}@t.com`, 'patient');
  const P2 = await mkUser('P6 Patient2', `p6_p2_${ts}@t.com`, 'patient');
  const D1 = await mkUser('P6 Doctor1',  `p6_d1_${ts}@t.com`, 'doctor');
  await verifyDoctor(`p6_d1_${ts}@t.com`);
  const D1v = await req('POST', '/auth/login',
    { email: `p6_d1_${ts}@t.com`, password: 'pass123' }).then(r => r.body.token);
  const DPend = await mkUser('P6 PendDoc', `p6_dp_${ts}@t.com`, 'doctor');

  // ── A. Auth & role guards (Phase 1 regression) ────────────────────────────
  console.log('── A. Auth & role guards ─────────────────────────────────');

  // A1 — Patient login returns verified
  if (P1.user?.verificationStatus === 'verified')
    pass('A1 Patient signup verificationStatus=verified'); else fail('A1', P1.user?.verificationStatus);

  // A2 — Pending doctor login returns pending + pendingVerification flag
  if (DPend.body?.pendingVerification === true)
    pass('A2 Pending doctor login flag'); else fail('A2', JSON.stringify(DPend.body?.pendingVerification));

  // A3 — Pending doctor blocked from every data endpoint
  for (const [m, p] of [
    ['GET', '/records'], ['POST', '/records/upload'], ['GET', '/profiles'],
    ['GET', '/analytics/dashboard'], ['GET', '/analytics'], ['GET', '/summary'],
    ['POST', '/access/share'], ['GET', '/access/granted'],
    ['GET', '/doctor-patient/my-doctors'],
  ]) {
    const r = await req(m, p, m === 'POST' ? {} : null, DPend.token);
    if (r.status === 403) pass(`A3 Pending doctor blocked from ${m} ${p}`);
    else fail(`A3 ${m} ${p}`, r.status);
  }

  // A4 — Verified doctor blocked from patient write routes
  for (const [m, p] of [
    ['POST', '/records/upload'], ['GET', '/profiles'],
    ['POST', '/profiles'], ['GET', '/summary'],
  ]) {
    const r = await req(m, p, m === 'POST' ? {} : null, D1v);
    if (r.status === 403) pass(`A4 Verified doctor blocked from ${m} ${p}`);
    else fail(`A4 ${m} ${p}`, r.status);
  }

  // A5 — No token and invalid token
  let r = await req('GET', '/records', null, null);
  if (r.status === 401) pass('A5a No token → 401'); else fail('A5a', r.status);
  r = await req('GET', '/records', null, 'bad.token');
  if (r.status === 401) pass('A5b Invalid token → 401'); else fail('A5b', r.status);

  // ── B. Patient core features ──────────────────────────────────────────────
  console.log('\n── B. Patient core features ──────────────────────────────');

  // B1 — Profile CRUD
  r = await req('POST', '/profiles',
    { profileName: 'Self', actualName: 'P6 Patient1', age: 35, gender: 'Female', relationship: 'Self' }, P1.token);
  const profId = r.body?.profile?._id;
  if (r.status === 201 && profId) pass('B1a Patient creates profile'); else fail('B1a', r.status);

  r = await req('PUT', `/profiles/${profId}`, { actualName: 'P6 Patient One', age: 36 }, P1.token);
  if (r.status === 200) pass('B1b Patient updates profile'); else fail('B1b', r.status);

  r = await req('GET', '/profiles', null, P1.token);
  if (r.status === 200 && r.body.profiles?.length >= 1) pass('B1c Patient lists profiles'); else fail('B1c', r.status);

  // B2 — Analytics and dashboard
  r = await req('GET', '/analytics/dashboard', null, P1.token);
  if (r.status === 200) pass('B2a Patient dashboard'); else fail('B2a', r.status);

  r = await req('GET', '/analytics', null, P1.token);
  if (r.status === 200) pass('B2b Patient analytics'); else fail('B2b', r.status);

  r = await req('GET', '/summary', null, P1.token);
  if (r.status === 200) pass('B2c Patient summary'); else fail('B2c', r.status);

  // B3 — Health check
  r = await req('GET', '/health', null, null);
  if (r.status === 200) pass('B3 API health check'); else fail('B3', r.status);

  // ── C. Doctor-patient relationships (Phase 2 regression) ─────────────────
  console.log('\n── C. Doctor-patient relationships ──────────────────────');

  r = await req('GET', `/doctor-patient/lookup?email=p6_d1_${ts}@t.com`, null, P1.token);
  if (r.status === 200 && r.body.doctor?.verificationStatus === 'verified')
    pass('C1 Lookup verified doctor'); else fail('C1', r.status);

  r = await req('POST', '/doctor-patient/add', { doctorEmail: `p6_d1_${ts}@t.com` }, P1.token);
  if (r.status === 201) pass('C2 Add doctor'); else fail('C2', r.status);

  r = await req('POST', '/doctor-patient/add', { doctorEmail: `p6_d1_${ts}@t.com` }, P1.token);
  if (r.status === 400) pass('C3 Duplicate add rejected'); else fail('C3', r.status);

  r = await req('GET', '/doctor-patient/my-doctors', null, P1.token);
  if (r.status === 200 && r.body.doctors?.length >= 1) pass('C4 my-doctors list'); else fail('C4', r.status);

  r = await req('GET', '/doctor-patient/my-doctors', null, D1v);
  if (r.status === 403) pass('C5 Verified doctor blocked from my-doctors'); else fail('C5', r.status);

  // ── D. Access sharing (Phase 3 regression) ───────────────────────────────
  console.log('\n── D. Access sharing ─────────────────────────────────────');

  r = await req('POST', '/access/share', {
    targetEmail: `p6_d1_${ts}@t.com`, profileId: profId,
    canView: true, canUpload: true, canEdit: true, expiresAt: future(),
  }, P1.token);
  const docGrant = r.body?.access;
  if (r.status === 201 && docGrant?.canUpload === false && docGrant?.canEdit === false)
    pass('D1 Doctor grant forced view-only at creation'); else fail('D1', r.status + ' up=' + docGrant?.canUpload);

  r = await req('POST', `/access/accept/${docGrant._id}`, null, D1v);
  if (r.status === 200) pass('D2 Doctor accepts invitation'); else fail('D2', r.status);

  r = await req('GET', '/access/granted', null, P1.token);
  if (r.status === 200 && r.body.accessList?.length >= 1) pass('D3 Shared By Me list'); else fail('D3', r.status);

  r = await req('GET', '/access/shared-with-me', null, D1v);
  if (r.status === 200 && r.body.accessList?.length >= 1) pass('D4 Shared With Me (doctor)'); else fail('D4', r.status);

  r = await req('POST', '/access/share', {
    targetEmail: `p6_p2_${ts}@t.com`, profileId: profId,
    canView: true, canUpload: true, canEdit: true, expiresAt: future(),
  }, P1.token);
  const famGrant = r.body?.access;
  if (r.status === 201 && famGrant?.canUpload === true) pass('D5 Family grant keeps upload+edit'); else fail('D5', r.status);
  r = await req('POST', `/access/accept/${famGrant._id}`, null, P2.token);
  if (r.status === 200) pass('D6 Family member accepts invitation'); else fail('D6', r.status);

  // D7 — Revoke
  r = await req('DELETE', `/access/revoke/${docGrant._id}`, null, P1.token);
  if (r.status === 200) pass('D7 Owner revokes access'); else fail('D7', r.status);
  r = await req('GET', `/access/shared-profile/${profId}`, null, D1v);
  if (r.status === 403) pass('D8 Revoked doctor access rejected immediately'); else fail('D8', r.status);

  // ── E. IDOR / privilege escalation prevention ─────────────────────────────
  console.log('\n── E. IDOR / privilege escalation prevention ─────────────');

  // E1 — P2 cannot see P1's profiles
  r = await req('GET', `/profiles/${profId}`, null, P2.token);
  if (r.status === 404) pass('E1 Cross-patient profile read → 404'); else fail('E1', r.status);

  // E2 — P2 cannot delete P1's profile
  r = await req('DELETE', `/profiles/${profId}`, null, P2.token);
  if (r.status === 404) pass('E2 Cross-patient profile delete → 404'); else fail('E2', r.status);

  // E3 — P2 cannot revoke P1's grant
  r = await req('DELETE', `/access/revoke/${famGrant._id}`, null, P2.token);
  if (r.status === 404) pass('E3 Cross-patient grant revoke → 404'); else fail('E3', r.status);

  // E4 — Doctor cannot update their own verificationStatus via auth/update
  r = await req('PUT', '/auth/update', { verificationStatus: 'verified', role: 'patient' }, D1v);
  const updated = await req('GET', '/auth/me', null, D1v);
  if (updated.body.user?.verificationStatus === 'verified' && updated.body.user?.role === 'doctor')
    pass('E4 Doctor cannot change own role via auth/update'); else fail('E4', JSON.stringify(updated.body.user));

  // E5 — Cross-recipient invitation accept
  r = await req('POST', '/access/share', {
    targetEmail: `p6_p2_${ts}@t.com`, profileId: profId,
    canView: true, expiresAt: future(),
  }, P1.token);
  const newGrant = r.body?.access;
  if (newGrant?._id) {
    r = await req('POST', `/access/accept/${newGrant._id}`, null, D1v); // wrong recipient
    if (r.status === 403) pass('E5 Wrong recipient cannot accept invitation'); else fail('E5', r.status);
  }

  // ── F. Input validation ───────────────────────────────────────────────────
  console.log('\n── F. Input validation ───────────────────────────────────');

  r = await req('POST', '/auth/signup', { fullName: '', email: 'x', password: 'x', role: 'patient' });
  if (r.status === 400 || r.status === 500) pass('F1 Signup with invalid input rejected'); else fail('F1', r.status);

  r = await req('POST', '/access/share', { targetEmail: 'not-an-email', expiresAt: future() }, P1.token);
  if (r.status === 404 || r.status === 400) pass('F2 Share with invalid email rejected'); else fail('F2', r.status);

  r = await req('POST', '/access/share', {
    targetEmail: `p6_p2_${ts}@t.com`, expiresAt: new Date(Date.now() - 1000).toISOString(),
  }, P1.token);
  if (r.status === 400) pass('F3 Past expiration rejected'); else fail('F3', r.status);

  r = await req('GET', `/doctor-patient/lookup?email=bad-email`, null, P1.token);
  if (r.status === 400 && r.body.errorCode === 'INVALID_EMAIL_FORMAT')
    pass('F4 Doctor lookup bad email → INVALID_EMAIL_FORMAT'); else fail('F4', r.status);

  // ── G. Existing features unaffected ──────────────────────────────────────
  console.log('\n── G. Existing feature regression ──────────────────────');

  // OCR extract returns expected shape (no file, but route must exist and auth-gate correctly)
  r = await req('POST', '/records/ocr-extract', null, P1.token);
  if (r.status === 400) pass('G1 /records/ocr-extract exists, returns 400 for missing file'); else fail('G1', r.status);

  // Doctor GET /records returns empty list (no grants now that we revoked)
  r = await req('GET', '/records', null, D1v);
  if (r.status === 200) pass('G2 Doctor /records returns 200 (may be empty)'); else fail('G2', r.status);

  // Doctor dashboard exists and responds
  r = await req('GET', '/analytics/dashboard', null, D1v);
  if (r.status === 200) pass('G3 Doctor /analytics/dashboard 200'); else fail('G3', r.status);

  // Profile count is consistent
  r = await req('GET', '/profiles', null, P1.token);
  if (r.status === 200 && Array.isArray(r.body.profiles)) pass('G4 Patient /profiles list 200'); else fail('G4', r.status);

  // Summary endpoints still route correctly
  r = await req('GET', '/summary', null, P1.token);
  if (r.status === 200) pass('G5 Patient /summary 200'); else fail('G5', r.status);
  r = await req('GET', '/summary', null, D1v);
  if (r.status === 403) pass('G6 Doctor /summary own → 403 (view-only via /shared/:id)'); else fail('G6', r.status);

  // Doctor delete profile
  r = await req('DELETE', `/profiles/${profId}`, null, D1v);
  if (r.status === 403) pass('G7 Doctor DELETE /profiles/:id → 403'); else fail('G7', r.status);

  // ── Summary ──────────────────────────────────────────────────────────────
  console.log('\n════════════════════════════════════════════════════════');
  console.log(`  ${passed} passed   ${failed} failed`);
  if (failed === 0) {
    console.log('  ✅  All regression tests PASSED');
  } else {
    console.log('  ❌  Some regression tests FAILED — see above');
  }
  console.log('════════════════════════════════════════════════════════\n');
  process.exit(failed > 0 ? 1 : 0);
}

run().catch(e => { console.error('Runner error:', e); process.exit(1); });
