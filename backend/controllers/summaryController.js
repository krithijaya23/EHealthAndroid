const MedicalRecord = require("../models/MedicalRecord");
const { generateHealthSummary } = require("../services/aiSummaryService");
const { successResponse, errorResponse } = require("../utils/apiResponse");
const { getUsableGrant, grantAllows, logAudit } = require("../middleware/permissions");

// GET /api/summary — patients only (route guard: requirePatient in summaryRoutes)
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

// GET /api/summary/shared/:ownerUserId
// Patients + verified doctors. For doctors: grant checked + scoped to covered profiles.
const getSharedSummary = async (req, res, next) => {
  try {
    const { ownerUserId } = req.params;

    const grant = await getUsableGrant(ownerUserId, req.user);
    if (!grant || !grantAllows(grant, "view"))
      return errorResponse(res, 403, "Access denied or expired");

    // Scope to profiles covered by this specific grant
    const filter = { ownerUserId, isDeleted: false };
    if (grant.profileId) filter.profileId = grant.profileId;

    const records = await MedicalRecord.find(filter).lean();

    logAudit({ ownerUserId: grant.ownerUserId, actorUserId: req.user._id,
      actorEmail: req.user.email, action: "record_viewed",
      accessControlId: grant._id, profileId: grant.profileId,
      detail: `${req.user.role} viewed shared health summary` });

    const summary = await generateHealthSummary(records);
    return successResponse(res, 200, "Shared health summary generated", { summary });
  } catch (error) { next(error); }
};

module.exports = { getHealthSummary, getSharedSummary };
