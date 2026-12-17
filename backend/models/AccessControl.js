const mongoose = require('mongoose');
const crypto = require('crypto');

const accessControlSchema = new mongoose.Schema(
  {
    ownerUserId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
    },
    targetEmail: {
      type: String,
      required: [true, 'Target email is required'],
      lowercase: true,
      trim: true,
    },
    targetUserId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      default: null,
    },
    // Profile-scoped sharing (required for this feature — grants are per profile)
    profileId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'FamilyProfile',
      default: null, // null = account-level access (all profiles)
    },

    // ── Combined permission capabilities ──────────────────────────────────
    canView:   { type: Boolean, default: true  },
    canUpload: { type: Boolean, default: false },
    canEdit:   { type: Boolean, default: false },

    // Legacy single-capability field kept for backward compatibility.
    // Derived from the booleans on write: manage > upload > view.
    accessType: {
      type: String,
      enum: ['view', 'upload', 'manage'],
      default: 'view',
    },

    expiryDate: {
      type: Date,
      required: [true, 'Expiry date is required'],
    },

    status: {
      type: String,
      enum: ['pending', 'active', 'expired', 'revoked'],
      default: 'pending', // invitation must be accepted by the recipient
    },

    // Secure, single-use invitation token. Never returned to any client —
    // acceptance is matched server-side by grant id + recipient identity.
    invitationToken: {
      type: String,
      default: '',
      index: true,
    },
    acceptedAt: { type: Date, default: null },
    revokedAt:  { type: Date, default: null },
    sharedBy:   { type: String, default: '' },
    lastActivityAt: { type: Date, default: null },
  },
  { timestamps: true }
);

accessControlSchema.index({ ownerUserId: 1, targetEmail: 1, profileId: 1 });

// Derive legacy accessType from capability booleans before saving
accessControlSchema.pre('save', function (next) {
  if (this.canUpload && this.canEdit) this.accessType = 'manage';
  else if (this.canUpload)            this.accessType = 'upload';
  else                                 this.accessType = 'view';
  next();
});

accessControlSchema.methods.isExpired = function () {
  return new Date() > this.expiryDate;
};

// A grant is usable only when accepted AND not expired
accessControlSchema.methods.isUsable = function () {
  return this.status === 'active' && !this.isExpired();
};

// Match a grant to a recipient (by stored user id or invited email)
accessControlSchema.methods.matchesRecipient = function (userId, email) {
  const uid = userId ? userId.toString() : null;
  const em  = (email || '').toLowerCase();
  if (uid && this.targetUserId && this.targetUserId.toString() === uid) return true;
  if (em && this.targetEmail === em) return true;
  return false;
};

// Grant covers a given profile (null profileId = account-wide)
accessControlSchema.methods.coversProfile = function (profileId) {
  if (!this.profileId) return true;
  if (!profileId) return false;
  return this.profileId.toString() === profileId.toString();
};

module.exports = mongoose.model('AccessControl', accessControlSchema);
