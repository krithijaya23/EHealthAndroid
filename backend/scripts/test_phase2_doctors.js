/**
 * Phase 2 Tests — Doctor lookup/add/remove with all validation error cases.
 * Run: node scripts/test_phase2_doctors.js
 */
const BASE = 'http://localhost:5000/api';
const pass = (n) => console.log(`  ✅  ${n}`);
const fail = (n, d) => { console.error(`  ❌  ${n}: ${d}`); process.exitCode = 1; };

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
async function mkUser(fullName, email, role) {
  await req('POST', '/auth/signup', { fullName, email, password: 'pass123', role });
  const l = await req('POST', '/auth/login', { email, password: 'pass123' });
  return l.body.token;
}

async function run() {
  console.log('\n════════ Phase 2 Doctor Relationship Tests ════════\n');
  const ts = Date.now();

  const patientEmail = `p2_patient_${ts}@test.com`;
  const doctorEmail  = `p2_doctor_${ts}@test.com`;
  const otherPatient = `p2_other_${ts}@test.com`;

  const PT = await mkUser('P2 Patient', patientEmail, 'patient');
  const DPT = await mkUser('P2 Doctor', doctorEmail, 'doctor');      // pending doctor token
  const OT = await mkUser('P2 Other Patient', otherPatient, 'patient');

  // Promote the test doctor to verified (raw DB)
  require('dotenv').config();
  const mongoose = require('mongoose');
  await mongoose.connect(process.env.MONGO_URI);
  await mongoose.connection.db.collection('users')
    .updateOne({ email: doctorEmail }, { $set: { verificationStatus: 'verified' } });
  await mongoose.disconnect();

  // ── Lookup validation cases ────────────────────────────────────────────────
  console.log('── Lookup error cases ────────────────────────────');

  let r = await req('GET', '/doctor-patient/lookup?email=not-an-email', null, PT);
  if (r.status === 400 && r.body.errorCode === 'INVALID_EMAIL_FORMAT')
    pass('Malformed email → INVALID_EMAIL_FORMAT'); else fail('Malformed email', r.status + ' ' + JSON.stringify(r.body));

  r = await req('GET', `/doctor-patient/lookup?email=missing_${ts}@test.com`, null, PT);
  if (r.status === 404 && r.body.errorCode === 'USER_NOT_FOUND')
    pass('Unknown email → USER_NOT_FOUND'); else fail('Unknown email', r.status + ' ' + JSON.stringify(r.body));

  r = await req('GET', `/doctor-patient/lookup?email=${otherPatient}`, null, PT);
  if (r.status === 400 && r.body.errorCode === 'NOT_A_DOCTOR')
    pass('Patient email → NOT_A_DOCTOR'); else fail('Patient email', r.status + ' ' + JSON.stringify(r.body));

  // ── Pending doctor lookup blocked ─────────────────────────────────────────
  const pendingEmail = `p2_pending_${ts}@test.com`;
  await mkUser('P2 Pending Doctor', pendingEmail, 'doctor');
  r = await req('GET', `/doctor-patient/lookup?email=${pendingEmail}`, null, PT);
  if (r.status === 400 && r.body.errorCode === 'DOCTOR_PENDING')
    pass('Pending doctor → DOCTOR_PENDING'); else fail('Pending doctor', r.status + ' ' + JSON.stringify(r.body));

  // ── Self-add blocked ─────────────────────────────────────────────────────
  r = await req('GET', `/doctor-patient/lookup?email=${patientEmail}`, null, PT);
  if (r.status === 400 && r.body.errorCode === 'SELF_ADD')
    pass('Self-add → SELF_ADD'); else fail('Self-add', r.status + ' ' + JSON.stringify(r.body));

  // ── Valid verified doctor lookup succeeds ────────────────────────────────
  console.log('\n── Valid doctor lookup & add ─────────────────────');
  r = await req('GET', `/doctor-patient/lookup?email=${doctorEmail}`, null, PT);
  if (r.status === 200 && r.body.doctor?.email === doctorEmail && r.body.doctor?.verificationStatus === 'verified')
    pass('Verified doctor lookup returns doctor info'); else fail('Verified lookup', r.status + ' ' + JSON.stringify(r.body));

  r = await req('POST', '/doctor-patient/add', { doctorEmail }, PT);
  if (r.status === 201) pass('Doctor added'); else fail('Doctor add', r.status + ' ' + JSON.stringify(r.body));

  // ── Duplicate prevented ───────────────────────────────────────────────────
  r = await req('POST', '/doctor-patient/add', { doctorEmail }, PT);
  if (r.status === 400 && /already been added/i.test(r.body.message || ''))
    pass('Duplicate add rejected with correct message'); else fail('Duplicate add', r.status + ' ' + JSON.stringify(r.body));

  r = await req('GET', `/doctor-patient/lookup?email=${doctorEmail}`, null, PT);
  if (r.status === 400 && r.body.errorCode === 'ALREADY_ADDED')
    pass('Lookup after add → ALREADY_ADDED'); else fail('Lookup after add', r.status + ' ' + JSON.stringify(r.body));

  // ── Add-Doctor revalidation (patient email as doctorEmail) ───────────────
  r = await req('POST', '/doctor-patient/add', { doctorEmail: otherPatient }, PT);
  if (r.status === 400 && /not associated with a doctor/i.test(r.body.message || ''))
    pass('add endpoint revalidates role server-side'); else fail('add revalidation', r.status + ' ' + JSON.stringify(r.body));

  // ── My Doctors list ──────────────────────────────────────────────────────
  r = await req('GET', '/doctor-patient/my-doctors', null, PT);
  if (r.status === 200 && r.body.doctors?.length === 1
      && r.body.doctors[0].email === doctorEmail && r.body.doctors[0].hasActiveGrant === false)
    pass('my-doctors lists added doctor with hasActiveGrant=false'); else fail('my-doctors', r.status + ' ' + JSON.stringify(r.body));

  // ── Access control isolation: relationship alone grants nothing ──────────
  r = await req('GET', '/records', null, (await (async () => {
    const l = await req('POST', '/auth/login', { email: doctorEmail, password: 'pass123' });
    return l.body.token;
  })()));
  if (r.status === 200 && (!r.body.records || r.body.records.length === 0))
    pass('Added doctor still sees 0 records without a grant'); else fail('Doctor isolation', r.status + ' ' + JSON.stringify(r.body));

  // ── Doctor blocked from these patient-management endpoints ───────────────
  const DV = await req('POST', '/auth/login', { email: doctorEmail, password: 'pass123' }).then(x => x.body.token);
  r = await req('POST', '/doctor-patient/add', { doctorEmail: patientEmail }, DV);
  if (r.status === 403) pass('Doctor blocked from add-doctor endpoint'); else fail('Doctor add block', r.status);
  r = await req('GET', '/doctor-patient/my-doctors', null, DPT);
  if (r.status === 403) pass('Pending doctor blocked from my-doctors'); else fail('Pending my-doctors', r.status);
  r = await req('GET', '/doctor-patient/my-doctors', null, DV);
  if (r.status === 403) pass('Verified doctor blocked from patient my-doctors'); else fail('Doctor my-doctors block', r.status);

  // ── Remove + re-add ──────────────────────────────────────────────────────
  const docId = (await req('GET', '/doctor-patient/my-doctors', null, PT)).body.doctors[0].doctorId;
  r = await req('DELETE', `/doctor-patient/remove/${docId}`, null, PT);
  if (r.status === 200) pass('Doctor removed'); else fail('Doctor remove', r.status + ' ' + JSON.stringify(r.body));

  r = await req('GET', '/doctor-patient/my-doctors', null, PT);
  if (r.status === 200 && r.body.doctors?.length === 0)
    pass('my-doctors empty after removal'); else fail('Post-remove list', JSON.stringify(r.body));

  r = await req('POST', '/doctor-patient/add', { doctorEmail }, PT);
  if (r.status === 200) pass('Re-add previously removed doctor succeeds'); else fail('Re-add', r.status + ' ' + JSON.stringify(r.body));

  r = await req('DELETE', `/doctor-patient/remove/${docId}`, null, OT);
  if (r.status === 404) pass('Another patient cannot remove someone else\'s doctor'); else fail('Cross-patient remove', r.status);

  console.log('\n══════════════════════════════════════════════════');
  console.log(process.exitCode === 1 ? '  ❌  Some Phase 2 tests FAILED'
                                      : '  ✅  All Phase 2 tests PASSED');
  console.log('══════════════════════════════════════════════════\n');
  process.exit(process.exitCode || 0);
}

run().catch(e => { console.error('Runner error:', e); process.exit(1); });
