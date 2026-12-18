const crypto = require('crypto');
const AccessControl = require('../models/AccessControl');
const User = require('../models/User');
const FamilyProfile = require('../models/FamilyProfile');
const MedicalRecord = require('../models/MedicalRecord');
const { successResponse, errorResponse } = require('../utils/apiResponse');
const { expireStaleGrants, getUsableGrant, grantAllows, logAudit } = require('../middleware/permissions');

// Never leak the invitation token to any client
const sanitize = (grant) => {
  const g = grant.toObject ? grant.toObject() : grant;
  delete g.invitationToken;
  return g;
};

// ─── GET /api/access/lookup-user ─────────────────────────────────────────────
const lookupUser = async (req, res, next) => {
  try {
    const { email } = req.query;
    if (!email) return errorResponse(res, 400, 'Email is required');
    if (email.toLowerCase() === req.user.email.toLowerCase())
      return errorResponse(res, 400, 'Cannot share access with yourself');

    const user = await User.findOne({ email: email.toLowerCase() }).select('fullName email role');
    if (!user) return successResponse(res, 200, 'User not found', { found: false });
    return successResponse(res, 200, 'User found', {
      found: true,
      user: { _id: user._id, fullName: user.fullName, email: user.email, role: user.role },
    });
  } catch (error) { next(error); }
};

// ─── POST /api/access/share — grant / update access ─────────────────────────
const shareAccess = async (req, res, next) => {
  try {
    const { targetEmail, profileId, canView, canUpload, canEdit, expiresAt, expiryDays } = req.body;

    if (!targetEmail) return errorResponse(res, 400, 'Recipient email is required');

    const emailLower = targetEmail.toLowerCase();
    if (emailLower === req.user.email.toLowerCase())
      return errorResponse(res, 400, 'Cannot share access with yourself');

    const targetUser = await User.findOne({ email: emailLower });
    if (!targetUser)
      return errorResponse(res, 404, 'No account found with this email. The person must sign up first.');

    // Profile must belong to the granting user
    let profile = null;
    if (profileId) {
      profile = await FamilyProfile.findOne({ _id: profileId, ownerUserId: req.user._id, isActive: true });
      if (!profile) return errorResponse(res, 404, 'Shared profile not found among your profiles');
    }

    const view = canView !== false; // default true
    const up   = !!canUpload;
    const edit = !!canEdit;
    if (!view) return errorResponse(res, 400, 'View permission must be granted with any access');

    // ── Doctor recipients are ALWAYS view-only — enforced server-side ─────────
    // Even if the client sends canUpload/canEdit, they are silently ignored for
    // doctor recipients. Family members (role: 'patient') may receive upload/edit.
    const targetIsDoctor = targetUser.role === 'doctor';
    const effectiveUp   = targetIsDoctor ? false : up;
    const effectiveEdit = targetIsDoctor ? false : edit;
    if (targetIsDoctor && (up || edit)) {
      // Log the attempt but don't error — just silently cap to view-only
      console.log(`[access] Doctor recipient ${emailLower}: canUpload/canEdit stripped to false (doctors are read-only)`);
    }

    // Expiration — mandatory, must be in the future (stored in UTC)
    let expiryDate;
    if (expiresAt) {
      expiryDate = new Date(expiresAt);
      if (isNaN(expiryDate.getTime()))
        return errorResponse(res, 400, 'Invalid expiration date/time');
    } else {
      expiryDate = new Date();
      expiryDate.setDate(expiryDate.getDate() + (parseInt(expiryDays) || 7));
    }
    if (expiryDate <= new Date())
      return errorResponse(res, 400, 'Expiration must be in the future');

    // Upsert: an existing grant for the same recipient + profile is refreshed
    const existing = await AccessControl.findOne({
      ownerUserId: req.user._id,
      targetEmail: emailLower,
      ...(profileId ? { profileId } : { profileId: null }),
      status: { $in: ['pending', 'active'] },
    });

    let grant;
    if (existing) {
      existing.canView = view;
      existing.canUpload = effectiveUp;
      existing.canEdit = effectiveEdit;
      existing.expiryDate = expiryDate;
      existing.profileId = profileId || null;
      // If the invitation was already accepted, keep it active (permission update);
      // otherwise re-issue a fresh single-use token.
      if (existing.status !== 'active') {
        existing.status = 'pending';
        existing.invitationToken = crypto.randomBytes(32).toString('hex');
        existing.acceptedAt = null;
      }
      await existing.save();
      grant = existing;
      logAudit({ ownerUserId: req.user._id, actorUserId: req.user._id, actorEmail: req.user.email,
        action: 'access_updated', accessControlId: grant._id, profileId: grant.profileId,
        detail: `permissions updated for ${emailLower}` });
    } else {
      grant = await AccessControl.create({
        ownerUserId: req.user._id,
        targetEmail: emailLower,
        targetUserId: targetUser._id,
        profileId: profileId || null,
        canView: view, canUpload: effectiveUp, canEdit: effectiveEdit,
        expiryDate,
        status: 'pending', // recipient must accept with their own credentials
        invitationToken: crypto.randomBytes(32).toString('hex'),
        sharedBy: req.user.fullName,
      });
      logAudit({ ownerUserId: req.user._id, actorUserId: req.user._id, actorEmail: req.user.email,
        action: 'access_granted', accessControlId: grant._id, profileId: grant.profileId,
        detail: `granted to ${emailLower}` });
    }

    const populated = await AccessControl.findById(grant._id)
      .populate('targetUserId', 'fullName email role')
      .populate('profileId', 'profileName actualName relationship')
      .populate('ownerUserId', 'fullName email');

    return successResponse(res, existing ? 200 : 201,
      existing ? 'Access updated successfully' : 'Invitation created — recipient must accept it',
      { access: sanitize(populated) });
  } catch (error) { next(error); }
};

