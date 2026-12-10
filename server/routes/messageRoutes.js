import express from 'express';
import Chat from '../models/Chat.js';
import Message from '../models/Message.js';
import User from '../models/User.js';
import { requireAuth } from '../middleware/auth.js';

const router = express.Router();
router.use(requireAuth);

export function serializeMessage(msg) {
  const sender = msg.senderId;
  const reply = msg.replyTo;

  return {
    id: String(msg._id),
    chatId: String(msg.chatId),
    senderId: sender?._id ? String(sender._id) : String(sender || ''),
    senderName: sender?.profileName || '',
    senderAvatar: sender?.avatarUrl || '',
    type: msg.type || 'text',
    text: msg.deletedForEveryone ? 'This message was deleted' : (msg.text || ''),
    mediaUrl: msg.deletedForEveryone ? '' : (msg.mediaUrl || ''),
    fileName: msg.deletedForEveryone ? '' : (msg.fileName || ''),
    fileSize: msg.fileSize || 0,
    mimeType: msg.mimeType || '',
    durationSec: msg.durationSec || 0,
    replyTo: reply?._id
      ? {
          id: String(reply._id),
          text: reply.deletedForEveryone ? 'This message was deleted' : (reply.text || reply.type || ''),
          senderName: reply.senderId?.profileName || '',
          type: reply.type || 'text',
        }
      : null,
    reactions: (msg.reactions || []).map((r) => ({
      userId: String(r.userId),
      emoji: r.emoji,
    })),
    edited: Boolean(msg.edited),
    deletedForEveryone: Boolean(msg.deletedForEveryone),
    deliveredTo: (msg.deliveredTo || []).map(String),
    readBy: (msg.readBy || []).map(String),
    createdAt: msg.createdAt,
  };
}

async function ensureChatMember(chatId, userId) {
  const chat = await Chat.findById(chatId);
  if (!chat) {
    const err = new Error('Chat not found.');
    err.statusCode = 404;
    throw err;
  }
  const isMember = chat.participants.some((id) => String(id) === String(userId));
  if (!isMember) {
    const err = new Error('You are not a participant in this chat.');
    err.statusCode = 403;
    throw err;
  }
  return chat;
}

router.get('/search/all', async (req, res, next) => {
  try {
    const q = typeof req.query.q === 'string' ? req.query.q.trim() : '';
    if (!q) return res.json({ success: true, messages: [] });

    const userChats = await Chat.find({ participants: req.user._id }).select('_id').lean();
    const chatIds = userChats.map((c) => c._id);
    const escaped = q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

    const matches = await Message.find({
      chatId: { $in: chatIds },
      deletedForEveryone: false,
      deletedFor: { $ne: req.user._id },
      $or: [
        { text: { $regex: escaped, $options: 'i' } },
        { fileName: { $regex: escaped, $options: 'i' } },
      ],
    })
      .populate('senderId', 'profileName avatarUrl username')
      .populate({
        path: 'replyTo',
        populate: { path: 'senderId', select: 'profileName' },
      })
      .sort({ createdAt: -1 })
      .limit(50)
      .lean();

    res.json({ success: true, messages: matches.map(serializeMessage) });
  } catch (err) {
    next(err);
  }
});

router.get('/:chatId', async (req, res, next) => {
  try {
    await ensureChatMember(req.params.chatId, req.userId);
    const q = typeof req.query.q === 'string' ? req.query.q.trim() : '';
    const filter = {
      chatId: req.params.chatId,
      deletedFor: { $ne: req.user._id },
    };
    if (q) {
      const escaped = q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
      filter.$or = [
        { text: { $regex: escaped, $options: 'i' } },
        { fileName: { $regex: escaped, $options: 'i' } },
      ];
    }

    const messages = await Message.find(filter)
      .populate('senderId', 'profileName avatarUrl username')
      .populate({
        path: 'replyTo',
        populate: { path: 'senderId', select: 'profileName' },
      })
      .sort({ createdAt: 1 })
      .limit(300)
      .lean();

    res.json({ success: true, messages: messages.map(serializeMessage) });
  } catch (err) {
    next(err);
  }
});

