const MedicalRecord = require("../models/MedicalRecord");
const AccessControl = require("../models/AccessControl");
const { generateHealthSummary } = require("../services/aiSummaryService");
const { successResponse, errorResponse } = require("../utils/apiResponse");
const { expireStaleGrants, getUsableGrant, grantAllows, logAudit } = require("../middleware/permissions");

// GET /api/doctor/patients — accounts that shared access with this doctor
const getSharedPatients = async (req, res, next) => {
  try {
    await expireStaleGrants({
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
    });

    const accessList = await AccessControl.find({
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: { $in: ["pending", "active", "expired"] },
    }).populate("ownerUserId", "fullName email profilePhoto");

    const patients = accessList
      .filter((a) => a.ownerUserId)
      .map((a) => ({
        accessId:   a._id,
        status:     a.status,
        permissions: { canView: a.canView, canUpload: a.canUpload, canEdit: a.canEdit },
        expiryDate: a.expiryDate,
        owner:      a.ownerUserId,
      }));

    return successResponse(res, 200, "Shared patients fetched", { patients });
  } catch (error) { next(error); }
};

// GET /api/doctor/patient/:profileId/timeline — view-permitted records + summary
const getPatientTimeline = async (req, res, next) => {
  try {
    const { profileId } = req.params;
    const FamilyProfile = require("../models/FamilyProfile");
    const profile = await FamilyProfile.findById(profileId);
    if (!profile) return errorResponse(res, 404, "Shared profile not found");

    const grant = await getUsableGrant(profile.ownerUserId, req.user);
    if (!grant || !grant.coversProfile(profile._id) || !grantAllows(grant, "view"))
      return errorResponse(res, 403, "Access denied to this patient profile");

    const records = await MedicalRecord
      .find({ ownerUserId: profile.ownerUserId, profileId: profile._id, isDeleted: false })
      .populate("uploadedByUserId", "fullName email role")
      .lean();
    const summary = await generateHealthSummary(records);

    return successResponse(res, 200, "Patient timeline fetched",
      { records, summary, accessType: grant.canEdit ? "manage" : (grant.canUpload ? "upload" : "view") });
  } catch (error) { next(error); }
};

// POST /api/doctor/patient/:profileId/upload — upload-permitted recipient upload
const doctorUploadRecord = async (req, res, next) => {
  try {
    const { profileId } = req.params;
    const FamilyProfile = require("../models/FamilyProfile");
    const profile = await FamilyProfile.findById(profileId);
    if (!profile) return errorResponse(res, 404, "Shared profile not found");

    const grant = await getUsableGrant(profile.ownerUserId, req.user);
    if (!grant || !grant.coversProfile(profile._id))
      return errorResponse(res, 403, "Access denied or expired");
    if (!grantAllows(grant, "upload"))
      return errorResponse(res, 403, "Upload access denied for this patient");

    const { doctorName, hospitalName, diagnosis, notes, visitDate, recordType } = req.body;

    // Saved into the OWNER's collection with the recipient as uploader
    const record = await MedicalRecord.create({
      ownerUserId: profile.ownerUserId,
      profileId: profile._id,
      uploadedByUserId: req.user._id,
      recordType:       recordType    || "Other",
      doctorName:       doctorName    || req.user.fullName || "",
      hospitalName:     hospitalName  || "",
      diagnosis:        diagnosis     || "",
      notes:            notes         || "",
      visitDate:        visitDate     || new Date(),
    });

    grant.lastActivityAt = new Date();
    await grant.save().catch(() => {});

    logAudit({ ownerUserId: profile.ownerUserId, actorUserId: req.user._id,
      actorEmail: req.user.email, action: "record_uploaded", recordId: record._id,
      accessControlId: grant._id, profileId: profile._id,
      detail: "uploaded by doctor via shared access" });

    return successResponse(res, 201, "Record uploaded by doctor", { record });
  } catch (error) { next(error); }
};

module.exports = { getSharedPatients, getPatientTimeline, doctorUploadRecord };
