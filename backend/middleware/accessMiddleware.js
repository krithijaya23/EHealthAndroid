const FamilyProfile = require("../models/FamilyProfile");
const AccessControl = require("../models/AccessControl");

const checkProfileAccess = async (req, res, next) => {
  try {
    const profileId = req.params.profileId || req.body.profileId;
    if (!profileId) {
      return res.status(400).json({ success: false, message: "Profile ID is required" });
    }

    // 1. Owner check
    const ownedProfile = await FamilyProfile.findOne({
      _id: profileId,
      ownerUserId: req.user._id,
      isActive: true,
    });
    if (ownedProfile) {
      req.profile    = ownedProfile;
      req.accessType = "owner";
      return next();
    }

    // 2. Shared access check
    const profile = await FamilyProfile.findOne({ _id: profileId, isActive: true });
    if (!profile) {
      return res.status(403).json({ success: false, message: "Access denied to this profile" });
    }

    const access = await AccessControl.findOne({
      ownerUserId: profile.ownerUserId,
      $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
      status: "active",
      expiryDate: { $gt: new Date() },
    });
    if (!access) {
      return res.status(403).json({ success: false, message: "Access denied to this profile" });
    }

    req.profile    = profile;
    req.accessType = access.accessType;
    next();
  } catch (error) {
    next(error);
  }
};

const requireUploadAccess = (req, res, next) => {
  if (req.accessType === "owner" || req.accessType === "upload" || req.accessType === "manage") {
    return next();
  }
  return res.status(403).json({ success: false, message: "Upload permission required for this profile" });
};

module.exports = { checkProfileAccess, requireUploadAccess };