// ─── POST /api/access/accept/:id — recipient accepts invitation ──────────────
const acceptInvitation = async (req, res, next) => {
  try {
    const grant = await AccessControl.findById(req.params.id);
    if (!grant) return errorResponse(res, 404, 'Invitation not found');
    if (!grant.matchesRecipient(req.user._id, req.user.email))
      return errorResponse(res, 403, 'This invitation was issued to a different account');
    if (grant.status === 'active')
      return successResponse(res, 200, 'Invitation already accepted', { access: sanitize(grant) });
    if (grant.status !== 'pending')
      return errorResponse(res, 400, `Invitation is ${grant.status}`);
    if (grant.isExpired())
      return errorResponse(res, 400, 'Invitation has expired — ask the owner to re-share');

    // Single-use token consumed on acceptance
    grant.status = 'active';
    grant.invitationToken = '';
    grant.acceptedAt = new Date();
    grant.targetUserId = req.user._id;
    grant.lastActivityAt = new Date();
    await grant.save();

    logAudit({ ownerUserId: grant.ownerUserId, actorUserId: req.user._id,
      actorEmail: req.user.email, action: 'access_accepted',
      accessControlId: grant._id, profileId: grant.profileId });

    return successResponse(res, 200, 'Access accepted — you can now open the shared profile',
      { access: sanitize(grant) });
  } catch (error) { next(error); }
};

// ─── PUT /api/access/permissions/:id — owner updates perms / expiry ──────────
const updatePermissions = async (req, res, next) => {
  try {
    const grant = await AccessControl.findOne({ _id: req.params.id, ownerUserId: req.user._id });
    if (!grant) return errorResponse(res, 404, 'Access record not found');
    if (grant.status === 'revoked')
      return errorResponse(res, 400, 'Revoked access cannot be updated — share again instead');

    const { canView, canUpload, canEdit, expiresAt } = req.body;
    if (canView === false && !canUpload && !canEdit)
      return errorResponse(res, 400, 'At least the view permission is required');

    // ── Doctor recipients are ALWAYS view-only — enforced on updates too ─────
    // Never allow a permission update to elevate a doctor grant beyond viewing.
    const targetUser = await User.findOne({ email: grant.targetEmail }).select('role');
    const targetIsDoctor = targetUser && targetUser.role === 'doctor';
    const effectiveUp   = targetIsDoctor ? false : (canUpload !== undefined ? !!canUpload : grant.canUpload);
    const effectiveEdit = targetIsDoctor ? false : (canEdit   !== undefined ? !!canEdit   : grant.canEdit);
    if (targetIsDoctor && (canUpload || canEdit)) {
      console.log(`[access] Permission update for doctor ${grant.targetEmail}: upload/edit stripped (doctors are read-only)`);
    }

    if (canView !== undefined)   grant.canView = canView !== false;
    grant.canUpload = effectiveUp;
    grant.canEdit   = effectiveEdit;

    if (expiresAt) {
      const d = new Date(expiresAt);
      if (isNaN(d.getTime())) return errorResponse(res, 400, 'Invalid expiration date/time');
      if (d <= new Date()) return errorResponse(res, 400, 'Expiration must be in the future');
      grant.expiryDate = d;
    }

    await grant.save();

    logAudit({ ownerUserId: req.user._id, actorUserId: req.user._id,
      actorEmail: req.user.email, action: 'access_updated',
      accessControlId: grant._id, profileId: grant.profileId,
      detail: 'permissions updated by owner' });

    const populated = await AccessControl.findById(grant._id)
      .populate('targetUserId', 'fullName email role')
      .populate('profileId', 'profileName actualName relationship');
    return successResponse(res, 200, 'Access updated', { access: sanitize(populated) });
  } catch (error) { next(error); }
};

