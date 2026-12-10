import 'dotenv/config';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import mongoose from 'mongoose';
import { Server } from 'socket.io';
import { connectDatabase } from './config/db.js';
import { UPLOADS_DIR } from './middleware/upload.js';
import { errorHandler, notFoundHandler } from './middleware/errorHandler.js';
import authRoutes from './routes/authRoutes.js';
import userRoutes from './routes/userRoutes.js';
import contactRoutes from './routes/contactRoutes.js';
import chatRoutes from './routes/chatRoutes.js';
import messageRoutes from './routes/messageRoutes.js';
import statusRoutes from './routes/statusRoutes.js';
import callRoutes from './routes/callRoutes.js';
import uploadRoutes from './routes/uploadRoutes.js';
import streamRoutes from './routes/streamRoutes.js';
import { isStreamConfigured } from './services/streamService.js';
import { registerSocketHandlers } from './socket/socketHandler.js';

const app = express();
const server = http.createServer(app);
const port = Number(process.env.PORT) || 3000;
const host = process.env.HOST || '0.0.0.0';

app.set('trust proxy', 1);
app.use(
  helmet({
    crossOriginResourcePolicy: { policy: 'cross-origin' },
  })
);

const allowedOrigins = (process.env.APP_ORIGIN || '')
  .split(',')
  .map((o) => o.trim())
  .filter(Boolean);

const corsOptions = {
  origin(origin, callback) {
    if (!origin || allowedOrigins.length === 0 || allowedOrigins.includes('*') || allowedOrigins.includes(origin)) {
      return callback(null, true);
    }
    return callback(new Error('Origin not allowed by CORS'));
  },
  credentials: true,
};

app.use(cors(corsOptions));
app.use(express.json({ limit: '2mb' }));

const io = new Server(server, {
  cors: corsOptions,
  pingTimeout: 30000,
});
app.set('io', io);
registerSocketHandlers(io);

const apiLimiter = rateLimit({
  windowMs: 60 * 1000,
  max: 180,
  standardHeaders: true,
  legacyHeaders: false,
});
app.use('/api', apiLimiter);

// Serve uploaded media safely with path traversal confinement
app.get('/uploads/:filename', (req, res) => {
  const safeName = path.basename(req.params.filename || '');
  const resolved = path.resolve(UPLOADS_DIR, safeName);
  if (!resolved.startsWith(UPLOADS_DIR + path.sep)) {
    return res.status(400).json({ success: false, message: 'Invalid file path.' });
  }
  res.setHeader('X-Content-Type-Options', 'nosniff');
  return res.sendFile(resolved, (err) => {
    if (err && !res.headersSent) {
      res.status(404).json({ success: false, message: 'Media file not found.' });
    }
  });
});

app.get('/api/health', (_req, res) => {
  res.json({
    ok: true,
    service: 'CHAT LANKA Backend',
    database: mongoose.connection.readyState === 1 ? 'connected' : 'disconnected',
    streamConfigured: isStreamConfigured(),
    timestamp: new Date().toISOString(),
  });
});

app.use('/api/auth', authRoutes);
app.use('/api/users', userRoutes);
app.use('/api/contacts', contactRoutes);
app.use('/api/chats', chatRoutes);
app.use('/api/messages', messageRoutes);
app.use('/api/status', statusRoutes);
app.use('/api/calls', callRoutes);
app.use('/api/upload', uploadRoutes);
app.use('/api/stream', streamRoutes);

app.use(notFoundHandler);
app.use(errorHandler);

function getLocalIpv4Addresses() {
  const nets = os.networkInterfaces();
  const ips = [];
  for (const name of Object.keys(nets)) {
    for (const net of nets[name] || []) {
      if (net.family === 'IPv4' && !net.internal) {
        ips.push(net.address);
      }
    }
  }
  return ips;
}

async function start() {
  if (!process.env.JWT_SECRET || process.env.JWT_SECRET.trim().length < 16) {
    console.warn('[WARN] JWT_SECRET is not set or too short. Using ephemeral runtime secret; set JWT_SECRET in server/.env.');
  }
  await connectDatabase();
  server.listen(port, host, () => {
    console.log(`\n========================================`);
    console.log(`CHAT LANKA server is running!`);
    console.log(`  Local PC:         http://localhost:${port}/api/health`);
    console.log(`  Android Emulator: http://10.0.2.2:${port}`);
    const lanIps = getLocalIpv4Addresses();
    lanIps.forEach((ip) => {
      console.log(`  Phone (Wi-Fi):    http://${ip}:${port}`);
    });
    console.log(`  Phone (USB ADB):  adb reverse tcp:${port} tcp:${port} -> http://localhost:${port}`);
    console.log(`========================================\n`);
  });
}

start().catch((err) => {
  console.error('Failed to start CHAT LANKA server:', err.message);
  process.exit(1);
});
