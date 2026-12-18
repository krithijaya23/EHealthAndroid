/**
 * Migration: set verificationStatus for existing users
 *
 * Uses the raw MongoDB driver (bypasses Mongoose strict mode) to ensure
 * the field is written even on documents that pre-date the schema change.
 *
 * Rules (idempotent):
 *  - Doctors  with missing verificationStatus → set to 'pending'
 *  - Patients with missing verificationStatus → set to 'verified'
 *  - Any account that already has verificationStatus → untouched
 *
 * Run with:  node scripts/migrate_verification_status.js
 */
require('dotenv').config();
const mongoose = require('mongoose');

async function migrate() {
  console.log('Connecting to MongoDB (raw driver)…');
  await mongoose.connect(process.env.MONGO_URI);
  const col = mongoose.connection.db.collection('users');

  // ── Doctors with no verificationStatus → 'pending' ──────────────────────
  const doctorResult = await col.updateMany(
    { role: 'doctor',  verificationStatus: { $exists: false } },
    { $set: { verificationStatus: 'pending' } }
  );

  // ── Patients with no verificationStatus → 'verified' ────────────────────
  const patientResult = await col.updateMany(
    { role: 'patient', verificationStatus: { $exists: false } },
    { $set: { verificationStatus: 'verified' } }
  );

  console.log(`Doctors  updated → pending  : ${doctorResult.modifiedCount}`);
  console.log(`Patients updated → verified : ${patientResult.modifiedCount}`);

  // ── Verification: print post-migration state via raw driver ──────────────
  console.log('\n── Post-migration state (raw MongoDB) ───────────────');
  const users = await col
    .find({}, { projection: { email: 1, role: 1, verificationStatus: 1 } })
    .toArray();

  let allOk = true;
  users.forEach(u => {
    const vs = u.verificationStatus !== undefined ? u.verificationStatus : '*** MISSING ***';
    if (u.verificationStatus === undefined) allOk = false;
    console.log(`  ${(u.role || '?').padEnd(8)} | verificationStatus=${vs.padEnd(10)} | ${u.email}`);
  });

  const missingCount = users.filter(u => u.verificationStatus === undefined).length;
  console.log('\n── Summary ──────────────────────────────────────────');
  console.log(`  Doctors  → pending  : ${users.filter(u => u.role === 'doctor'  && u.verificationStatus === 'pending').length}`);
  console.log(`  Doctors  → verified : ${users.filter(u => u.role === 'doctor'  && u.verificationStatus === 'verified').length}`);
  console.log(`  Patients → verified : ${users.filter(u => u.role === 'patient' && u.verificationStatus === 'verified').length}`);
  console.log(`  Missing             : ${missingCount}  ← must be 0`);

  if (allOk) {
    console.log('\n✅  Migration complete — all accounts have verificationStatus.');
  } else {
    console.log('\n❌  Migration incomplete — re-run to retry.');
    process.exitCode = 1;
  }

  await mongoose.disconnect();
}

migrate().catch(err => {
  console.error('Migration error:', err.message);
  process.exit(1);
});
