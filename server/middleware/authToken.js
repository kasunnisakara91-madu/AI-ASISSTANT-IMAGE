import crypto from 'node:crypto';
import jwt from 'jsonwebtoken';

const FALLBACK_EPHEMERAL_SECRET = crypto.randomBytes(32).toString('hex');

function getSigningSecret() {
  return process.env.TOKEN_SECRET && process.env.TOKEN_SECRET.trim().length >= 16
    ? process.env.TOKEN_SECRET.trim()
    : FALLBACK_EPHEMERAL_SECRET;
}

/**
 * Verifies a server-issued signed installation token, or issues a new one bound
 * to a validated installation ID so clients cannot spoof arbitrary user IDs.
 */
export function resolveAuthenticatedUser(req, res, next) {
  const secret = getSigningSecret();
  const authHeader = req.get('Authorization') || '';
  const bearerToken = authHeader.startsWith('Bearer ') ? authHeader.slice(7).trim() : '';

  if (bearerToken) {
    try {
      const decoded = jwt.verify(bearerToken, secret, { algorithms: ['HS256'] });
      if (decoded && typeof decoded.uid === 'string' && decoded.uid.length > 8) {
        req.userIdentity = { userId: decoded.uid, token: bearerToken };
        return next();
      }
    } catch {
      // Fall through to issue a fresh signed identity token tied to X-Install-Id
    }
  }

  const rawInstallId = String(req.get('X-Install-Id') || '').trim();
  const sanitizedInstallId = /^[a-zA-Z0-9_-]{12,80}$/.test(rawInstallId)
    ? rawInstallId
    : crypto.randomUUID();

  const hashedUserId = crypto
    .createHmac('sha256', secret)
    .update(sanitizedInstallId)
    .digest('hex')
    .slice(0, 32);

  const uid = `anon_${hashedUserId}`;
  const signedToken = jwt.sign({ uid }, secret, { algorithm: 'HS256', expiresIn: '30d' });
  res.setHeader('X-Session-Token', signedToken);
  req.userIdentity = { userId: uid, token: signedToken };
  return next();
}
