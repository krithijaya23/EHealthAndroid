require('dotenv').config();
// Must require all models before using populate() across refs
require('../models/User');
require('../models/FamilyProfile');
const mongoose = require('mongoose');
const AccessControl = require('../models/AccessControl');

mongoose.connect(process.env.MONGO_URI)
  .then(async () => {
    const docs = await AccessControl.find({})
      .sort({ createdAt: -1 })
      .limit(10)
      .populate('ownerUserId', 'fullName email role')
      .populate('targetUserId', 'fullName email role')
      .populate('profileId', 'profileName actualName');

    if (!docs.length) {
      console.log('=== NO ACCESS CONTROL DOCUMENTS FOUND ===');
    } else {
      console.log('=== RECENT ACCESS CONTROL DOCUMENTS ===');
      docs.forEach(d => {
        console.log(JSON.stringify({
          id:          d._id,
          owner:       d.ownerUserId ? { name: d.ownerUserId.fullName, email: d.ownerUserId.email } : '(unpopulated)',
          targetEmail: d.targetEmail,
          target:      d.targetUserId ? { name: d.targetUserId.fullName, email: d.targetUserId.email, role: d.targetUserId.role } : '(unpopulated or null)',
          profile:     d.profileId   ? { name: d.profileId.actualName || d.profileId.profileName, id: d.profileId._id } : '(null = account-level)',
          status:      d.status,
          canView:     d.canView,
          canUpload:   d.canUpload,
          canEdit:     d.canEdit,
          expiryDate:  d.expiryDate,
          createdAt:   d.createdAt,
        }, null, 2));
      });
    }
    await mongoose.disconnect();
  })
  .catch(e => { console.error('DB error:', e.message); process.exit(1); });
