const User = require('../models/User');
const DoctorPatientRelationship = require('../models/DoctorPatientRelationship');
const DoctorProfile = require('../models/DoctorProfile');
const { successResponse, errorResponse } = require('../utils/apiResponse');

// ─── GET /api/doctor-patient/lookup?email= ───────────────────────────────────
// Validates an email against all 4 error cases before the patient adds a doctor.
// Returns doctor info on success so the patient can see who they're adding.
const lookupDoctor = async (req, res, next) => {
  try {
    const email = (req.query.email || '').trim().toLowerCase();

    // Basic format check
    if (!email || !/^\S+@\S+\.\S+$/.test(email)) {
      return res.status(400).json({
        success: false,
        errorCode: 'INVALID_EMAIL_FORMAT',
        message: 'Invalid email address. Please enter a registered doctor email.',
      });
    }

    // Cannot add yourself
    if (email === req.user.email.toLowerCase()) {
      return res.status(400).json({
        success: false,
        errorCode: 'SELF_ADD',
        message: 'You cannot add yourself as a doctor.',
      });
    }

    // Case 1: Account does not exist
    const targetUser = await User.findOne({ email }).select('fullName email role verificationStatus isActive');
    if (!targetUser) {
      return res.status(404).json({
        success: false,
        errorCode: 'USER_NOT_FOUND',
        message: 'No registered doctor found with this email address.',
      });
    }

    // Case 2: Account exists but not a doctor
    if (targetUser.role !== 'doctor') {
      return res.status(400).json({
        success: false,
        errorCode: 'NOT_A_DOCTOR',
        message: 'This email is not associated with a doctor account.',
      });
    }

    // Case 3: Doctor exists but pending verification (not yet usable)
    if (targetUser.isPendingDoctor()) {
      return res.status(400).json({
        success: false,
        errorCode: 'DOCTOR_PENDING',
        message: 'This doctor account is pending verification and cannot be added yet.',
      });
    }

    // Case 4: Already added (and still active)
    const existing = await DoctorPatientRelationship.findOne({
      patientUserId: req.user._id,
      doctorUserId: targetUser._id,
      status: 'active',
    });
    if (existing) {
      return res.status(400).json({
        success: false,
        errorCode: 'ALREADY_ADDED',
        message: 'This doctor has already been added.',
      });
    }

    // Success — return doctor info + their professional profile if available
    const doctorProfile = await DoctorProfile.findOne({ userId: targetUser._id })
      .select('specialization hospital qualification experience');

    return successResponse(res, 200, 'Doctor found', {
      doctor: {
        _id:              targetUser._id,
        fullName:         targetUser.fullName,
        email:            targetUser.email,
        verificationStatus: targetUser.verificationStatus,
        specialization:   doctorProfile?.specialization || '',
        hospital:         doctorProfile?.hospital       || '',
        qualification:    doctorProfile?.qualification  || '',
        experience:       doctorProfile?.experience     || 0,
      },
    });
  } catch (error) { next(error); }
};

// ─── POST /api/doctor-patient/add ────────────────────────────────────────────
// Adds a verified doctor to the patient's doctor list.
// Re-runs all validations server-side — never trusts client-side lookup result.
const addDoctor = async (req, res, next) => {
  try {
    const { doctorEmail } = req.body;
    const email = (doctorEmail || '').trim().toLowerCase();

    if (!email) return errorResponse(res, 400, 'Doctor email is required');

    const targetUser = await User.findOne({ email }).select('fullName email role verificationStatus isActive');

    if (!targetUser) {
      return errorResponse(res, 404, 'No registered doctor found with this email address.');
    }
    if (targetUser.role !== 'doctor') {
      return errorResponse(res, 400, 'This email is not associated with a doctor account.');
    }
    if (targetUser.isPendingDoctor()) {
      return errorResponse(res, 400, 'This doctor account is pending verification and cannot be added yet.');
    }
    if (email === req.user.email.toLowerCase()) {
      return errorResponse(res, 400, 'You cannot add yourself as a doctor.');
    }

    // Check for existing relationship (including previously removed — allow re-add)
    const existing = await DoctorPatientRelationship.findOne({
      patientUserId: req.user._id,
      doctorUserId: targetUser._id,
    });

    if (existing) {
      if (existing.status === 'active') {
        return errorResponse(res, 400, 'This doctor has already been added.');
      }
      // Re-activate a previously removed relationship
      existing.status = 'active';
      existing.addedAt = new Date();
      await existing.save();

      const doctorProfile = await DoctorProfile.findOne({ userId: targetUser._id });
      return successResponse(res, 200, 'Doctor re-added successfully', {
        relationship: buildRelationshipResponse(existing, targetUser, doctorProfile),
      });
    }

    // Fetch doctor profile for snapshot
    const doctorProfile = await DoctorProfile.findOne({ userId: targetUser._id });

    const relationship = await DoctorPatientRelationship.create({
      patientUserId:        req.user._id,
      doctorUserId:         targetUser._id,
      doctorEmail:          targetUser.email,
      doctorName:           targetUser.fullName,
      doctorSpecialization: doctorProfile?.specialization || '',
      doctorHospital:       doctorProfile?.hospital       || '',
    });

    return successResponse(res, 201, 'Doctor added successfully', {
      relationship: buildRelationshipResponse(relationship, targetUser, doctorProfile),
    });
  } catch (error) {
    // Handle unique-index violation (race condition)
    if (error.code === 11000) {
      return errorResponse(res, 400, 'This doctor has already been added.');
    }
    next(error);
  }
};

