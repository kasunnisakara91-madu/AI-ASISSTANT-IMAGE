import crypto from 'node:crypto';
import jwt from 'jsonwebtoken';
import User from '../models/User.js';

const EPHEMERAL_FALLBACK_SECRET = crypto.randomBytes(32).toString('hex');

export function getJwtSecret() {
  const configured = process.env.JWT_SECRET;
  if (configured && configured.trim().length >= 16 && configured.trim() !== 'NONE') {
    return configured.trim();
  }
  return EPHEMERAL_FALLBACK_SECRET;
}

export function signAuthToken(userId) {
  return jwt.sign({ sub: String(userId) }, getJwtSecret(), {
    algorithm: 'HS256',
    expiresIn: '30d',
  });
}

export function verifyAuthToken(token) {
  return jwt.verify(token, getJwtSecret(), { algorithms: ['HS256'] });
}

export async function requireAuth(req, res, next) {
  try {
    const authHeader = req.get('Authorization') || '';
    const token = authHeader.startsWith('Bearer ') ? authHeader.slice(7).trim() : '';
    if (!token) {
      return res.status(401).json({ success: false, error: 'UNAUTHORIZED', message: 'Authentication required.' });
    }

    const decoded = verifyAuthToken(token);
    const user = await User.findById(decoded.sub);
    if (!user) {
      return res.status(401).json({ success: false, error: 'UNAUTHORIZED', message: 'Account not found.' });
    }

    req.user = user;
    req.userId = String(user._id);
    return next();
  } catch {
    return res.status(401).json({ success: false, error: 'INVALID_TOKEN', message: 'Session expired or invalid.' });
  }
}
