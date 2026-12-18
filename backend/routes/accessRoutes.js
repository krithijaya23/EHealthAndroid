const express = require('express');
const router = express.Router();
const {
  lookupUser,
  shareAccess,
  acceptInvitation,
  updatePermissions,
  revokeAccess,
  getGrantedAccess,
  getSharedWithMe,
  getSharedProfileRecords,
  checkAccess,
} = require('../controllers/accessController');
const { protect, requirePatient, blockPendingDoctors } = require('../middleware/authMiddleware');

router.use(protect);
router.use(blockPendingDoctors);

// Look up any registered user by email (used by both patients and verified doctors)
router.get('/lookup-user', lookupUser);

// ── Grant management — patients only ─────────────────────────────────────────
// Only a patient (record owner) may create, update, or revoke access grants.
router.post('/share',          requirePatient, shareAccess);
router.put('/permissions/:id', requirePatient, updatePermissions);
router.delete('/revoke/:id',   requirePatient, revokeAccess);
router.get('/granted',         requirePatient, getGrantedAccess); // Shared By Me

// ── Recipient operations — patients + verified doctors ────────────────────────
// acceptInvitation: the recipient (doctor or family member) accepts.
router.post('/accept/:id',           acceptInvitation);
router.get('/shared-with-me',        getSharedWithMe);       // Shared With Me
router.get('/received',              getSharedWithMe);        // backward compat
router.get('/shared-profile/:profileId', getSharedProfileRecords);
router.get('/check/:profileId',      checkAccess);

module.exports = router;
