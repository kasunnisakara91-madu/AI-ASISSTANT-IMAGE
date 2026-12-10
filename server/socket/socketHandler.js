import CallLog from '../models/CallLog.js';
import Chat from '../models/Chat.js';
import Message from '../models/Message.js';
import User from '../models/User.js';
import { verifyAuthToken } from '../middleware/auth.js';
import { formatUserSummary } from '../utils/phone.js';

const userSocketMap = new Map(); // userId -> Set<socketId>

export function registerSocketHandlers(io) {
  io.use(async (socket, next) => {
    try {
      const token =
        socket.handshake.auth?.token ||
        (socket.handshake.headers?.authorization || '').replace(/^Bearer\s+/i, '');
      if (!token) return next(new Error('Authentication required'));

      const decoded = verifyAuthToken(token);
      const user = await User.findById(decoded.sub);
      if (!user) return next(new Error('User not found'));

      socket.userId = String(user._id);
      socket.user = user;
      return next();
    } catch {
      return next(new Error('Invalid token'));
    }
  });

  io.on('connection', async (socket) => {
    const userId = socket.userId;
    socket.join(`user:${userId}`);

    if (!userSocketMap.has(userId)) {
      userSocketMap.set(userId, new Set());
    }
    userSocketMap.get(userId).add(socket.id);

    await User.updateOne({ _id: userId }, { $set: { isOnline: true, lastSeen: new Date() } }).catch(() => {});
    io.emit('presence:update', { userId, isOnline: true, lastSeen: new Date().toISOString() });

    // Mark undelivered messages to this user as delivered
    try {
      const userChats = await Chat.find({ participants: userId }).select('_id participants').lean();
      const chatIds = userChats.map((c) => c._id);
      await Message.updateMany(
        { chatId: { $in: chatIds }, senderId: { $ne: userId }, deliveredTo: { $ne: userId } },
        { $addToSet: { deliveredTo: userId } }
      );
      userChats.forEach((chat) => {
        chat.participants.forEach((pid) => {
          if (String(pid) !== userId) {
            io.to(`user:${String(pid)}`).emit('messages:delivered', {
              chatId: String(chat._id),
              userId,
            });
          }
        });
      });
    } catch {
      // Ignore transient delivery sync failure
    }

    socket.on('typing:start', async ({ chatId }) => {
      if (!chatId) return;
      const chat = await Chat.findById(chatId).select('participants').lean().catch(() => null);
      if (!chat || !chat.participants.some((id) => String(id) === userId)) return;
      chat.participants.forEach((pid) => {
        if (String(pid) !== userId) {
          io.to(`user:${String(pid)}`).emit('typing:update', {
            chatId: String(chat._id),
            userId,
            profileName: socket.user?.profileName || '',
            isTyping: true,
          });
        }
      });
    });

    socket.on('typing:stop', async ({ chatId }) => {
      if (!chatId) return;
      const chat = await Chat.findById(chatId).select('participants').lean().catch(() => null);
      if (!chat || !chat.participants.some((id) => String(id) === userId)) return;
      chat.participants.forEach((pid) => {
        if (String(pid) !== userId) {
          io.to(`user:${String(pid)}`).emit('typing:update', {
            chatId: String(chat._id),
            userId,
            profileName: socket.user?.profileName || '',
            isTyping: false,
          });
        }
      });
    });

    // WebRTC Signaling Events
    socket.on('call:initiate', async ({ toUserId, callType = 'voice' }) => {
      if (!toUserId) return;
      const targetUser = await User.findById(toUserId).select('blockedUsers').lean().catch(() => null);
      const blocked = (targetUser?.blockedUsers || []).some((id) => String(id) === userId);
      if (!targetUser || blocked) {
        socket.emit('call:rejected', { fromUserId: toUserId, reason: 'unavailable' });
        return;
      }

      const log = await CallLog.create({
        callerId: userId,
        receiverId: toUserId,
        callType: callType === 'video' ? 'video' : 'voice',
        status: 'ringing',
        startedAt: new Date(),
      }).catch(() => null);

      const caller = await User.findById(userId).lean().catch(() => socket.user);
      io.to(`user:${toUserId}`).emit('call:incoming', {
        callId: log ? String(log._id) : '',
        callType: callType === 'video' ? 'video' : 'voice',
        fromUser: formatUserSummary(caller, toUserId, false),
      });

      if (log) {
        socket.emit('call:created', { callId: String(log._id), toUserId });
      }
    });

    socket.on('call:accept', async ({ toUserId, callId }) => {
      if (!toUserId) return;
      if (callId) {
        await CallLog.updateOne({ _id: callId }, { $set: { status: 'answered' } }).catch(() => {});
      }
      io.to(`user:${toUserId}`).emit('call:accepted', { fromUserId: userId, callId: callId || '' });
    });

    socket.on('call:reject', async ({ toUserId, callId, reason = 'declined' }) => {
      if (!toUserId) return;
      if (callId) {
        await CallLog.updateOne(
          { _id: callId },
          { $set: { status: 'rejected', endedAt: new Date() } }
        ).catch(() => {});
      }
      io.to(`user:${toUserId}`).emit('call:rejected', { fromUserId: userId, callId: callId || '', reason });
    });

    socket.on('call:offer', ({ toUserId, sdp, callId }) => {
      if (!toUserId || !sdp) return;
      io.to(`user:${toUserId}`).emit('call:offer', { fromUserId: userId, sdp, callId: callId || '' });
    });

    socket.on('call:answer', ({ toUserId, sdp, callId }) => {
      if (!toUserId || !sdp) return;
      io.to(`user:${toUserId}`).emit('call:answer', { fromUserId: userId, sdp, callId: callId || '' });
    });

    socket.on('call:ice-candidate', ({ toUserId, candidate, sdpMid, sdpMLineIndex }) => {
      if (!toUserId || !candidate) return;
      io.to(`user:${toUserId}`).emit('call:ice-candidate', {
        fromUserId: userId,
        candidate,
        sdpMid: sdpMid || '',
        sdpMLineIndex: Number(sdpMLineIndex) || 0,
      });
    });

    socket.on('call:end', async ({ toUserId, callId, durationSec = 0, missed = false }) => {
      if (callId) {
        await CallLog.updateOne(
          { _id: callId },
          {
            $set: {
              status: missed ? 'missed' : 'ended',
              endedAt: new Date(),
              durationSec: Math.max(0, Math.round(Number(durationSec) || 0)),
            },
          }
        ).catch(() => {});
      }
      if (toUserId) {
        io.to(`user:${toUserId}`).emit('call:ended', { fromUserId: userId, callId: callId || '' });
      }
    });

    socket.on('disconnect', async () => {
      const sockets = userSocketMap.get(userId);
      if (sockets) {
        sockets.delete(socket.id);
        if (sockets.size === 0) {
          userSocketMap.delete(userId);
          const now = new Date();
          await User.updateOne({ _id: userId }, { $set: { isOnline: false, lastSeen: now } }).catch(() => {});
          io.emit('presence:update', { userId, isOnline: false, lastSeen: now.toISOString() });
        }
      }
    });
  });
}
