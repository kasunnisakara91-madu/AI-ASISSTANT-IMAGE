import mongoose from 'mongoose';

const userSchema = new mongoose.Schema(
  {
    username: {
      type: String,
      required: true,
      unique: true,
      lowercase: true,
      trim: true,
      minlength: 3,
      maxlength: 24,
    },
    passwordHash: {
      type: String,
      required: true,
    },
    phoneNumber: {
      type: String,
      required: true,
      unique: true,
      trim: true,
    },
    profileName: {
      type: String,
      required: true,
      trim: true,
      maxlength: 60,
    },
    bio: {
      type: String,
      default: 'Hey there! I am using CHAT LANKA.',
      maxlength: 180,
    },
    avatarUrl: {
      type: String,
      default: '',
    },
    isOnline: {
      type: Boolean,
      default: false,
    },
    lastSeen: {
      type: Date,
      default: Date.now,
    },
    blockedUsers: [
      {
        type: mongoose.Schema.Types.ObjectId,
        ref: 'User',
      },
    ],
    settings: {
      darkMode: { type: Boolean, default: true },
      notifications: {
        messages: { type: Boolean, default: true },
        groups: { type: Boolean, default: true },
        calls: { type: Boolean, default: true },
        sound: { type: Boolean, default: true },
      },
      privacy: {
        lastSeen: { type: String, enum: ['everyone', 'contacts', 'nobody'], default: 'everyone' },
        profilePhoto: { type: String, enum: ['everyone', 'contacts', 'nobody'], default: 'everyone' },
        readReceipts: { type: Boolean, default: true },
      },
    },
  },
  { timestamps: true }
);

userSchema.index({ username: 1 }, { unique: true });
userSchema.index({ phoneNumber: 1 }, { unique: true });

export default mongoose.model('User', userSchema);
