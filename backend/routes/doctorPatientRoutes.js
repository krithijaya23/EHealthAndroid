const express = require('express');
const router  = express.Router();
const {
  lookupDoctor,
  addDoctor,
  getMyDoctors,
  removeDoctor,
} = require('../controllers/doctorPatientController');
const { protect, requirePatient, blockPendingDoctors } = require('../middleware/authMiddleware');

router.use(protect);
router.use(blockPendingDoctors);

// All doctor-patient relationship management is patients-only
router.use(requirePatient);

router.get('/lookup',              lookupDoctor);           // validate email before adding
router.post('/add',                addDoctor);              // add a verified doctor
router.get('/my-doctors',          getMyDoctors);           // list all added doctors
router.delete('/remove/:doctorId', removeDoctor);           // remove a doctor

module.exports = router;