router.post('/', async (req, res, next) => {
  try {
    const { chatId, type = 'text', text = '', mediaUrl = '', fileName = '', fileSize = 0, mimeType = '', durationSec = 0, replyTo = null } = req.body || {};
    const chat = await ensureChatMember(chatId, req.userId);

    // Check blocking on 1-on-1 private chats
    if (chat.type === 'private') {
      const otherId = chat.participants.find((id) => String(id) !== req.userId);
      if (otherId) {
        const otherUser = await User.findById(otherId).select('blockedUsers').lean();
        const blockedByOther = (otherUser?.blockedUsers || []).some((id) => String(id) === req.userId);
        const blockedByMe = (req.user.blockedUsers || []).some((id) => String(id) === String(otherId));
        if (blockedByOther || blockedByMe) {
          return res.status(403).json({
            success: false,
            message: blockedByMe ? 'Unblock this user in Settings to send messages.' : 'You cannot message this user.',
          });
        }
      }
    }

    const allowedTypes = new Set(['text', 'image', 'video', 'document', 'voice']);
    const msgType = allowedTypes.has(type) ? type : 'text';
    const cleanText = typeof text === 'string' ? text.trim().slice(0, 5000) : '';
    const cleanMedia = typeof mediaUrl === 'string' ? mediaUrl.trim() : '';

    if (msgType === 'text' && !cleanText) {
      return res.status(400).json({ success: false, message: 'Message text cannot be empty.' });
    }
    if (msgType !== 'text' && !cleanMedia) {
      return res.status(400).json({ success: false, message: 'Media URL is required for media messages.' });
    }

    const onlineParticipants = await User.find({
      _id: { $in: chat.participants, $ne: req.user._id },
      isOnline: true,
    })
      .select('_id')
      .lean();

    const created = await Message.create({
      chatId: chat._id,
      senderId: req.user._id,
      type: msgType,
      text: cleanText,
      mediaUrl: cleanMedia,
      fileName: typeof fileName === 'string' ? fileName.slice(0, 255) : '',
      fileSize: Number(fileSize) || 0,
      mimeType: typeof mimeType === 'string' ? mimeType.slice(0, 120) : '',
      durationSec: Number(durationSec) || 0,
      replyTo: replyTo || null,
      deliveredTo: [req.user._id, ...onlineParticipants.map((u) => u._id)],
      readBy: [req.user._id],
    });

    chat.lastMessage = created._id;
    chat.updatedAt = new Date();
    await chat.save();

    const populated = await Message.findById(created._id)
      .populate('senderId', 'profileName avatarUrl username')
      .populate({
        path: 'replyTo',
        populate: { path: 'senderId', select: 'profileName' },
      })
      .lean();

    const payload = serializeMessage(populated);
    const io = req.app.get('io');
    if (io) {
      chat.participants.forEach((uid) => {
        io.to(`user:${String(uid)}`).emit('message:new', payload);
      });
    }

    res.status(201).json({ success: true, message: payload });
  } catch (err) {
    next(err);
  }
});

router.patch('/:messageId', async (req, res, next) => {
  try {
    const msg = await Message.findById(req.params.messageId);
    if (!msg) return res.status(404).json({ success: false, message: 'Message not found.' });
    if (String(msg.senderId) !== req.userId) {
      return res.status(403).json({ success: false, message: 'You can only edit your own messages.' });
    }
    if (msg.deletedForEveryone) {
      return res.status(400).json({ success: false, message: 'Deleted messages cannot be edited.' });
    }

    const cleanText = typeof req.body?.text === 'string' ? req.body.text.trim().slice(0, 5000) : '';
    if (!cleanText) {
      return res.status(400).json({ success: false, message: 'Message text cannot be empty.' });
    }

    msg.text = cleanText;
    msg.edited = true;
    await msg.save();

    const populated = await Message.findById(msg._id)
      .populate('senderId', 'profileName avatarUrl username')
      .populate({
        path: 'replyTo',
        populate: { path: 'senderId', select: 'profileName' },
      })
      .lean();
    const payload = serializeMessage(populated);

    const chat = await Chat.findById(msg.chatId).lean();
    const io = req.app.get('io');
    if (io && chat) {
      chat.participants.forEach((uid) => io.to(`user:${String(uid)}`).emit('message:updated', payload));
    }
    res.json({ success: true, message: payload });
  } catch (err) {
    next(err);
  }
});