// ─── DELETE /api/access/revoke/:id ───────────────────────────────────────────
const revokeAccess = async (req, res, next) => {
  try {
    const grant = await AccessControl.findOne({ _id: req.params.id, ownerUserId: req.user._id });
    if (!grant) return errorResponse(res, 404, 'Access record not found');

    grant.status = 'revoked';
    grant.revokedAt = new Date();
    grant.canView = false; grant.canUpload = false; grant.canEdit = false;
    grant.invitationToken = '';
    await grant.save();

    logAudit({ ownerUserId: req.user._id, actorUserId: req.user._id,
      actorEmail: req.user.email, action: 'access_revoked',
      accessControlId: grant._id, profileId: grant.profileId });

    return successResponse(res, 200, 'Access revoked successfully');
  } catch (error) { next(error); }
};

// ─── GET /api/access/granted — Shared By Me ──────────────────────────────────
const getGrantedAccess = async (req, res, next) => {
  try {
    await expireStaleGrants({ ownerUserId: req.user._id });

    const accessList = await AccessControl.find({ ownerUserId: req.user._id })
      .populate('targetUserId', 'fullName email role')
      .populate('profileId', 'profileName actualName relationship')
      .sort({ createdAt: -1 });

    return successResponse(res, 200, 'Access list fetched',
      { accessList: accessList.map(sanitize) });
  } catch (error) { next(error); }
};

// ─── GET /api/access/shared-with-me ──────────────────────────────────────────
const getSharedWithMe = async (req, res, next) => {
  try {
    await expireStaleGrants({
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
    });

    const accessList = await AccessControl.find({
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: { $ne: 'revoked' },
    })
      .populate('ownerUserId', 'fullName email')
      .populate('profileId', 'profileName actualName relationship')
      .sort({ createdAt: -1 });

    return successResponse(res, 200, 'Shared profiles fetched',
      { accessList: accessList.map(sanitize) });
  } catch (error) { next(error); }
};

// ─── GET /api/access/shared-profile/:profileId ───────────────────────────────
// profileId is the shared FamilyProfile id. Returns the OWNER's records for
// that profile when the caller holds usable view permission.
const getSharedProfileRecords = async (req, res, next) => {
  try {
    const profile = await FamilyProfile.findById(req.params.profileId);
    if (!profile) return errorResponse(res, 404, 'Shared profile not found');

    const grant = await getUsableGrant(profile.ownerUserId, req.user);
    if (!grant || !grant.coversProfile(profile._id) || !grantAllows(grant, 'view'))
      return errorResponse(res, 403, 'Access denied or expired');

    grant.lastActivityAt = new Date();
    await grant.save().catch(() => {});

    const records = await MedicalRecord
      .find({ ownerUserId: profile.ownerUserId, profileId: profile._id, isDeleted: false })
      .sort({ visitDate: -1 })
      .populate('uploadedByUserId', 'fullName email role');

    logAudit({ ownerUserId: profile.ownerUserId, actorUserId: req.user._id,
      actorEmail: req.user.email, action: 'record_viewed',
      accessControlId: grant._id, profileId: profile._id,
      detail: 'recipient listed shared profile records' });

    return successResponse(res, 200, 'Shared profile records fetched', {
      records,
      ownerUserId: profile.ownerUserId.toString(),
      profileId: profile._id.toString(),
      permissions: { canView: grant.canView, canUpload: grant.canUpload, canEdit: grant.canEdit },
      accessId: grant._id.toString(),
      expiryDate: grant.expiryDate,
    });
  } catch (error) { next(error); }
};

// ─── GET /api/access/check/:profileId ─────────────────────────────────────────
const checkAccess = async (req, res, next) => {
  try {
    const profile = await FamilyProfile.findById(req.params.profileId);
    if (!profile) return successResponse(res, 200, 'No access', { hasAccess: false });

    const grant = await getUsableGrant(profile.ownerUserId, req.user);
    if (!grant || !grant.coversProfile(profile._id))
      return successResponse(res, 200, 'No access', { hasAccess: false });

    return successResponse(res, 200, 'Access found', {
      hasAccess: true,
      canView: !!grant.canView,
      canUpload: !!grant.canUpload,
      canEdit: !!grant.canEdit,
      expiryDate: grant.expiryDate,
    });
  } catch (error) { next(error); }
};

module.exports = {
  lookupUser, shareAccess, acceptInvitation, updatePermissions, revokeAccess,
  getGrantedAccess, getSharedWithMe, getSharedProfileRecords, checkAccess,
};
