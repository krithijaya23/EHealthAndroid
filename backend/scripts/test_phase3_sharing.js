/**
 * Phase 3 Tests — Access sharing: grants, doctor view-only cap (share + update),
 * acceptance, Shared By/With Me lists, expiry enforcement, revocation, audit.
 * Run: node scripts/test_phase3_sharing.js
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
async function mkVerified(name, email, role) {
  await req('POST', '/auth/signup', { fullName: name, email, password: 'pass123', role });
  const l = await req('POST', '/auth/login', { email, password: 'pass123' });
  const token = l.body.token;
  if (role === 'doctor') {
    require('dotenv').config();
    const mongoose = require('mongoose');
    await mongoose.connect(process.env.MONGO_URI);
    await mongoose.connection.db.collection('users')
      .updateOne({ email }, { $set: { verificationStatus: 'verified' } });
    await mongoose.disconnect();
    const l2 = await req('POST', '/auth/login', { email, password: 'pass123' });
    return l2.body.token;
  }
  return token;
}
const futureISO = (ms) => new Date(Date.now() + ms).toISOString();

async function run() {
  console.log('\n════════ Phase 3 Sharing & Permission Tests ════════\n');
  const ts = Date.now();

  const PT = await mkVerified('P3 Owner', `p3_owner_${ts}@test.com`, 'patient');
  const DT = await mkVerified('P3 Doctor', `p3_doc_${ts}@test.com`, 'doctor');
  const FT = await mkVerified('P3 Family', `p3_fam_${ts}@test.com`, 'patient');

  // Owner creates a profile to share
  const prof = await req('POST', '/profiles',
    { profileName: 'Self', actualName: 'P3 Owner', age: 40, gender: 'Male', relationship: 'Self' }, PT);
  const profileId = prof.body?.profile?._id;
  if (!profileId) fail('Setup: create profile', JSON.stringify(prof.body));
  else pass('Setup: owner profile created');

  // ── 1. Doctor grant forced view-only at creation ──────────────────────────
  console.log('\n── Doctor grant is view-only ──────────────────────');
  let r = await req('POST', '/access/share', {
    targetEmail: `p3_doc_${ts}@test.com`, profileId,
    canView: true, canUpload: true, canEdit: true,        // owner tries full access
    expiresAt: futureISO(24 * 3600e3),
  }, PT);
  const docGrant = r.body?.access;
  if (r.status === 201 && docGrant && docGrant.canUpload === false && docGrant.canEdit === false && docGrant.canView === true)
    pass('Doctor grant stored view-only despite upload+edit request'); else
    fail('Doctor grant cap', r.status + ' ' + JSON.stringify(docGrant));

  // ── 2. Permission update cannot elevate a doctor grant ─────────────────────
  r = await req('PUT', `/access/permissions/${docGrant._id}`,
    { canView: true, canUpload: true, canEdit: true }, PT);
  if (r.status === 200 && r.body.access?.canUpload === false && r.body.access?.canEdit === false)
    pass('Permission update keeps doctor grant view-only'); else
    fail('Doctor update cap', r.status + ' ' + JSON.stringify(r.body));

  // ── 3. Family grant keeps upload + edit ───────────────────────────────────
  console.log('\n── Family grant keeps upload + edit ────────────────');
  r = await req('POST', '/access/share', {
    targetEmail: `p3_fam_${ts}@test.com`, profileId,
    canView: true, canUpload: true, canEdit: true,
    expiresAt: futureISO(24 * 3600e3),
  }, PT);
  const famGrant = r.body?.access;
  if (r.status === 201 && famGrant?.canUpload === true && famGrant?.canEdit === true)
    pass('Family grant stored with upload+edit'); else
    fail('Family grant', r.status + ' ' + JSON.stringify(famGrant));

  // ── 4. Shared By Me lists both grants with role info ───────────────────────
  r = await req('GET', '/access/granted', null, PT);
  const byEmail = (list) => (list || []).filter(g => g.targetEmail === `p3_doc_${ts}@test.com` || g.targetEmail === `p3_fam_${ts}@test.com`);
  const mine = byEmail(r.body?.accessList);
  if (r.status === 200 && mine.length === 2) {
    pass('Shared By Me lists both grants');
    const docEntry = mine.find(g => g.targetEmail === `p3_doc_${ts}@test.com`);
    if (docEntry?.targetUserId?.role === 'doctor') pass('Shared By Me exposes recipient role (doctor)'); else
      fail('Shared By Me role', JSON.stringify(docEntry?.targetUserId));
  } else fail('Shared By Me list', r.status + ' count=' + mine.length);

  // ── 5. Recipients see invitations in Shared With Me ────────────────────────
  console.log('\n── Shared With Me (recipients) ─────────────────────');
  r = await req('GET', '/access/shared-with-me', null, DT);
  const docInvites = (r.body?.accessList || []).filter(g => g.targetEmail === `p3_doc_${ts}@test.com`);
  if (r.status === 200 && docInvites.length >= 1 && docInvites[0].status === 'pending')
    pass('Doctor sees pending invitation in Shared With Me'); else
    fail('Doctor shared-with-me', r.status + ' ' + JSON.stringify(r.body?.accessList?.length));

  r = await req('GET', '/access/shared-with-me', null, FT);
  const famInvites = (r.body?.accessList || []).filter(g => g.targetEmail === `p3_fam_${ts}@test.com`);
  if (r.status === 200 && famInvites.length >= 1 && famInvites[0].ownerUserId?.email === `p3_owner_${ts}@test.com`)
    pass('Family member sees invitation with owner info'); else
    fail('Family shared-with-me', JSON.stringify(famInvites[0]));

  // ── 6. Acceptance flows ────────────────────────────────────────────────────
  console.log('\n── Invitation acceptance ────────────────────────────');
  r = await req('POST', `/access/accept/${docGrant._id}`, null, DT);
  if (r.status === 200 && r.body.access?.status === 'active') pass('Doctor accepts invitation'); else
    fail('Doctor accept', r.status + ' ' + JSON.stringify(r.body));
  r = await req('POST', `/access/accept/${docGrant._id}`, null, FT); // wrong recipient
  if (r.status === 403) pass('Wrong recipient cannot accept another user\'s invitation'); else
    fail('Cross-accept block', r.status);
  r = await req('POST', `/access/accept/${famGrant._id}`, null, FT);
  if (r.status === 200) pass('Family member accepts invitation'); else
    fail('Family accept', r.status);

  // ── 7. Verified doctor can READ shared records but never write ─────────────
  console.log('\n── Doctor read vs write on shared profile ─────────');
  r = await req('GET', `/access/shared-profile/${profileId}`, null, DT);
  if (r.status === 200 && Array.isArray(r.body.records) && r.body.permissions?.canUpload === false)
    pass('Doctor reads shared profile records with view-only permissions payload'); else
    fail('Doctor shared-profile read', r.status + ' ' + JSON.stringify(r.body?.permissions));
  r = await req('POST', '/records/upload',
    { ownerUserId: r.body?.ownerUserId, profileId }, DT);
  if (r.status === 403) pass('Doctor POST /records/upload rejected (403)'); else
    fail('Doctor upload block', r.status);

  // ── 8. Short-expiry grant: access dies at expiry (live re-check) ────────────
  console.log('\n── Expiration is enforced live ─────────────────────');
  const short = await req('POST', '/access/share', {
    targetEmail: `p3_fam_${ts}@test.com`, profileId,
    canView: true, canUpload: true, canEdit: true,
    expiresAt: futureISO(2500),
  }, PT);
  const shortGrant = short.body?.access;
  // Upsert updated the existing family grant — accept is already active.
  await new Promise(res => setTimeout(res, 3500));
  r = await req('GET', `/access/shared-profile/${profileId}`, null, FT);
  if (r.status === 403) pass('Expired grant blocks recipient reads immediately'); else
    fail('Expiry enforcement', r.status + ' ' + JSON.stringify(r.body?.permissions));
  r = await req('GET', '/access/granted', null, PT);
  const expiredEntry = byEmail(r.body?.accessList).find(g => g.status === 'expired');
  if (expiredEntry) pass('Shared By Me shows the grant as EXPIRED'); else
    fail('Expired status display', JSON.stringify(byEmail(r.body?.accessList).map(g => g.status)));

  // ── 9. Revocation blocks immediately ───────────────────────────────────────
  console.log('\n── Revocation is enforced immediately ──────────────');
  // Re-share with a long expiry, then revoke.
  const again = await req('POST', '/access/share', {
    targetEmail: `p3_fam_${ts}@test.com`, profileId,
    canView: true, canUpload: true, canEdit: true,
    expiresAt: futureISO(24 * 3600e3),
  }, PT);
  const activeGrant = again.body?.access;
  r = await req('DELETE', `/access/revoke/${activeGrant._id}`, null, PT);
  if (r.status === 200) pass('Owner revokes access'); else fail('Revoke call', r.status);
  r = await req('GET', `/access/shared-profile/${profileId}`, null, FT);
  if (r.status === 403) pass('Revoked grant blocks recipient immediately'); else
    fail('Revoke enforcement', r.status);
  r = await req('GET', '/access/shared-with-me', null, FT);
  const revokedListed = (r.body?.accessList || []).filter(g => g.targetEmail === `p3_fam_${ts}@test.com`);
  if (revokedListed.length === 0 || revokedListed.every(g => g.status !== 'active'))
    pass('Shared With Me no longer offers revoked access'); else
    fail('Revoked visibility', JSON.stringify(revokedListed.map(g => g.status)));

  // ── 10. Audit trail written ────────────────────────────────────────────────
  console.log('\n── Audit trail ─────────────────────────────────────');
  require('dotenv').config();
  const mongoose = require('mongoose');
  await mongoose.connect(process.env.MONGO_URI);
  const auditCol = mongoose.connection.db.collection('auditlogs');
  const ownerUser = await mongoose.connection.db.collection('users').findOne({ email: `p3_owner_${ts}@test.com` });
  const actions = await auditCol.distinct('action', { ownerUserId: ownerUser._id });
  await mongoose.disconnect();
  const needed = ['access_granted', 'access_updated', 'access_accepted', 'access_revoked', 'access_expired'];
  const missing = needed.filter(a => !actions.includes(a));
  if (missing.length === 0) pass('Audit log contains grant/update/accept/revoke/expire events'); else
    fail('Audit actions', 'missing: ' + missing.join(',') + ' got: ' + actions.join(','));

  console.log('\n══════════════════════════════════════════════════');
  console.log(process.exitCode === 1 ? '  ❌  Some Phase 3 tests FAILED'
                                      : '  ✅  All Phase 3 tests PASSED');
  console.log('══════════════════════════════════════════════════\n');
  process.exit(process.exitCode || 0);
}

run().catch(e => { console.error('Runner error:', e); process.exit(1); });
