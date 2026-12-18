const express  = require('express');
const router   = express.Router();
const {
  ocrExtract, uploadRecord, getRecords, getRecord,
  downloadRecord, serveFile, updateRecord, deleteRecord,
} = require('../controllers/recordController');
const { protect, requirePatient, blockPendingDoctors } = require('../middleware/authMiddleware');
const upload = require('../middleware/uploadMiddleware');

// Every record route requires a valid JWT
router.use(protect);

// Every record route additionally blocks pending (unverified) doctors.
// Verified doctors reach the controller, which runs canAccessRecord() —
// a full ownership + active-grant + expiry + profile-scope check.
router.use(blockPendingDoctors);

// ── Write operations — patients only ─────────────────────────────────────────
// requirePatient blocks verified doctors from uploading, editing, or deleting.
// Legitimate family-member write grants are validated INSIDE the controller
// via canAccessRecord() / getUsableGrant() — not by requirePatient.
// Family-member accounts have role 'patient', so requirePatient does not block them.
router.post('/ocr-extract', requirePatient, upload.memory.single('file'), ocrExtract);
router.post('/upload',      requirePatient, upload.single('file'), upload.attach, uploadRecord);
router.put('/:id',          requirePatient, updateRecord);
router.delete('/:id',       requirePatient, deleteRecord);

// ── Read operations — patients + verified doctors (grant-checked in controller) ──
router.get('/',                    getRecords);
router.get('/detail/:id',          getRecord);
router.get('/detail/:id/download', downloadRecord);
router.get('/detail/:id/file',     serveFile);

module.exports = router;
