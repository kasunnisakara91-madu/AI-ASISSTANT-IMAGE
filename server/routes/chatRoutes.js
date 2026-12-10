import express from 'express';
import Chat from '../models/Chat.js';
import Message from '../models/Message.js';
import User from '../models/User.js';
import { requireAuth } from '../middleware/auth.js';
import { formatUserSummary } from '../utils/phone.js';

const router = express.Router();
router.use(requireAuth);

export async function serializeChat(chat, currentUserId) {
  const populated = await Chat.findById(chat._id)
    .populate('participants')
    .populate({
      path: 'lastMessage',
      populate: { path: 'senderId', select: 'username profileName avatarUrl phoneNumber' },
    })
    .lean();

  if (!populated) return null;

  const unreadCount = await Message.countDocuments({
    chatId: populated._id,
    senderId: { $ne: currentUserId },
    readBy: { $ne: currentUserId },
    deletedFor: { $ne: currentUserId },
  });

  const participants = (populated.participants || []).map((p) => {
    const blockedByTarget = (p.blockedUsers || []).some((id) => String(id) === String(currentUserId));
    return formatUserSummary(p, currentUserId, blockedByTarget);
  });

  const lm = populated.lastMessage;
  return {
    id: String(populated._id),
    type: populated.type,
    name: populated.name || '',
    description: populated.description || '',
    avatarUrl: populated.avatarUrl || '',
    participants,
    admins: (populated.admins || []).map((a) => String(a)),
    createdBy: String(populated.createdBy),
    unreadCount,
    updatedAt: populated.updatedAt,
    lastMessage: lm
      ? {
          id: String(lm._id),
          type: lm.type,
          text: lm.deletedForEveryone ? 'This message was deleted' : lm.text,
          senderId: lm.senderId ? String(lm.senderId._id) : '',
          senderName: lm.senderId?.profileName || '',
          createdAt: lm.createdAt,
          deletedForEveryone: Boolean(lm.deletedForEveryone),
        }
      : null,
  };
}

router.get('/', async (req, res, next) => {
  try {
    const chats = await Chat.find({ participants: req.user._id }).sort({ updatedAt: -1 }).lean();
    const serialized = await Promise.all(chats.map((c) => serializeChat(c, req.userId)));
    res.json({ success: true, chats: serialized.filter(Boolean) });
  } catch (err) {
    next(err);
  }
});

router.post('/private', async (req, res, next) => {
  try {
    const targetUserId = String(req.body?.targetUserId || '').trim();
    if (!targetUserId || targetUserId === req.userId) {
      return res.status(400).json({ success: false, message: 'Valid target user ID is required.' });
    }

    const target = await User.findById(targetUserId);
    if (!target) {
      return res.status(404).json({ success: false, message: 'User not found.' });
    }

    let chat = await Chat.findOne({
      type: 'private',
      participants: { $all: [req.user._id, target._id], $size: 2 },
    });

    if (!chat) {
      chat = await Chat.create({
        type: 'private',
        participants: [req.user._id, target._id],
        admins: [],
        createdBy: req.user._id,
      });
    }

    const payload = await serializeChat(chat, req.userId);
    const io = req.app.get('io');
    if (io) {
      io.to(`user:${String(target._id)}`).emit('chat:updated', { chatId: String(chat._id) });
    }
    res.status(201).json({ success: true, chat: payload });
  } catch (err) {
    next(err);
  }
});

router.post('/group', async (req, res, next) => {
  try {
    const name = typeof req.body?.name === 'string' ? req.body.name.trim() : '';
    const description = typeof req.body?.description === 'string' ? req.body.description.trim() : '';
    const avatarUrl = typeof req.body?.avatarUrl === 'string' ? req.body.avatarUrl.trim() : '';
    const memberIds = Array.isArray(req.body?.memberIds) ? req.body.memberIds.map(String) : [];

    if (!name || name.length > 80) {
      return res.status(400).json({ success: false, message: 'Group name is required (max 80 characters).' });
    }

    const uniqueMembers = Array.from(new Set([req.userId, ...memberIds.filter(Boolean)]));
    if (uniqueMembers.length < 2) {
      return res.status(400).json({ success: false, message: 'Select at least 1 other member for a group.' });
    }

    const chat = await Chat.create({
      type: 'group',
      name,
      description: description.slice(0, 250),
      avatarUrl: avatarUrl.slice(0, 500),
      participants: uniqueMembers,
      admins: [req.user._id],
      createdBy: req.user._id,
    });

    const payload = await serializeChat(chat, req.userId);
    const io = req.app.get('io');
    if (io) {
      uniqueMembers.forEach((uid) => {
        io.to(`user:${uid}`).emit('chat:updated', { chatId: String(chat._id) });
      });
    }
    res.status(201).json({ success: true, chat: payload });
  } catch (err) {
    next(err);
  }
});

