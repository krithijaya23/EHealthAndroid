const MedicalRecord = require("../models/MedicalRecord");
const { generateHealthSummary } = require("../services/aiSummaryService");
const { successResponse, errorResponse } = require("../utils/apiResponse");
const { getUsableGrant, grantAllows, logAudit } = require("../middleware/permissions");

// GET /api/summary — own records (owner or uploader)
const getHealthSummary = async (req, res, next) => {
  try {
    const filter = {
      $or: [{ ownerUserId: req.user._id }, { uploadedByUserId: req.user._id }],
      isDeleted: false,
    };
    const records = await MedicalRecord.find(filter).lean();
    const summary = await generateHealthSummary(records);
    return successResponse(res, 200, "Health summary generated", { summary });
  } catch (error) { next(error); }
};

// GET /api/summary/shared/:ownerUserId — recipient with view permission only
const getSharedSummary = async (req, res, next) => {
  try {
    const { ownerUserId } = req.params;

    const grant = await getUsableGrant(ownerUserId, req.user);
    if (!grant || !grantAllows(grant, "view"))
      return errorResponse(res, 403, "Access denied or expired");

    const filter = { ownerUserId, isDeleted: false };
    if (grant.profileId) filter.profileId = grant.profileId; // profile-scoped grant
    const records = await MedicalRecord.find(filter).lean();

    logAudit({ ownerUserId: grant.ownerUserId, actorUserId: req.user._id,
      actorEmail: req.user.email, action: "record_viewed",
      accessControlId: grant._id, profileId: grant.profileId,
      detail: "recipient viewed shared health summary" });

    const summary = await generateHealthSummary(records);
    return successResponse(res, 200, "Shared health summary generated", { summary });
  } catch (error) { next(error); }
};

module.exports = { getHealthSummary, getSharedSummary };
