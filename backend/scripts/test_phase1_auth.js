/**
 * Phase 1 Authorization Tests
 * Tests all role/permission scenarios independently of Android UI.
 * Run with: node scripts/test_phase1_auth.js
 */
const BASE = 'http://localhost:5000/api';

const pass = (name) => console.log(`  ✅  ${name}`);
const fail = (name, detail) => { console.error(`  ❌  ${name}: ${detail}`); process.exitCode = 1; };

async function req(method, path, body, token) {
  const opts = {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  };
  const r = await fetch(`${BASE}${path}`, opts);
  const json = await r.json().catch(() => ({}));
  return { status: r.status, body: json };
}

// ── Helpers ───────────────────────────────────────────────────────────────────
async function loginAs(email, password) {
  const r = await req('POST', '/auth/login', { email, password });
  return { token: r.body.token, user: r.body.user, status: r.status, body: r.body };
}

async function signupAndGet(fullName, email, password, role) {
  await req('POST', '/auth/signup', { fullName, email, password, role });
  return loginAs(email, password);
}

// ── Test runner ────────────────────────────────────────────────────────────────
async function run() {
  console.log('\n══════════════════════════════════════════════════');
  console.log('  Phase 1 Authorization Tests');
  console.log('══════════════════════════════════════════════════\n');

  // ─── 1. Patient signup + login ─────────────────────────────────────────────
  console.log('── 1. Patient signup & login ──────────────────────');
  const pEmail = `test_patient_${Date.now()}@test.com`;
  const pLogin = await signupAndGet('Test Patient', pEmail, 'pass123', 'patient');
  if (pLogin.status === 200 && pLogin.user?.role === 'patient') pass('Patient login succeeds');
  else fail('Patient login', JSON.stringify(pLogin.body));
  if (pLogin.user?.verificationStatus === 'verified') pass('Patient verificationStatus = verified');
  else fail('Patient verificationStatus', pLogin.user?.verificationStatus);
  const PT = pLogin.token;

  // ─── 2. Doctor signup → pending ────────────────────────────────────────────
  console.log('\n── 2. Doctor signup → pending ─────────────────────');
  const dEmail = `test_doctor_${Date.now()}@test.com`;
  const dSignup = await req('POST', '/auth/signup',
    { fullName: 'Test Doctor', email: dEmail, password: 'pass123', role: 'doctor' });
  if (dSignup.status === 201) pass('Doctor signup returns 201');
  else fail('Doctor signup status', dSignup.status);
  if (dSignup.body.user?.verificationStatus === 'pending') pass('Doctor verificationStatus = pending on signup');
  else fail('Doctor verificationStatus on signup', dSignup.body.user?.verificationStatus);
  if (dSignup.body.pendingVerification === true) pass('pendingVerification flag present');
  else fail('pendingVerification flag', dSignup.body.pendingVerification);

  // ─── 3. Pending doctor login ────────────────────────────────────────────────
  console.log('\n── 3. Pending doctor login ────────────────────────');
  const dLogin = await loginAs(dEmail, 'pass123');
  if (dLogin.status === 200) pass('Pending doctor login HTTP 200 (token issued for DoctorPendingActivity)');
  else fail('Pending doctor login status', dLogin.status);
  if (dLogin.body.pendingVerification === true) pass('pendingVerification flag on login');
  else fail('pendingVerification flag on login', dLogin.body.pendingVerification);
  if (dLogin.user?.verificationStatus === 'pending') pass('Pending doctor verificationStatus = pending');
  else fail('Pending doctor verificationStatus', dLogin.user?.verificationStatus);
  const DT_PENDING = dLogin.token;

  // ─── 4. Pending doctor blocked from all data endpoints ─────────────────────
  console.log('\n── 4. Pending doctor blocked from data endpoints ──');
  const blockedRoutes = [
    ['GET',  '/records',            null],
    ['POST', '/records/upload',     null],
    ['GET',  '/profiles',           null],
    ['POST', '/profiles',           { profileName:'X', age:1, gender:'Male', relationship:'Self' }],
    ['GET',  '/analytics/dashboard',null],
    ['GET',  '/analytics',          null],
    ['GET',  '/summary',            null],
    ['POST', '/access/share',       { targetEmail:'x@x.com', expiresAt: new Date(Date.now()+86400000).toISOString() }],
    ['GET',  '/access/granted',     null],
  ];
  for (const [method, path, body] of blockedRoutes) {
    const r = await req(method, path, body, DT_PENDING);
    if (r.status === 403) pass(`Pending doctor blocked from ${method} ${path}`);
    else fail(`Pending doctor NOT blocked from ${method} ${path}`, `got HTTP ${r.status}`);
  }

  // ─── 5. Patient can access own data ────────────────────────────────────────
  console.log('\n── 5. Patient data access ─────────────────────────');
  const r5a = await req('GET', '/records', null, PT);
  if (r5a.status === 200) pass('Patient GET /records → 200');
  else fail('Patient GET /records', r5a.status);

  const r5b = await req('GET', '/analytics/dashboard', null, PT);
  if (r5b.status === 200) pass('Patient GET /analytics/dashboard → 200');
  else fail('Patient GET /analytics/dashboard', r5b.status);

  const r5c = await req('GET', '/summary', null, PT);
  if (r5c.status === 200) pass('Patient GET /summary → 200');
  else fail('Patient GET /summary', r5c.status);

  // ─── 6. Verified doctor scenario (simulate by patching DB, then re-login) ──
  console.log('\n── 6. Verified doctor blocked without grant ───────');
  // Patch the test doctor to verified via raw DB
  require('dotenv').config();
  const mongoose = require('mongoose');
  await mongoose.connect(process.env.MONGO_URI);
  const col = mongoose.connection.db.collection('users');
  await col.updateOne({ email: dEmail }, { $set: { verificationStatus: 'verified' } });
  await mongoose.disconnect();

  const dVerifiedLogin = await loginAs(dEmail, 'pass123');
  if (dVerifiedLogin.user?.verificationStatus === 'verified') pass('Verified doctor verificationStatus = verified');
  else fail('Verified doctor verificationStatus', dVerifiedLogin.user?.verificationStatus);
  const DT_VERIFIED = dVerifiedLogin.token;

  // Verified doctor with no grant — cannot see records
  const r6a = await req('GET', '/records', null, DT_VERIFIED);
  // Should return 200 with empty records (no grants = no records visible), not 403
  if (r6a.status === 200) pass('Verified doctor GET /records → 200 (empty — no grant)');
  else fail('Verified doctor GET /records', r6a.status);
  if (!r6a.body.records || r6a.body.records.length === 0) pass('Verified doctor sees 0 records without grant');
  else fail('Verified doctor sees records without grant', r6a.body.records?.length);

  // Verified doctor cannot upload
  const r6b = await req('POST', '/records/upload', null, DT_VERIFIED);
  if (r6b.status === 403) pass('Verified doctor POST /records/upload → 403');
  else fail('Verified doctor POST /records/upload', r6b.status);

  // Verified doctor cannot manage profiles
  const r6c = await req('GET', '/profiles', null, DT_VERIFIED);
  if (r6c.status === 403) pass('Verified doctor GET /profiles → 403 (patients only)');
  else fail('Verified doctor GET /profiles', r6c.status);

  // Verified doctor cannot grant access
  const r6d = await req('POST', '/access/share',
    { targetEmail: 'x@x.com', expiresAt: new Date(Date.now() + 86400000).toISOString() },
    DT_VERIFIED);
  if (r6d.status === 403) pass('Verified doctor POST /access/share → 403 (patients only)');
  else fail('Verified doctor POST /access/share', r6d.status);

  // Verified doctor cannot see own summary (patient-only endpoint)
  const r6e = await req('GET', '/summary', null, DT_VERIFIED);
  if (r6e.status === 403) pass('Verified doctor GET /summary → 403 (patients only)');
  else fail('Verified doctor GET /summary', r6e.status);

  // ─── 7. Family-member grant write permissions preserved ────────────────────
  console.log('\n── 7. Family-member write permissions preserved ───');
  // Create a second patient (family member) and grant them upload+edit
  const fEmail = `test_family_${Date.now()}@test.com`;
  const fLogin = await signupAndGet('Family Member', fEmail, 'pass123', 'patient');
  const FT = fLogin.token;

  // Patient creates a profile then shares with family member
  const profileR = await req('POST', '/profiles',
    { profileName: 'Self', actualName: 'Test Patient', age: 30, gender: 'Female', relationship: 'Self' }, PT);
  const profileId = profileR.body?.profile?._id;

  if (profileR.status === 201) pass('Patient can create a profile');
  else fail('Patient create profile', profileR.status + ' ' + JSON.stringify(profileR.body));

  // Grant family member upload+edit access
  const shareR = await req('POST', '/access/share', {
    targetEmail: fEmail,
    profileId,
    canView: true, canUpload: true, canEdit: true,
    expiresAt: new Date(Date.now() + 86400000).toISOString(),
  }, PT);
  if (shareR.status === 201) pass('Patient can grant family upload+edit');
  else fail('Patient grant family access', shareR.status + ' ' + JSON.stringify(shareR.body));

  // Family member accepts
  const grantId = shareR.body?.access?._id;
  if (grantId) {
    const acceptR = await req('POST', `/access/accept/${grantId}`, null, FT);
    if (acceptR.status === 200) pass('Family member can accept invitation');
    else fail('Family member accept', acceptR.status + ' ' + JSON.stringify(acceptR.body));

    // Family member (patient role) can upload — requirePatient allows them
    const uploadR = await req('POST', '/records/upload', null, FT);
    // Will fail with 400/500 due to no file, but NOT 403 — that proves the route allows them
    if (uploadR.status !== 403) pass('Family member NOT blocked from upload endpoint (grant-validated in controller)');
    else fail('Family member blocked from upload', uploadR.status);
  } else {
    fail('Grant ID missing — cannot test family acceptance', JSON.stringify(shareR.body));
  }

  // ─── 8. Doctor cannot receive upload/edit permissions ──────────────────────
  console.log('\n── 8. Doctor share forced to view-only ────────────');
  const shareDocR = await req('POST', '/access/share', {
    targetEmail: dEmail,
    profileId,
    canView: true, canUpload: true, canEdit: true,  // owner tries to give doctor upload+edit
    expiresAt: new Date(Date.now() + 86400000).toISOString(),
  }, PT);
  if (shareDocR.status === 201 || shareDocR.status === 200) {
    const grant = shareDocR.body?.access;
    if (grant && grant.canUpload === false && grant.canEdit === false && grant.canView === true) {
      pass('Doctor grant forced to view-only (canUpload=false, canEdit=false)');
    } else {
      fail('Doctor grant NOT forced to view-only', JSON.stringify(grant));
    }
  } else {
    fail('Doctor share request failed', shareDocR.status + ' ' + JSON.stringify(shareDocR.body));
  }

  // ─── 9. No token → 401 ─────────────────────────────────────────────────────
  console.log('\n── 9. No token / invalid token → 401 ─────────────');
  const r9a = await req('GET', '/records', null, null);
  if (r9a.status === 401) pass('No token → 401');
  else fail('No token check', r9a.status);

  const r9b = await req('GET', '/records', null, 'invalid.token.here');
  if (r9b.status === 401) pass('Invalid token → 401');
  else fail('Invalid token check', r9b.status);

  // ── Summary ──────────────────────────────────────────────────────────────────
  console.log('\n══════════════════════════════════════════════════');
  if (process.exitCode === 1) {
    console.log('  ❌  Some tests FAILED — see above');
  } else {
    console.log('  ✅  All Phase 1 authorization tests PASSED');
  }
  console.log('══════════════════════════════════════════════════\n');
  process.exit(process.exitCode || 0);
}

run().catch(err => { console.error('Test runner error:', err); process.exit(1); });
