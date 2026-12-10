import express from 'express';
import { requireAuth } from '../middleware/auth.js';
import { uploadMediaFile } from '../middleware/upload.js';

const router = express.Router();
router.use(requireAuth);

router.post('/', uploadMediaFile.single('file'), (req, res) => {
  if (!req.file) {
    return res.status(400).json({ success: false, message: 'No file uploaded.' });
  }

  const relativeUrl = `/uploads/${req.file.filename}`;
  return res.status(201).json({
    success: true,
    file: {
      url: relativeUrl,
      fileName: req.file.originalname || req.file.filename,
      fileSize: req.file.size,
      mimeType: req.file.mimetype,
    },
  });
});

export default router;
