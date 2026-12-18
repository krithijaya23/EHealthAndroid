const express = require('express');
const router = express.Router();
const { getProfiles, getProfile, createProfile, updateProfile, deleteProfile } =
  require('../controllers/profileController');
const { protect, requirePatient, blockPendingDoctors } = require('../middleware/authMiddleware');

router.use(protect);
router.use(blockPendingDoctors);

// Profile management is exclusively for patients.
// Doctors must never create, edit, or delete patient profiles.
router.get('/',      requirePatient, getProfiles);
router.get('/:id',   requirePatient, getProfile);
router.post('/',     requirePatient, createProfile);
router.put('/:id',   requirePatient, updateProfile);
router.delete('/:id',requirePatient, deleteProfile);

module.exports = router;
