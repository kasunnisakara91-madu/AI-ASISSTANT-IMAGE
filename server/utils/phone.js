export function normalizePhone(rawPhone) {
  if (typeof rawPhone !== 'string') return '';
  const trimmed = rawPhone.trim();
  const hasPlus = trimmed.startsWith('+');
  const digits = trimmed.replace(/\D/g, '');
  if (digits.length < 7 || digits.length > 15) return '';
  return hasPlus ? `+${digits}` : `+${digits}`;
}

export function normalizeUsername(rawUsername) {
  if (typeof rawUsername !== 'string') return '';
  return rawUsername.trim().toLowerCase();
}

export function isValidUsername(username) {
  return /^[a-z0-9_]{3,24}$/.test(username);
}

export function formatUserSummary(user, requesterId = null, isBlockedByTarget = false) {
  if (!user) return null;
  const privacy = user.settings?.privacy || {};
  const hideLastSeen = privacy.lastSeen === 'nobody' || isBlockedByTarget;
  const hidePhoto = privacy.profilePhoto === 'nobody' || isBlockedByTarget;

  return {
    id: String(user._id),
    username: user.username,
    phoneNumber: user.phoneNumber,
    profileName: user.profileName,
    bio: user.bio || '',
    avatarUrl: hidePhoto && String(user._id) !== String(requesterId) ? '' : (user.avatarUrl || ''),
    isOnline: hideLastSeen && String(user._id) !== String(requesterId) ? false : Boolean(user.isOnline),
    lastSeen: hideLastSeen && String(user._id) !== String(requesterId) ? null : user.lastSeen,
  };
}
