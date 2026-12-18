const MedicalRecord = require("../models/MedicalRecord");
const { successResponse } = require("../utils/apiResponse");
const { getMonthlyVisits } = require("../services/aiSummaryService");

// Records belonging to this user as owner OR uploader
const userFilter = (userId) => ({
  $or: [{ ownerUserId: userId }, { uploadedByUserId: userId }],
  isDeleted: false,
});

// GET /api/analytics/dashboard
const getDashboardStats = async (req, res, next) => {
  try {
    // ── Verified doctors: scope to records covered by active grants ───────────
    if (req.user.role === 'doctor') {
      const AccessControl = require('../models/AccessControl');
      const grants = await AccessControl.find({
        $or: [{ targetUserId: req.user._id }, { targetEmail: req.user.email }],
        status: 'active',
        expiryDate: { $gt: new Date() },
        canView: true,
      });
      if (!grants.length) {
        return successResponse(res, 200, 'No active patient grants', {
          stats: { totalRecords: 0, recordsThisMonth: 0, sharedCount: 0, recentRecords: [] },
        });
      }
      const ownerIds = grants.map(g => g.ownerUserId);
      const profileIds = grants.map(g => g.profileId).filter(Boolean);
      const filter = {
        ownerUserId: { $in: ownerIds },
        isDeleted: false,
        ...(profileIds.length ? { profileId: { $in: profileIds } } : {}),
      };
      const totalRecords = await MedicalRecord.countDocuments(filter);
      const startOfMonth = new Date(); startOfMonth.setDate(1); startOfMonth.setHours(0,0,0,0);
      const recordsThisMonth = await MedicalRecord.countDocuments({ ...filter, createdAt: { $gte: startOfMonth } });
      const recentRecords = await MedicalRecord.find(filter)
        .sort({ createdAt: -1 }).limit(5)
        .select('_id recordType doctorName hospitalName diagnosis visitDate createdAt');
      return successResponse(res, 200, 'Dashboard stats fetched', {
        stats: { totalRecords, recordsThisMonth, sharedCount: grants.length, recentRecords },
      });
    }

    // ── Patients: existing owner/uploader filter ──────────────────────────────
    const filter = {
      $or: [{ ownerUserId: req.user._id }, { uploadedByUserId: req.user._id }],
      isDeleted: false,
    };
    const totalRecords = await MedicalRecord.countDocuments(filter);
    const startOfMonth = new Date(); startOfMonth.setDate(1); startOfMonth.setHours(0,0,0,0);
    const recordsThisMonth = await MedicalRecord.countDocuments({ ...filter, createdAt: { $gte: startOfMonth } });
    const AccessControl = require('../models/AccessControl');
    const sharedCount = await AccessControl.countDocuments({
      ownerUserId: req.user._id, status: 'active', expiryDate: { $gt: new Date() },
    });
    const recentRecords = await MedicalRecord.find(filter)
      .sort({ createdAt: -1 }).limit(5)
      .select('_id recordType doctorName hospitalName diagnosis visitDate createdAt');
    return successResponse(res, 200, 'Dashboard stats fetched', {
      stats: { totalRecords, recordsThisMonth, sharedCount, recentRecords },
    });
  } catch (error) { next(error); }
};

// GET /api/analytics
const getAnalytics = async (req, res, next) => {
  try {
    const filter = userFilter(req.user._id);
    const records = await MedicalRecord.find(filter).lean();

    if (!records.length) {
      return successResponse(res, 200, "No records found", {
        analytics: { totalRecords: 0, monthlyVisits: [], diagnosisDistribution: [], hospitalVisits: [], recordTypeDistribution: [], recentActivity: [] },
      });
    }

    const monthlyVisits = getMonthlyVisits(records);

    const diagnosisMap = {};
    records.forEach(r => { if (r.diagnosis) { const k = r.diagnosis.trim().toLowerCase(); diagnosisMap[k] = (diagnosisMap[k] || 0) + 1; } });
    const diagnosisDistribution = Object.entries(diagnosisMap).sort((a,b)=>b[1]-a[1]).slice(0,8).map(([name,value])=>({name,value}));

    const hospitalMap = {};
    records.forEach(r => { if (r.hospitalName) { const k = r.hospitalName.trim(); hospitalMap[k] = (hospitalMap[k]||0)+1; } });
    const hospitalVisits = Object.entries(hospitalMap).sort((a,b)=>b[1]-a[1]).slice(0,6).map(([name,visits])=>({name,visits}));

    const typeMap = {};
    records.forEach(r => { const k = r.recordType||"Other"; typeMap[k]=(typeMap[k]||0)+1; });
    const recordTypeDistribution = Object.entries(typeMap).map(([name,value])=>({name,value}));

    const recentActivity = records.slice(0,5).map(r=>({
      _id: r._id, doctorName: r.doctorName, hospitalName: r.hospitalName,
      diagnosis: r.diagnosis, visitDate: r.visitDate, recordType: r.recordType,
    }));

    return successResponse(res, 200, "Analytics fetched", {
      analytics: { totalRecords: records.length, monthlyVisits, diagnosisDistribution, hospitalVisits, recordTypeDistribution, recentActivity },
    });
  } catch (error) { next(error); }
};

module.exports = { getAnalytics, getDashboardStats };
