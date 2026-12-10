import mongoose from 'mongoose';

const DEFAULT_LOCAL_MONGO_URI = 'mongodb://127.0.0.1:27017/chat_lanka';

export async function connectDatabase() {
  const configured = process.env.MONGODB_URI;
  const usingFallbackLocal =
    !configured || configured.trim() === '' || configured.trim() === 'NONE' || configured.trim() === 'local';
  const uri = usingFallbackLocal ? DEFAULT_LOCAL_MONGO_URI : configured.trim();

  mongoose.set('strictQuery', true);
  try {
    await mongoose.connect(uri, {
      autoIndex: true,
      serverSelectionTimeoutMS: 10000,
    });
    const mode = uri.startsWith('mongodb://127.0.0.1') || uri.startsWith('mongodb://localhost')
      ? 'Local MongoDB'
      : 'MongoDB Atlas';
    console.log(`Connected to ${mode}`);
  } catch (err) {
    if (usingFallbackLocal) {
      throw new Error(
        `Could not connect to local MongoDB at ${DEFAULT_LOCAL_MONGO_URI}. ` +
          `Start local MongoDB Community Server OR set a MongoDB Atlas MONGODB_URI inside server/.env. (${err.message})`
      );
    }
    throw err;
  }
}
