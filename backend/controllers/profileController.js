const FamilyProfile = require("../models/FamilyProfile");
const { successResponse, errorResponse } = require("../utils/apiResponse");

// GET /api/profiles
const getProfiles = async (req, res, next) => {
  try {
    const profiles = await FamilyProfile.find({ ownerUserId: req.user._id, isActive: true }).sort({ createdAt: 1 });
    return successResponse(res, 200, "Profiles fetched", { profiles });
  } catch (error) { next(error); }
};

// GET /api/profiles/:id
const getProfile = async (req, res, next) => {
  try {
    const profile = await FamilyProfile.findOne({ _id: req.params.id, ownerUserId: req.user._id, isActive: true });
    if (!profile) return errorResponse(res, 404, "Profile not found");
    return successResponse(res, 200, "Profile fetched", { profile });
  } catch (error) { next(error); }
};

// POST /api/profiles
const createProfile = async (req, res, next) => {
  try {
    const count = await FamilyProfile.countDocuments({ ownerUserId: req.user._id, isActive: true });
    if (count >= 10) return errorResponse(res, 400, "Maximum 10 family profiles allowed");

    const { profileName, age, gender, bloodGroup, relationship, dateOfBirth, actualName, allergies, chronicConditions } = req.body;
    const profile = await FamilyProfile.create({
      ownerUserId: req.user._id,
      profileName,
      actualName:        actualName        || "",
      age,
      gender,
      bloodGroup:        bloodGroup        || "Unknown",
      relationship,
      dateOfBirth:       dateOfBirth       || null,
      allergies:         allergies         || [],
      chronicConditions: chronicConditions || [],
    });
    return successResponse(res, 201, "Profile created successfully", { profile });
  } catch (error) { next(error); }
};

// PUT /api/profiles/:id
const updateProfile = async (req, res, next) => {
  try {
    const { profileName, actualName, age, gender, bloodGroup, relationship, dateOfBirth, allergies, chronicConditions } = req.body;
    const updates = {};
    if (profileName       !== undefined) updates.profileName       = profileName;
    if (actualName        !== undefined) updates.actualName        = actualName;
    if (age               !== undefined) updates.age               = age;
    if (gender            !== undefined) updates.gender            = gender;
    if (bloodGroup        !== undefined) updates.bloodGroup        = bloodGroup;
    if (relationship      !== undefined) updates.relationship      = relationship;
    if (dateOfBirth       !== undefined) updates.dateOfBirth       = dateOfBirth;
    if (allergies         !== undefined) updates.allergies         = allergies;
    if (chronicConditions !== undefined) updates.chronicConditions = chronicConditions;

    const profile = await FamilyProfile.findOneAndUpdate(
      { _id: req.params.id, ownerUserId: req.user._id },
      updates,
      { new: true, runValidators: true }
    );
    if (!profile) return errorResponse(res, 404, "Profile not found");
    return successResponse(res, 200, "Profile updated", { profile });
  } catch (error) { next(error); }
};

// DELETE /api/profiles/:id
const deleteProfile = async (req, res, next) => {
  try {
    const profile = await FamilyProfile.findOneAndUpdate(
      { _id: req.params.id, ownerUserId: req.user._id },
      { isActive: false },
      { new: true }
    );
    if (!profile) return errorResponse(res, 404, "Profile not found");
    return successResponse(res, 200, "Profile deleted successfully");
  } catch (error) { next(error); }
};

module.exports = { getProfiles, getProfile, createProfile, updateProfile, deleteProfile };
