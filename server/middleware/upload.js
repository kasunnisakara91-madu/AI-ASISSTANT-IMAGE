import multer from 'multer';

const ALLOWED_MIMES = new Set(['image/jpeg', 'image/jpg', 'image/png', 'image/webp']);
const MAX_FILE_SIZE_BYTES = 20 * 1024 * 1024;

export const uploadReferenceImages = multer({
  storage: multer.memoryStorage(),
  limits: {
    fileSize: MAX_FILE_SIZE_BYTES,
    files: 4,
  },
  fileFilter(_req, file, cb) {
    const mime = (file.mimetype || '').toLowerCase();
    if (ALLOWED_MIMES.has(mime)) {
      cb(null, true);
    } else {
      cb(new Error('Unsupported file format. Only JPG, JPEG, PNG, and WEBP are allowed.'));
    }
  },
});
