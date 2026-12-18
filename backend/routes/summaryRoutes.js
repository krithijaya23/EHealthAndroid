const express = require('express');
const router = express.Router();
const { getHealthSummary, getSharedSummary } = require('../controllers/summaryController');
const { protect, requirePatient, blockPendingDoctors } = require('../middleware/authMiddleware');

router.use(protect);
router.use(blockPendingDoctors);

// Own summary — patients only (doctors use sharedSummary via grant)
router.get('/', requirePatient, getHealthSummary);

// Shared summary — patients + verified doctors (grant checked in controller)
router.get('/shared/:ownerUserId', getSharedSummary);

module.exports = router;
