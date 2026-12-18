const express = require('express');
const router = express.Router();
const { getAnalytics, getDashboardStats } = require('../controllers/analyticsController');
const { protect, blockPendingDoctors } = require('../middleware/authMiddleware');

router.use(protect);
router.use(blockPendingDoctors);

// Both patients and verified doctors can access analytics.
// Doctors: the controller filters to records covered by their active access grants.
// Patients: the controller uses the owner/uploader filter as before.
router.get('/dashboard', getDashboardStats);
router.get('/', getAnalytics);

module.exports = router;
