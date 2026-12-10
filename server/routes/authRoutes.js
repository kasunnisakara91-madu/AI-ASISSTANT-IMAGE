import express from 'express';
import bcrypt from 'bcryptjs';
import User from '../models/User.js';
import { requireAuth, signAuthToken } from '../middleware/auth.js';
import { formatUserSummary, isValidUsername, normalizePhone, normalizeUsername } from '../utils/phone.js';
import { issueStreamTokenForUser } from '../services/streamService.js';

const router = express.Router();

function buildFullUserPayload(user) {
  return {
    ...formatUserSummary(user, user._id, false),
    settings: user.settings,
    blockedUsers: (user.blockedUsers || []).map((id) => String(id)),
  };
}

router.post('/register', async (req, res, next) => {
  try {
    const username = normalizeUsername(req.body?.username);
    const password = typeof req.body?.password === 'string' ? req.body.password : '';
    const confirmPassword = typeof req.body?.confirmPassword === 'string' ? req.body.confirmPassword : '';
    const phoneNumber = normalizePhone(req.body?.phoneNumber);
    const profileName = typeof req.body?.profileName === 'string' ? req.body.profileName.trim() : '';

    if (!isValidUsername(username)) {
      return res.status(400).json({
        success: false,
        message: 'Username must be 3–24 characters using letters, numbers, or underscores.',
      });
    }
    if (password.length < 6 || password.length > 128) {
      return res.status(400).json({
        success: false,
        message: 'Password must be between 6 and 128 characters.',
      });
    }
    if (confirmPassword && password !== confirmPassword) {
      return res.status(400).json({
        success: false,
        message: 'Password and Confirm Password do not match.',
      });
    }
    if (!phoneNumber) {
      return res.status(400).json({
        success: false,
        message: 'Please enter a valid WhatsApp phone number (e.g. +94771234567).',
      });
    }
    if (!profileName || profileName.length > 60) {
      return res.status(400).json({
        success: false,
        message: 'Profile name is required (max 60 characters).',
      });
    }

    const existing = await User.findOne({
      $or: [{ username }, { phoneNumber }],
    }).lean();

    if (existing) {
      const conflictField = existing.username === username ? 'Username' : 'WhatsApp phone number';
      return res.status(409).json({
        success: false,
        message: `${conflictField} is already registered.`,
      });
    }

    const passwordHash = await bcrypt.hash(password, 12);
    const user = await User.create({
      username,
      passwordHash,
      phoneNumber,
      profileName,
      isOnline: true,
      lastSeen: new Date(),
    });

    const token = signAuthToken(user._id);
    let streamAuth = null;
    try {
      streamAuth = await issueStreamTokenForUser(user);
    } catch (streamErr) {
      console.warn('[Stream] User upsert/token failed on register:', streamErr.message);
    }
    return res.status(201).json({
      success: true,
      token,
      streamToken: streamAuth?.token || '',
      streamApiKey: streamAuth?.apiKey || '',
      user: buildFullUserPayload(user),
    });
  } catch (err) {
    if (err?.code === 11000) {
      return res.status(409).json({
        success: false,
        message: 'Username or WhatsApp phone number already exists.',
      });
    }
    next(err);
  }
});

router.post('/login', async (req, res, next) => {
  try {
    const username = normalizeUsername(req.body?.username);
    const password = typeof req.body?.password === 'string' ? req.body.password : '';

    if (!username || !password) {
      return res.status(400).json({
        success: false,
        message: 'Username and password are required.',
      });
    }

    const user = await User.findOne({ username });
    if (!user) {
      return res.status(401).json({
        success: false,
        message: 'Invalid username or password.',
      });
    }

    const matches = await bcrypt.compare(password, user.passwordHash);
    if (!matches) {
      return res.status(401).json({
        success: false,
        message: 'Invalid username or password.',
      });
    }

    user.isOnline = true;
    user.lastSeen = new Date();
    await user.save();

    const token = signAuthToken(user._id);
    let streamAuth = null;
    try {
      streamAuth = await issueStreamTokenForUser(user);
    } catch (streamErr) {
      console.warn('[Stream] User upsert/token failed on login:', streamErr.message);
    }
    return res.json({
      success: true,
      token,
      streamToken: streamAuth?.token || '',
      streamApiKey: streamAuth?.apiKey || '',
      user: buildFullUserPayload(user),
    });
  } catch (err) {
    next(err);
  }
});

router.get('/me', requireAuth, async (req, res) => {
  res.json({
    success: true,
    user: buildFullUserPayload(req.user),
  });
});

router.post('/change-password', requireAuth, async (req, res, next) => {
  try {
    const currentPassword = typeof req.body?.currentPassword === 'string' ? req.body.currentPassword : '';
    const newPassword = typeof req.body?.newPassword === 'string' ? req.body.newPassword : '';

    if (!currentPassword || newPassword.length < 6 || newPassword.length > 128) {
      return res.status(400).json({
        success: false,
        message: 'Provide your current password and a new password (6–128 characters).',
      });
    }

    const valid = await bcrypt.compare(currentPassword, req.user.passwordHash);
    if (!valid) {
      return res.status(401).json({
        success: false,
        message: 'Current password is incorrect.',
      });
    }

    req.user.passwordHash = await bcrypt.hash(newPassword, 12);
    await req.user.save();

    return res.json({
      success: true,
      message: 'Password updated successfully.',
    });
  } catch (err) {
    next(err);
  }
});

export default router;
