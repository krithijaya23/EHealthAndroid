const AccessControl = require("../models/AccessControl");
const User          = require("../models/User");
const { successResponse, errorResponse } = require("../utils/apiResponse");

// GET /api/access/lookup-user
const lookupUser = async (req, res, next) => {
  try {
    const { email } = req.query;
    if (!email) return errorResponse(res, 400, "Email is required");
    if (email.toLowerCase() === req.user.email.toLowerCase()) return errorResponse(res, 400, "Cannot share access with yourself");
    const user = await User.findOne({ email: email.toLowerCase() });
    if (!user) return successResponse(res, 200, "User not found", { found: false });
    return successResponse(res, 200, "User found", { found: true, user: { _id: user._id, fullName: user.fullName, email: user.email, profilePhoto: user.profilePhoto, role: user.role } });
  } catch (error) { next(error); }
};

// POST /api/access/share
const shareAccess = async (req, res, next) => {
  try {
    const { targetEmail, accessType, expiryDays, customExpiry, relationship } = req.body;
    if (!targetEmail) return errorResponse(res, 400, "Target email is required");
    if (targetEmail.toLowerCase() === req.user.email.toLowerCase()) return errorResponse(res, 400, "Cannot share access with yourself");

    const targetUser = await User.findOne({ email: targetEmail.toLowerCase() });
    if (!targetUser) return errorResponse(res, 404, "No account found with this email. The person must sign up first.");

    let expiryDate;
    if (customExpiry) { expiryDate = new Date(customExpiry); expiryDate.setHours(23,59,59,999); }
    else { expiryDate = new Date(); expiryDate.setDate(expiryDate.getDate() + (parseInt(expiryDays)||7)); }
    if (expiryDate <= new Date()) return errorResponse(res, 400, "Expiry date must be in the future");

    const resolvedRel = relationship || (targetUser.role === "doctor" ? "Doctor" : "Other");

    let access = await AccessControl.findOne({ ownerUserId: req.user._id, targetUserId: targetUser._id, status: "active" });
    if (access) {
      access.accessType  = accessType || "view";
      access.expiryDate  = expiryDate;
      access.relationship = resolvedRel;
      await access.save();
    } else {
      access = await AccessControl.create({
        ownerUserId:  req.user._id,
        targetEmail:  targetEmail.toLowerCase(),
        targetUserId: targetUser._id,
        accessType:   accessType || "view",
        expiryDate,
        sharedBy:     req.user.fullName,
        relationship: resolvedRel,
        status:       "active",
      });
    }
    await access.populate("targetUserId", "fullName email profilePhoto role");
    return successResponse(res, 200, "Access shared successfully", { access });
  } catch (error) { next(error); }
};

// DELETE /api/access/revoke/:id
const revokeAccess = async (req, res, next) => {
  try {
    const access = await AccessControl.findOneAndUpdate(
      { _id: req.params.id, ownerUserId: req.user._id },
      { status: "revoked" },
      { new: true }
    );
    if (!access) return errorResponse(res, 404, "Access record not found");
    return successResponse(res, 200, "Access revoked successfully");
  } catch (error) { next(error); }
};

// GET /api/access/granted
const getGrantedAccess = async (req, res, next) => {
  try {
    await AccessControl.updateMany(
      { ownerUserId: req.user._id, status: "active", expiryDate: { $lte: new Date() } },
      { status: "expired" }
    );
    const accessList = await AccessControl.find({ ownerUserId: req.user._id })
      .populate("targetUserId", "fullName email profilePhoto role")
      .sort({ createdAt: -1 });
    return successResponse(res, 200, "Access list fetched", { accessList });
  } catch (error) { next(error); }
};

// GET /api/access/shared-with-me
const getSharedWithMe = async (req, res, next) => {
  try {
    const accessList = await AccessControl.find({
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active",
      expiryDate: { $gt: new Date() },
    }).populate("ownerUserId", "fullName email profilePhoto role");
    return successResponse(res, 200, "Shared profiles fetched", { accessList });
  } catch (error) { next(error); }
};

// GET /api/access/shared-profile/:profileId
const getSharedProfileRecords = async (req, res, next) => {
  try {
    const ownerUserId = req.params.profileId;
    const access = await AccessControl.findOne({
      ownerUserId,
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active", expiryDate: { $gt: new Date() },
    });
    if (!access) return errorResponse(res, 403, "Access denied or expired");
    const MedicalRecord = require("../models/MedicalRecord");
    const records = await MedicalRecord.find({ ownerUserId, isDeleted: false }).lean();
    return successResponse(res, 200, "Shared profile records fetched", { records, accessType: access.accessType, expiryDate: access.expiryDate });
  } catch (error) { next(error); }
};

// GET /api/access/managed-account/:ownerUserId
const getManagedAccount = async (req, res, next) => {
  try {
    const { ownerUserId } = req.params;
    const access = await AccessControl.findOne({
      ownerUserId,
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active", expiryDate: { $gt: new Date() },
    });
    if (!access) return errorResponse(res, 403, "Access denied or expired");
    const owner = await User.findById(ownerUserId).select("fullName email profilePhoto");
    if (!owner) return errorResponse(res, 404, "Account not found");
    const MedicalRecord = require("../models/MedicalRecord");
    const records = await MedicalRecord.find({ ownerUserId, isDeleted: false }).lean();
    return successResponse(res, 200, "Account data fetched", { owner, records, accessType: access.accessType, expiryDate: access.expiryDate });
  } catch (error) { next(error); }
};

// GET /api/access/check/:profileId
const checkAccess = async (req, res, next) => {
  try {
    const access = await AccessControl.findOne({
      ownerUserId: req.params.profileId,
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active", expiryDate: { $gt: new Date() },
    });
    if (!access) return successResponse(res, 200, "No access", { hasAccess: false });
    return successResponse(res, 200, "Access found", { hasAccess: true, accessType: access.accessType, expiryDate: access.expiryDate });
  } catch (error) { next(error); }
};

module.exports = { lookupUser, shareAccess, revokeAccess, getGrantedAccess, getSharedWithMe, getSharedProfileRecords, getManagedAccount, checkAccess };
