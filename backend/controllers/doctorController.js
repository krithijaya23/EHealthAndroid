const MedicalRecord = require("../models/MedicalRecord");
const AccessControl = require("../models/AccessControl");
const { generateHealthSummary } = require("../services/aiSummaryService");
const { successResponse, errorResponse } = require("../utils/apiResponse");

// GET /api/doctor/patients
const getSharedPatients = async (req, res, next) => {
  try {
    const accessList = await AccessControl.find({
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active",
      expiryDate: { $gt: new Date() },
    }).populate("ownerUserId", "fullName email profilePhoto");

    const patients = accessList.map(a => ({
      accessId:   a._id,
      accessType: a.accessType,
      expiryDate: a.expiryDate,
      owner:      a.ownerUserId,
    }));
    return successResponse(res, 200, "Shared patients fetched", { patients });
  } catch (error) { next(error); }
};

// GET /api/doctor/patient/:profileId/timeline
const getPatientTimeline = async (req, res, next) => {
  try {
    const { profileId } = req.params;
    const access = await AccessControl.findOne({
      ownerUserId: profileId,
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active", expiryDate: { $gt: new Date() },
    });
    if (!access) return errorResponse(res, 403, "Access denied to this patient profile");

    const records = await MedicalRecord.find({ ownerUserId: profileId, isDeleted: false }).lean();
    const summary = await generateHealthSummary(records);
    return successResponse(res, 200, "Patient timeline fetched", { records, summary, accessType: access.accessType });
  } catch (error) { next(error); }
};

// POST /api/doctor/patient/:profileId/upload
const doctorUploadRecord = async (req, res, next) => {
  try {
    const { profileId } = req.params;
    const access = await AccessControl.findOne({
      ownerUserId: profileId,
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      accessType: { $in: ["upload", "manage"] },
      status: "active", expiryDate: { $gt: new Date() },
    });
    if (!access) return errorResponse(res, 403, "Upload access denied for this patient");

    const { doctorName, hospitalName, diagnosis, notes, visitDate, recordType } = req.body;
    const record = await MedicalRecord.create({
      ownerUserId:      profileId,
      uploadedByUserId: req.user._id,
      recordType:       recordType   || "Other",
      doctorName:       doctorName   || req.user.fullName || "",
      hospitalName:     hospitalName || "",
      diagnosis:        diagnosis    || "",
      notes:            notes        || "",
      visitDate:        visitDate    || new Date(),
    });
    return successResponse(res, 201, "Record uploaded by doctor", { record });
  } catch (error) { next(error); }
};

module.exports = { getSharedPatients, getPatientTimeline, doctorUploadRecord };
