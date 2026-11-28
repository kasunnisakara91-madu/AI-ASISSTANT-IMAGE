import 'dotenv/config';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import { connectDatabase } from './models/ImageLimitModel.js';
import imageRoutes from './routes/imageRoutes.js';
import { errorHandler, notFoundHandler } from './middleware/errorHandler.js';

const app = express();
const port = Number(process.env.PORT) || 3000;

app.set('trust proxy', 1);
app.use(helmet());

const allowedOrigins = (process.env.APP_ORIGIN || '')
  .split(',')
  .map((o) => o.trim())
  .filter(Boolean);

app.use(
  cors({
    origin(origin, callback) {
      // Allow native mobile clients with no Origin header or explicitly allowed origins
      if (!origin || allowedOrigins.length === 0 || allowedOrigins.includes(origin)) {
        return callback(null, true);
      }
      return callback(new Error('Origin not allowed by CORS'));
    },
    exposedHeaders: ['X-Session-Token'],
  })
);

app.use(express.json({ limit: '1mb' }));

const apiRateLimiter = rateLimit({
  windowMs: 60 * 1000,
  max: 60,
  standardHeaders: true,
  legacyHeaders: false,
  message: {
    success: false,
    error: 'TOO_MANY_REQUESTS',
    message: 'Too many requests. Please slow down and try again shortly.',
  },
});

app.use('/api', apiRateLimiter);

app.get('/api/health', (_req, res) => {
  const apiKeyConfigured = Boolean(process.env.OPENAI_API_KEY && process.env.OPENAI_API_KEY.trim());
  res.json({
    ok: apiKeyConfigured,
    status: apiKeyConfigured ? 'healthy' : 'missing_openai_key',
    model: process.env.OPENAI_IMAGE_MODEL || 'gpt-image-2.6-flare',
    editModel: process.env.OPENAI_EDIT_MODEL || 'gpt-image-2.6-sunburst',
    timestamp: new Date().toISOString(),
  });
});

app.use('/api/image', imageRoutes);
app.use(notFoundHandler);
app.use(errorHandler);

async function start() {
  if (!process.env.OPENAI_API_KEY) {
    console.warn('[WARN] OPENAI_API_KEY is not set. Image generation requests will return a configuration error.');
  }
  await connectDatabase();
  app.listen(port, () => {
    console.log(`AI Assistant Image Generator backend listening on port ${port}`);
  });
}

start().catch((err) => {
  console.error('Failed to start backend server:', err.message);
  process.exit(1);
});
