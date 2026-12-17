const MedicalRecord = require("../models/MedicalRecord");
const { generateHealthSummary } = require("../services/aiSummaryService");
const { successResponse, errorResponse } = require("../utils/apiResponse");

// GET /api/summary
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
const getSharedSummary = async (req, res, next) => {
  try {
    const { ownerUserId } = req.params;
    const AccessControl = require("../models/AccessControl");
    const access = await AccessControl.findOne({
      ownerUserId,
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active",
      expiryDate: { $gt: new Date() },
    });
    if (!access) return errorResponse(res, 403, "Access denied");

    const records = await MedicalRecord.find({ ownerUserId, isDeleted: false }).lean();
    const summary = await generateHealthSummary(records);
    return successResponse(res, 200, "Shared health summary generated", { summary });
  } catch (error) { next(error); }
};

module.exports = { getHealthSummary, getSharedSummary };
