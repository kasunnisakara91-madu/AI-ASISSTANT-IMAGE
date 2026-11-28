export function notFoundHandler(req, res) {
  res.status(404).json({
    success: false,
    error: 'NOT_FOUND',
    message: `Route ${req.method} ${req.originalUrl} not found.`,
  });
}

export function errorHandler(err, _req, res, _next) {
  const status = err.statusCode || err.status || 500;
  if (err.code === 'LIMIT_FILE_SIZE') {
    return res.status(400).json({
      success: false,
      error: 'FILE_TOO_LARGE',
      message: 'Uploaded image exceeds the 20 MB maximum file size.',
    });
  }

  return res.status(status).json({
    success: false,
    error: err.errorCode || 'REQUEST_FAILED',
    message: err.publicMessage || err.message || 'An unexpected server error occurred.',
  });
}
