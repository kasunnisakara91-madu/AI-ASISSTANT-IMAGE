import mongoose from 'mongoose';

export async function connectDatabase() {
  const uri = process.env.MONGODB_URI;
  if (!uri || uri.trim() === '' || uri.trim() === 'NONE') {
    throw new Error('MONGODB_URI environment variable is required. Configure your MongoDB Atlas connection string.');
  }

  mongoose.set('strictQuery', true);
  await mongoose.connect(uri.trim(), {
    autoIndex: true,
    serverSelectionTimeoutMS: 10000,
  });
  console.log('Connected to MongoDB Atlas');
}
