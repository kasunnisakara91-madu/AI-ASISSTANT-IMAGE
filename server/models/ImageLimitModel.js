import { MongoClient } from 'mongodb';

export const COLLECTION_NAME = 'image_generation_limits';

let client = null;
let collection = null;

export async function connectDatabase() {
  const uri = process.env.MONGODB_URI;
  if (!uri) {
    throw new Error('MONGODB_URI environment variable is required to persist generation limits.');
  }
  client = new MongoClient(uri, { maxPoolSize: 20 });
  await client.connect();
  const db = client.db();
  collection = db.collection(COLLECTION_NAME);
  await collection.createIndex({ userId: 1 }, { unique: true });
  return collection;
}

export function getLimitsCollection() {
  if (!collection) {
    throw new Error('MongoDB limits collection is not initialized.');
  }
  return collection;
}
