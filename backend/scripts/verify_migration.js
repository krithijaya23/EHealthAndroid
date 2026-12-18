/**
 * Verifies migration results by reading raw MongoDB documents
 * (bypasses Mongoose schema so we see fields exactly as stored in Atlas).
 */
require('dotenv').config();
const mongoose = require('mongoose');

async function verify() {
  await mongoose.connect(process.env.MONGO_URI);
  const db = mongoose.connection.db;
  const users = await db.collection('users')
    .find({}, { projection: { email: 1, role: 1, verificationStatus: 1, isActive: 1 } })
    .toArray();

  console.log('\n── Raw MongoDB user documents ───────────────────────');
  users.forEach(u => {
    const vs = u.verificationStatus !== undefined ? u.verificationStatus : '*** MISSING ***';
    console.log(`  ${(u.role || '?').padEnd(8)} | verificationStatus=${vs.padEnd(10)} | ${u.email}`);
  });

  // Summary counts
  const missingDoctor  = users.filter(u => u.role === 'doctor'  && u.verificationStatus === undefined).length;
  const pendingDoctor  = users.filter(u => u.role === 'doctor'  && u.verificationStatus === 'pending').length;
  const verifiedDoctor = users.filter(u => u.role === 'doctor'  && u.verificationStatus === 'verified').length;
  const verifiedPatient = users.filter(u => u.role === 'patient' && u.verificationStatus === 'verified').length;
  const missingPatient = users.filter(u => u.role === 'patient' && u.verificationStatus === undefined).length;

  console.log('\n── Summary ──────────────────────────────────────────');
  console.log(`  Doctors  → pending : ${pendingDoctor}`);
  console.log(`  Doctors  → verified: ${verifiedDoctor}`);
  console.log(`  Doctors  → MISSING : ${missingDoctor}  ← must be 0`);
  console.log(`  Patients → verified: ${verifiedPatient}`);
  console.log(`  Patients → MISSING : ${missingPatient}  ← must be 0`);

  if (missingDoctor === 0 && missingPatient === 0) {
    console.log('\n✅  Migration verified — all accounts have verificationStatus.');
  } else {
    console.log('\n❌  Migration incomplete — some accounts still missing verificationStatus.');
    process.exitCode = 1;
  }

  await mongoose.disconnect();
}

verify().catch(err => { console.error('Error:', err.message); process.exit(1); });
