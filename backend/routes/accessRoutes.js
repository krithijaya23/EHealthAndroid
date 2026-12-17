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
const { protect } = require('../middleware/authMiddleware');

router.use(protect);

router.get('/lookup-user',            lookupUser);
router.post('/share',                shareAccess);
router.post('/accept/:id',           acceptInvitation);      // recipient accepts invitation
router.put('/permissions/:id',        updatePermissions);    // owner updates perms/expiry
router.delete('/revoke/:id',         revokeAccess);
router.get('/granted',               getGrantedAccess);      // Shared By Me
router.get('/shared-with-me',        getSharedWithMe);       // Shared With Me
router.get('/shared-profile/:profileId', getSharedProfileRecords);
router.get('/check/:profileId',      checkAccess);
router.get('/received',              getSharedWithMe); // backward compat

module.exports = router;