router.delete('/:messageId', async (req, res, next) => {
  try {
    const scope = req.query.scope === 'everyone' ? 'everyone' : 'me';
    const msg = await Message.findById(req.params.messageId);
    if (!msg) return res.status(404).json({ success: false, message: 'Message not found.' });

    const chat = await ensureChatMember(msg.chatId, req.userId);
    if (scope === 'everyone') {
      if (String(msg.senderId) !== req.userId) {
        return res.status(403).json({ success: false, message: 'Only the sender can delete for everyone.' });
      }
      msg.deletedForEveryone = true;
      msg.text = '';
      msg.mediaUrl = '';
      await msg.save();
    } else {
      await Message.updateOne({ _id: msg._id }, { $addToSet: { deletedFor: req.user._id } });
    }

    const populated = await Message.findById(msg._id)
      .populate('senderId', 'profileName avatarUrl username')
      .populate({
        path: 'replyTo',
        populate: { path: 'senderId', select: 'profileName' },
      })
      .lean();
    const payload = serializeMessage(populated);

    const io = req.app.get('io');
    if (io) {
      if (scope === 'everyone') {
        chat.participants.forEach((uid) =>
          io.to(`user:${String(uid)}`).emit('message:deleted', { messageId: payload.id, chatId: payload.chatId, scope: 'everyone', message: payload })
        );
      } else {
        io.to(`user:${req.userId}`).emit('message:deleted', { messageId: payload.id, chatId: payload.chatId, scope: 'me', message: payload });
      }
    }

    res.json({ success: true, message: payload, scope });
  } catch (err) {
    next(err);
  }
});

router.post('/:messageId/react', async (req, res, next) => {
  try {
    const emoji = typeof req.body?.emoji === 'string' ? req.body.emoji.trim().slice(0, 12) : '';
    const msg = await Message.findById(req.params.messageId);
    if (!msg) return res.status(404).json({ success: false, message: 'Message not found.' });
    const chat = await ensureChatMember(msg.chatId, req.userId);

    const existingIdx = msg.reactions.findIndex((r) => String(r.userId) === req.userId);
    if (existingIdx >= 0) {
      if (!emoji || msg.reactions[existingIdx].emoji === emoji) {
        msg.reactions.splice(existingIdx, 1);
      } else {
        msg.reactions[existingIdx].emoji = emoji;
      }
    } else if (emoji) {
      msg.reactions.push({ userId: req.user._id, emoji });
    }

    await msg.save();
    const populated = await Message.findById(msg._id)
      .populate('senderId', 'profileName avatarUrl username')
      .populate({
        path: 'replyTo',
        populate: { path: 'senderId', select: 'profileName' },
      })
      .lean();
    const payload = serializeMessage(populated);

    const io = req.app.get('io');
    if (io) {
      chat.participants.forEach((uid) => io.to(`user:${String(uid)}`).emit('message:updated', payload));
    }
    res.json({ success: true, message: payload });
  } catch (err) {
    next(err);
  }
});

router.post('/read/:chatId', async (req, res, next) => {
  try {
    const chat = await ensureChatMember(req.params.chatId, req.userId);
    const sendReadReceipt = req.user.settings?.privacy?.readReceipts !== false;

    const update = sendReadReceipt
      ? { $addToSet: { deliveredTo: req.user._id, readBy: req.user._id } }
      : { $addToSet: { deliveredTo: req.user._id } };

    await Message.updateMany(
      {
        chatId: chat._id,
        senderId: { $ne: req.user._id },
      },
      update
    );

    const io = req.app.get('io');
    if (io && sendReadReceipt) {
      chat.participants.forEach((uid) => {
        io.to(`user:${String(uid)}`).emit('messages:read', {
          chatId: String(chat._id),
          readerId: req.userId,
        });
      });
    }

    res.json({ success: true });
  } catch (err) {
    next(err);
  }
});

export default router;
