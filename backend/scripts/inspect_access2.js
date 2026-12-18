require('dotenv').config();
require('../models/User');
require('../models/FamilyProfile');
const mongoose = require('mongoose');
const AccessControl = require('../models/AccessControl');

mongoose.connect(process.env.MONGO_URI)
  .then(async () => {
    // Find grants where either owner or target is Krithi or Joyna
    const docs = await AccessControl.find({
      $or: [
        { 'targetEmail': '24b48.krithij@sjec.ac.in' },
        { 'targetEmail': 'krithijaya23@gmail.com' },
      ]
    })
      .sort({ createdAt: -1 })
      .populate('ownerUserId', 'fullName email role')
      .populate('targetUserId', 'fullName email role')
      .populate('profileId', 'profileName actualName');

    console.log('=== ALL GRANTS INVOLVING JOYNA OR KRITHI ===');
    docs.forEach(d => {
      console.log(JSON.stringify({
        id:          d._id,
        owner:       d.ownerUserId ? d.ownerUserId.email : '?',
        targetEmail: d.targetEmail,
        profile:     d.profileId ? (d.profileId.actualName || d.profileId.profileName) : 'null',
        profileId:   d.profileId ? d.profileId._id : null,
        status:      d.status,
        isExpiredNow: new Date() > d.expiryDate,
        expiryDate:  d.expiryDate,
        createdAt:   d.createdAt,
      }));
    });

    // Also check FamilyProfile — does "Kartsius" exist?
    const FamilyProfile = require('../models/FamilyProfile');
    const profiles = await FamilyProfile.find({
      $or: [
        { profileName: { $regex: 'kartsi', $options: 'i' } },
        { actualName:  { $regex: 'kartsi', $options: 'i' } },
      ]
    });
    console.log('\n=== KARTSIUS PROFILE SEARCH ===');
    console.log(JSON.stringify(profiles, null, 2));

    await mongoose.disconnect();
  })
  .catch(e => { console.error('DB error:', e.message); process.exit(1); });
