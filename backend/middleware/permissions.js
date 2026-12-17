const AccessControl = require('../models/AccessControl');
const AuditLog = require('../models/AuditLog');

/**
 * Lazily flips stale grants to 'expired'.
 * Expiration is ALSO re-checked on every use — this marking is only cosmetic
 * (so the owner's screen shows the correct status); enforcement never relies on it.
 */
const expireStaleGrants = async (filter = {}) => {
  const now = new Date();
  try {
    const stale = await AccessControl.find({
      ...filter,
      status: 'active',
      expiryDate: { $lte: now },
    }).select('_id ownerUserId');
    if (stale.length) {
      await AccessControl.updateMany(
        { _id: { $in: stale.map((g) => g._id) } },
        { status: 'expired' }
      );
      stale.forEach((g) => {
        AuditLog.create({
          ownerUserId: g.ownerUserId,
          action: 'access_expired',
          accessControlId: g._id,
        }).catch(() => {});
      });
    }
  } catch (_) { /* never block a request because of status housekeeping */ }
};

/**
 * Returns the recipient's USABLE grant for a given owner, or null.
 * Usable = status 'active' (invitation accepted) AND not past expiryDate.
 * Expiration is checked live here on every call — no reliance on cron jobs.
 */
const getUsableGrant = async (ownerUserId, user) => {
  const owners = [ownerUserId];
  const grants = await AccessControl.find({ ownerUserId: { $in: owners }, status: 'active' })
    .catch(() => []);
  const usable = (grants || []).filter(
    (g) =>
      !g.isExpired() &&
      g.matchesRecipient(user._id, user.email)
  );
  return usable.length ? usable[0] : null;
};

/** Capability check: permission is 'view' | 'upload' | 'edit'. */
const grantAllows = (grant, permission) => {
  if (!grant || !grant.isUsable()) return false;
  if (permission === 'upload') return !!grant.canUpload;
  if (permission === 'edit')   return !!grant.canEdit;
  return !!grant.canView; // 'view' — always required for any shared read
};

/** Record-level access helper for record controller.
 *  Owner always allowed; uploader allowed for reads; shared recipients must
 *  hold a usable grant covering BOTH the owner and the record's profile. */
const canAccessRecord = async ({ record, user, permission }) => {
  const uid = user._id.toString();
  if (record.ownerUserId && record.ownerUserId.toString() === uid) return { allowed: true };
  if (permission === 'view' && record.uploadedByUserId
      && record.uploadedByUserId.toString() === uid) return { allowed: true };

  const grant = await getUsableGrant(record.ownerUserId, user);
  if (!grant) return { allowed: false };
  if (!grant.coversProfile(record.profileId)) return { allowed: false };
  if (!grantAllows(grant, permission)) return { allowed: false };
  return { allowed: true, grant };
};

const logAudit = (entry) => {
  AuditLog.create(entry).catch(() => {});
};

module.exports = { expireStaleGrants, getUsableGrant, grantAllows, canAccessRecord, logAudit };
