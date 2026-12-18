require('dotenv').config();
require('../models/User');
require('../models/FamilyProfile');
const mongoose = require('mongoose');
const AccessControl = require('../models/AccessControl');
const User = require('../models/User');
const FamilyProfile = require('../models/FamilyProfile');

mongoose.connect(process.env.MONGO_URI)
  .then(async () => {

    // ── 1. All users ──────────────────────────────────────────────────────────
    console.log('\n════════════════════════════════════════');
    console.log('1. ALL USERS');
    console.log('════════════════════════════════════════');
    const users = await User.find({}, 'fullName email role verificationStatus isActive').lean();
    users.forEach(u => console.log(JSON.stringify({
      id: u._id, name: u.fullName, email: u.email,
      role: u.role, verificationStatus: u.verificationStatus, isActive: u.isActive
    })));

    // ── 2. All family profiles ────────────────────────────────────────────────
    console.log('\n════════════════════════════════════════');
    console.log('2. ALL FAMILY PROFILES');
    console.log('════════════════════════════════════════');
    const profiles = await FamilyProfile.find({}, 'profileName actualName ownerUserId isActive').lean();
    profiles.forEach(p => console.log(JSON.stringify({
      id: p._id, profileName: p.profileName, actualName: p.actualName,
      ownerUserId: p.ownerUserId, isActive: p.isActive
    })));

    // ── 3. All access control grants (no limit) ───────────────────────────────
    console.log('\n════════════════════════════════════════');
    console.log('3. ALL ACCESS CONTROL GRANTS');
    console.log('════════════════════════════════════════');
    const grants = await AccessControl.find({})
      .sort({ createdAt: -1 })
      .populate('ownerUserId', 'fullName email role')
      .populate('targetUserId', 'fullName email role verificationStatus')
      .populate('profileId', 'profileName actualName isActive');
    const now = new Date();
    grants.forEach(g => console.log(JSON.stringify({
      id:          g._id,
      owner:       g.ownerUserId ? `${g.ownerUserId.fullName} <${g.ownerUserId.email}>` : '(null)',
      targetEmail: g.targetEmail,
      target:      g.targetUserId ? `${g.targetUserId.fullName} <${g.targetUserId.email}> role=${g.targetUserId.role} vs=${g.targetUserId.verificationStatus}` : '(unpopulated)',
      profile:     g.profileId ? `${g.profileId.actualName || g.profileId.profileName} [isActive=${g.profileId.isActive}]` : '(null=account-level)',
      profileId:   g.profileId ? g.profileId._id : null,
      status:      g.status,
      reallyExpired: now > g.expiryDate,
      expiryDate:  g.expiryDate,
      createdAt:   g.createdAt,
      invitationTokenPresent: !!(g.invitationToken && g.invitationToken.length > 0),
    })));

    // ── 4. What getGrantedAccess returns for Krithi ───────────────────────────
    console.log('\n════════════════════════════════════════');
    console.log('4. SIMULATE getGrantedAccess for Krithi (krithijaya23@gmail.com)');
    console.log('════════════════════════════════════════');
    const krithi = await User.findOne({ email: 'krithijaya23@gmail.com' });
    if (krithi) {
      // expireStaleGrants simulation
      const stale = await AccessControl.find({
        ownerUserId: krithi._id, status: 'active', expiryDate: { $lte: now }
      });
      console.log(`  → expireStaleGrants would flip ${stale.length} grant(s) to 'expired'`);
      stale.forEach(s => console.log(`    stale: ${s._id} profile=${s.profileId}`));

      const byMe = await AccessControl.find({ ownerUserId: krithi._id })
        .sort({ createdAt: -1 })
        .populate('targetUserId', 'fullName email role')
        .populate('profileId', 'profileName actualName');
      console.log(`  → query returns ${byMe.length} grant(s) for Krithi's Shared By Me`);
      byMe.forEach(g => console.log(`    ${g._id} status=${g.status} target=${g.targetEmail} profile=${g.profileId?.actualName || g.profileId?.profileName || 'null'}`));
    } else {
      console.log('  Krithi user not found');
    }

    // ── 5. What getSharedWithMe returns for Joyna ─────────────────────────────
    console.log('\n════════════════════════════════════════');
    console.log('5. SIMULATE getSharedWithMe for Joyna (24b48.krithij@sjec.ac.in)');
    console.log('════════════════════════════════════════');
    const joyna = await User.findOne({ email: '24b48.krithij@sjec.ac.in' });
    if (joyna) {
      console.log(`  Joyna user: role=${joyna.role} verificationStatus=${joyna.verificationStatus} isActive=${joyna.isActive}`);
      console.log(`  isPendingDoctor() = ${joyna.role === 'doctor' && joyna.verificationStatus !== 'verified'}`);

      const sharedWithMe = await AccessControl.find({
        $or: [{ targetUserId: joyna._id }, { targetEmail: joyna.email }],
        status: { $ne: 'revoked' },
      })
        .populate('ownerUserId', 'fullName email')
        .populate('profileId', 'profileName actualName');
      console.log(`  → query returns ${sharedWithMe.length} grant(s) for Joyna's Shared With Me`);
      sharedWithMe.forEach(g => console.log(`    ${g._id} status=${g.status} owner=${g.ownerUserId?.email} profile=${g.profileId?.actualName || g.profileId?.profileName || 'null'} reallyExpired=${now > g.expiryDate}`));
    } else {
      console.log('  Joyna user not found');
    }

    // ── 6. Profile search — does any profile named Kartsius exist anywhere ────
    console.log('\n════════════════════════════════════════');
    console.log('6. PROFILE SEARCH — broad name search');
    console.log('════════════════════════════════════════');
    const allProfiles = await FamilyProfile.find({}).populate('ownerUserId', 'email fullName').lean();
    allProfiles.forEach(p => console.log(JSON.stringify({
      id: p._id, profileName: p.profileName, actualName: p.actualName,
      owner: p.ownerUserId ? p.ownerUserId.email : p.ownerUserId,
      isActive: p.isActive
    })));

    await mongoose.disconnect();
  })
  .catch(e => { console.error('DB error:', e.message); process.exit(1); });
