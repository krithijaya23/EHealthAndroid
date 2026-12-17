const multer = require('multer');
const path   = require('path');
const fs     = require('fs');

// ─── Ensure uploads directory exists ─────────────────────────────────────────
const UPLOADS_DIR = path.join(__dirname, '..', 'uploads');
if (!fs.existsSync(UPLOADS_DIR)) fs.mkdirSync(UPLOADS_DIR, { recursive: true });

// ─── Disk storage — persists the original file for later download ─────────────
const diskStorage = multer.diskStorage({
  destination: (req, file, cb) => {
    cb(null, UPLOADS_DIR);
  },
  filename: (req, file, cb) => {
    // Format: <timestamp>-<random>.<ext>
    const ext  = path.extname(file.originalname).toLowerCase();
    const name = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}${ext}`;
    cb(null, name);
  },
});

// ─── File filter ──────────────────────────────────────────────────────────────
const fileFilter = (req, file, cb) => {
  const allowed = /jpeg|jpg|png|pdf/;
  const extOk   = allowed.test(path.extname(file.originalname).toLowerCase());
  const mimeOk  = allowed.test(file.mimetype);
  if (extOk && mimeOk) return cb(null, true);
  cb(new Error('Only JPG, PNG, and PDF files are allowed'));
};

const MAX_SIZE = parseInt(process.env.MAX_FILE_SIZE) || 10 * 1024 * 1024;

// ─── Default upload: saves to disk AND makes buffer available ─────────────────
// We read the saved file back into req.file.buffer so OCR still works
const upload = multer({
  storage: diskStorage,
  limits:  { fileSize: MAX_SIZE },
  fileFilter,
});

// ─── Memory-only upload: for OCR-extract endpoint (no persistence needed) ─────
const uploadMemory = multer({
  storage: multer.memoryStorage(),
  limits:  { fileSize: MAX_SIZE },
  fileFilter,
});

// ─── Middleware: after disk save, read file into buffer for OCR ───────────────
const attachBuffer = (req, res, next) => {
  if (!req.file || !req.file.path) return next();
  try {
    req.file.buffer = fs.readFileSync(req.file.path);
  } catch (e) {
    console.error('Failed to read saved file into buffer:', e.message);
  }
  next();
};

module.exports         = upload;
module.exports.memory  = uploadMemory;
module.exports.attach  = attachBuffer;
module.exports.UPLOADS_DIR = UPLOADS_DIR;