router.patch('/group/:chatId', async (req, res, next) => {
  try {
    const chat = await Chat.findById(req.params.chatId);
    if (!chat || chat.type !== 'group') {
      return res.status(404).json({ success: false, message: 'Group not found.' });
    }

    const isAdmin = chat.admins.some((id) => String(id) === req.userId);
    if (!isAdmin) {
      return res.status(403).json({ success: false, message: 'Only group administrators can edit group details.' });
    }

    if (typeof req.body?.name === 'string' && req.body.name.trim()) {
      chat.name = req.body.name.trim().slice(0, 80);
    }
    if (typeof req.body?.description === 'string') {
      chat.description = req.body.description.trim().slice(0, 250);
    }
    if (typeof req.body?.avatarUrl === 'string') {
      chat.avatarUrl = req.body.avatarUrl.trim().slice(0, 500);
    }

    await chat.save();
    const payload = await serializeChat(chat, req.userId);
    const io = req.app.get('io');
    if (io) {
      chat.participants.forEach((uid) => io.to(`user:${String(uid)}`).emit('chat:updated', { chatId: String(chat._id) }));
    }
    res.json({ success: true, chat: payload });
  } catch (err) {
    next(err);
  }
});

router.post('/group/:chatId/members', async (req, res, next) => {
  try {
    const chat = await Chat.findById(req.params.chatId);
    if (!chat || chat.type !== 'group') {
      return res.status(404).json({ success: false, message: 'Group not found.' });
    }
    if (!chat.admins.some((id) => String(id) === req.userId)) {
      return res.status(403).json({ success: false, message: 'Only group administrators can add members.' });
    }

    const memberIds = Array.isArray(req.body?.memberIds) ? req.body.memberIds.map(String) : [];
    const existingSet = new Set(chat.participants.map(String));
    memberIds.forEach((id) => {
      if (id) existingSet.add(id);
    });
    chat.participants = Array.from(existingSet);
    await chat.save();

    const payload = await serializeChat(chat, req.userId);
    const io = req.app.get('io');
    if (io) {
      chat.participants.forEach((uid) => io.to(`user:${String(uid)}`).emit('chat:updated', { chatId: String(chat._id) }));
    }
    res.json({ success: true, chat: payload });
  } catch (err) {
    next(err);
  }
});

router.delete('/group/:chatId/members/:memberId', async (req, res, next) => {
  try {
    const chat = await Chat.findById(req.params.chatId);
    if (!chat || chat.type !== 'group') {
      return res.status(404).json({ success: false, message: 'Group not found.' });
    }

    const targetId = req.params.memberId;
    const isSelfLeave = targetId === req.userId;
    const isAdmin = chat.admins.some((id) => String(id) === req.userId);
    if (!isSelfLeave && !isAdmin) {
      return res.status(403).json({ success: false, message: 'Only group administrators can remove members.' });
    }

    chat.participants = chat.participants.filter((id) => String(id) !== targetId);
    chat.admins = chat.admins.filter((id) => String(id) !== targetId);
    if (chat.admins.length === 0 && chat.participants.length > 0) {
      chat.admins = [chat.participants[0]];
    }
    await chat.save();

    const payload = await serializeChat(chat, req.userId);
    const io = req.app.get('io');
    if (io) {
      io.to(`user:${targetId}`).emit('chat:updated', { chatId: String(chat._id) });
      chat.participants.forEach((uid) => io.to(`user:${String(uid)}`).emit('chat:updated', { chatId: String(chat._id) }));
    }
    res.json({ success: true, chat: payload });
  } catch (err) {
    next(err);
  }
});

router.post('/group/:chatId/admins', async (req, res, next) => {
  try {
    const chat = await Chat.findById(req.params.chatId);
    if (!chat || chat.type !== 'group') {
      return res.status(404).json({ success: false, message: 'Group not found.' });
    }
    if (!chat.admins.some((id) => String(id) === req.userId)) {
      return res.status(403).json({ success: false, message: 'Only group administrators can update admin roles.' });
    }

    const targetId = String(req.body?.userId || '').trim();
    const makeAdmin = Boolean(req.body?.makeAdmin);
    if (!chat.participants.some((id) => String(id) === targetId)) {
      return res.status(400).json({ success: false, message: 'User is not a member of this group.' });
    }

    if (makeAdmin) {
      if (!chat.admins.some((id) => String(id) === targetId)) {
        chat.admins.push(targetId);
      }
    } else {
      chat.admins = chat.admins.filter((id) => String(id) !== targetId);
      if (chat.admins.length === 0) {
        chat.admins = [req.user._id];
      }
    }

    await chat.save();
    const payload = await serializeChat(chat, req.userId);
    const io = req.app.get('io');
    if (io) {
      chat.participants.forEach((uid) => io.to(`user:${String(uid)}`).emit('chat:updated', { chatId: String(chat._id) }));
    }
    res.json({ success: true, chat: payload });
  } catch (err) {
    next(err);
  }
});

export default router;
