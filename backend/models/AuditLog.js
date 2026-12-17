const mongoose = require('mongoose');

/**
 * Audit trail for shared-record and access-control operations.
 * Stores only identifiers and action types — never tokens, passwords,
 * or extracted medical content.
 */
const auditLogSchema = new mongoose.Schema(
  {
    ownerUserId:  { type: mongoose.Schema.Types.ObjectId, ref: 'User', required: true },
    actorUserId:  { type: mongoose.Schema.Types.ObjectId, ref: 'User', default: null },
    actorEmail:   { type: String, default: '' },
    action: {
      type: String,
      enum: [
        'access_granted',
        'access_updated',
        'access_accepted',
        'access_revoked',
        'access_expired',
        'record_uploaded',
        'record_edited',
        'record_viewed',
      ],
      required: true,
    },
    recordId:        { type: mongoose.Schema.Types.ObjectId, ref: 'MedicalRecord', default: null },
    accessControlId: { type: mongoose.Schema.Types.ObjectId, ref: 'AccessControl', default: null },
    profileId:       { type: mongoose.Schema.Types.ObjectId, ref: 'FamilyProfile', default: null },
    detail:          { type: String, default: '' },
  },
  { timestamps: { createdAt: true, updatedAt: false } }
);

auditLogSchema.index({ ownerUserId: 1, createdAt: -1 });

module.exports = mongoose.model('AuditLog', auditLogSchema);
