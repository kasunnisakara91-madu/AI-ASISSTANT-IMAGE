import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const serverDir = path.resolve(__dirname, '..');
const envPath = path.join(serverDir, '.env');

if (!fs.existsSync(envPath)) {
  const jwtSecret = crypto.randomBytes(32).toString('hex');
  const content = [
    '# Auto-generated for CHAT LANKA localhost development',
    '# To use MongoDB Atlas instead of local MongoDB, replace MONGODB_URI below:',
    'MONGODB_URI=mongodb://127.0.0.1:27017/chat_lanka',
    `JWT_SECRET=${jwtSecret}`,
    'PORT=3000',
    'HOST=0.0.0.0',
    'APP_ORIGIN=*',
    'MAX_UPLOAD_MB=25',
    'STREAM_API_KEY=',
    'STREAM_API_SECRET=',
    '',
  ].join('\n');

  fs.writeFileSync(envPath, content, 'utf8');
  console.log('Created server/.env for localhost with a secure random JWT_SECRET.');
} else {
  console.log('Using existing server/.env');
}