// ─── GET /api/doctor-patient/my-doctors ──────────────────────────────────────
// Returns the list of doctors the patient has added, with their profile info.
const getMyDoctors = async (req, res, next) => {
  try {
    const relationships = await DoctorPatientRelationship.find({
      patientUserId: req.user._id,
      status: 'active',
    })
      .populate('doctorUserId', 'fullName email verificationStatus profilePhoto')
      .sort({ addedAt: -1 });

    // Enrich with DoctorProfile data
    const doctorIds = relationships.map(r => r.doctorUserId?._id).filter(Boolean);
    const profiles  = await DoctorProfile.find({ userId: { $in: doctorIds } });
    const profileMap = {};
    profiles.forEach(p => { profileMap[p.userId.toString()] = p; });

    // For each relationship, also check whether a usable or pending access grant exists
    const AccessControl = require('../models/AccessControl');
    const grants = await AccessControl.find({
      ownerUserId: req.user._id,
      status: { $in: ['active', 'pending'] },
      expiryDate: { $gt: new Date() },
    });
    const grantedDoctorIds = new Set(
      grants.map(g => g.targetUserId?.toString()).filter(Boolean)
    );
    // Separate tracking for active vs pending so the UI can show the right label
    const activeDoctorIds = new Set(
      grants.filter(g => g.status === 'active').map(g => g.targetUserId?.toString()).filter(Boolean)
    );
    const pendingDoctorIds = new Set(
      grants.filter(g => g.status === 'pending').map(g => g.targetUserId?.toString()).filter(Boolean)
    );

    const doctors = relationships
      .filter(r => r.doctorUserId) // skip orphaned records
      .map(r => {
        const dp = profileMap[r.doctorUserId._id.toString()];
        const uid = r.doctorUserId._id.toString();
        const hasActiveGrant  = activeDoctorIds.has(uid);
        const hasPendingGrant = pendingDoctorIds.has(uid) && !hasActiveGrant;
        return {
          relationshipId:   r._id,
          doctorId:         r.doctorUserId._id,
          fullName:         r.doctorUserId.fullName,
          email:            r.doctorUserId.email,
          profilePhoto:     r.doctorUserId.profilePhoto,
          verificationStatus: r.doctorUserId.verificationStatus,
          specialization:   dp?.specialization || r.doctorSpecialization || '',
          hospital:         dp?.hospital       || r.doctorHospital       || '',
          qualification:    dp?.qualification  || '',
          addedAt:          r.addedAt,
          hasActiveGrant,
          hasPendingGrant,
        };
      });

    return successResponse(res, 200, 'My doctors fetched', { doctors });
  } catch (error) { next(error); }
};

// ─── DELETE /api/doctor-patient/remove/:doctorId ─────────────────────────────
// Patient removes a doctor from their list (soft delete).
const removeDoctor = async (req, res, next) => {
  try {
    const relationship = await DoctorPatientRelationship.findOneAndUpdate(
      { patientUserId: req.user._id, doctorUserId: req.params.doctorId, status: 'active' },
      { status: 'removed' },
      { new: true }
    );
    if (!relationship) return errorResponse(res, 404, 'Doctor relationship not found');
    return successResponse(res, 200, 'Doctor removed from your list');
  } catch (error) { next(error); }
};

// ─── Helpers ──────────────────────────────────────────────────────────────────
function buildRelationshipResponse(rel, user, dp) {
  return {
    relationshipId:   rel._id,
    doctorId:         user._id,
    fullName:         user.fullName,
    email:            user.email,
    verificationStatus: user.verificationStatus,
    specialization:   dp?.specialization || rel.doctorSpecialization || '',
    hospital:         dp?.hospital       || rel.doctorHospital       || '',
    addedAt:          rel.addedAt || rel.createdAt,
  };
}

module.exports = { lookupDoctor, addDoctor, getMyDoctors, removeDoctor };
