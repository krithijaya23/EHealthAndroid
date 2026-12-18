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
const { protect, requirePatient } = require('../middleware/authMiddleware');

router.use(protect);
// NOTE: blockPendingDoctors is intentionally NOT applied here.
// Doctors (pending or verified) must be able to see invitations shared with them
// and accept them. The individual write operations (share, update, revoke) are
// already gated by requirePatient, which blocks all doctors. The shared-profile
// record read is gated by grant checks in the controller.

// Look up any registered user by email (used by both patients and verified doctors)
router.get('/lookup-user', lookupUser);

// ── Grant management — patients only ─────────────────────────────────────────
// Only a patient (record owner) may create, update, or revoke access grants.
router.post('/share',          requirePatient, shareAccess);
router.put('/permissions/:id', requirePatient, updatePermissions);
router.delete('/revoke/:id',   requirePatient, revokeAccess);
router.get('/granted',         requirePatient, getGrantedAccess); // Shared By Me

// ── Recipient operations — any authenticated user (patient or doctor) ─────────
// acceptInvitation: the recipient accepts the pending invitation.
// shared-with-me: list all grants where I am the recipient (pending + active + expired).
// shared-profile: load records for an active shared profile.
router.post('/accept/:id',               acceptInvitation);
router.get('/shared-with-me',            getSharedWithMe);       // Shared With Me
router.get('/received',                  getSharedWithMe);        // backward compat
router.get('/shared-profile/:profileId', getSharedProfileRecords);
router.get('/check/:profileId',          checkAccess);

module.exports = router;
