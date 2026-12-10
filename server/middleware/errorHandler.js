export function notFoundHandler(req, res) {
  res.status(404).json({
    success: false,
    error: 'NOT_FOUND',
    message: `Route ${req.method} ${req.originalUrl} not found.`,
  });
}

export function errorHandler(err, _req, res, _next) {
  if (err?.code === 'LIMIT_FILE_SIZE') {
    return res.status(400).json({
      success: false,
      error: 'FILE_TOO_LARGE',
      message: 'Uploaded file exceeds the maximum allowed size.',
    });
  }

  if (err?.name === 'CastError') {
    return res.status(400).json({
      success: false,
      error: 'INVALID_ID',
      message: 'Invalid resource identifier.',
    });
  }

  const status = err?.statusCode || err?.status || 500;
  return res.status(status).json({
    success: false,
    error: err?.errorCode || 'REQUEST_FAILED',
    message: status >= 500 ? 'Internal server error.' : (err?.message || 'Request failed.'),
  });
}
