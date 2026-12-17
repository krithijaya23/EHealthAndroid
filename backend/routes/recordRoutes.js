const express  = require('express');
const router   = express.Router();
const {
  ocrExtract, uploadRecord, getRecords, getRecord,
  downloadRecord, serveFile, updateRecord, deleteRecord,
} = require('../controllers/recordController');
const { protect }                              = require('../middleware/authMiddleware');
const upload                                   = require('../middleware/uploadMiddleware');

router.use(protect);

// OCR-only: no persistence needed — use memory storage
router.post('/ocr-extract', upload.memory.single('file'), ocrExtract);

// Full upload: save to disk, read buffer for OCR, then store metadata + file path
router.post('/upload', upload.single('file'), upload.attach, uploadRecord);

router.get('/',                     getRecords);
router.get('/detail/:id',           getRecord);
router.get('/detail/:id/download',  downloadRecord);   // text data export (existing)
router.get('/detail/:id/file',      serveFile);        // serve original uploaded file
router.put('/:id',                  updateRecord);
router.delete('/:id',               deleteRecord);

module.exports = router;
