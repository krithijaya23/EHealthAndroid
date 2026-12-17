const MedicalRecord = require("../models/MedicalRecord");
const { runOCR }    = require("../services/ocrService");
const { successResponse, errorResponse } = require("../utils/apiResponse");

const parseJSON = (str, fallback = []) => {
  if (!str) return fallback;
  if (Array.isArray(str)) return str;
  try { return JSON.parse(str); } catch { return fallback; }
};

const canAccessRecord = async (record, userId, userEmail, requireWrite = false) => {
  const uid = userId.toString();
  // Owner check
  if (record.ownerUserId && record.ownerUserId.toString() === uid) return true;
  // Uploader check — user who uploaded the record can always access/delete it
  if (record.uploadedByUserId && record.uploadedByUserId.toString() === uid) return true;
  // Shared access check
  const AccessControl = require("../models/AccessControl");
  const query = {
    ownerUserId: record.ownerUserId,
    $or: [{ targetUserId: userId }, { targetEmail: userEmail }],
    status: "active",
    expiryDate: { $gt: new Date() },
  };
  if (requireWrite) query.accessType = { $in: ["upload", "manage"] };
  const access = await AccessControl.findOne(query);
  return !!access;
};

// POST /api/records/ocr-extract
const ocrExtract = async (req, res, next) => {
  try {
    if (!req.file) return errorResponse(res, 400, "No file uploaded");
    let ocrResult = {
      extractedText: "", documentType: "Other", ocrConfidence: "none",
      doctorName: "", hospitalName: "", diagnosis: "", notes: "",
      visitDate: "", medicines: [], labName: "", patientName: "",
      labTests: [], impression: "", scanType: "", bodyPart: "",
      findings: "", admissionDate: "", dischargeDate: "",
      treatmentSummary: "", dischargeAdvice: "", conditionAtDischarge: "",
      billNumber: "", totalAmount: "", lineItems: [], labReportName: "",
    };
    try {
      ocrResult = await runOCR(req.file.buffer, req.file.mimetype, req.body.recordType || null);
    } catch (err) {
      console.error("OCR error:", err.message);
    }
    return successResponse(res, 200, "OCR extraction complete", { extracted: ocrResult });
  } catch (error) { next(error); }
};

// POST /api/records/upload
const uploadRecord = async (req, res, next) => {
  try {
    const b = req.body;
    let ocrData = {};
    if (req.file) {
      try {
        const buf = req.file.buffer || (req.file.path ? require("fs").readFileSync(req.file.path) : null);
        if (buf) ocrData = await runOCR(buf, req.file.mimetype, b.recordType || null);
      } catch (e) { console.error("OCR:", e.message); }
    }

    // ownerUserId is ALWAYS the authenticated user's _id.
    // profileId is an optional tag indicating which family profile this record belongs to.
    const ownerUserId      = req.user._id;
    const uploadedByUserId = null; // same user uploading their own record

    const medicines = parseJSON(b.medicines).length > 0 ? parseJSON(b.medicines) : (ocrData.medicines || []);
    const labTests  = parseJSON(b.labTests).length  > 0 ? parseJSON(b.labTests)  : (ocrData.labTests  || []);
    const lineItems = parseJSON(b.lineItems).length > 0 ? parseJSON(b.lineItems) : (ocrData.lineItems || []);

    const record = await MedicalRecord.create({
      ownerUserId,
      uploadedByUserId,
      profileId:            b.profileId            || null,
      doctorName:           b.doctorName           || ocrData.doctorName      || "",
      hospitalName:         b.hospitalName         || ocrData.hospitalName    || "",
      diagnosis:            b.diagnosis            || ocrData.diagnosis       || "",
      notes:                b.notes                || ocrData.notes           || "",
      visitDate:            b.visitDate            || ocrData.visitDate       || new Date(),
      labName:              b.labName              || ocrData.labName         || "",
      patientName:          b.patientName          || ocrData.patientName     || "",
      impression:           b.impression           || ocrData.impression      || "",
      scanType:             b.scanType             || ocrData.scanType        || "",
      bodyPart:             b.bodyPart             || ocrData.bodyPart        || "",
      findings:             b.findings             || ocrData.findings        || "",
      admissionDate:        b.admissionDate        || ocrData.admissionDate   || "",
      dischargeDate:        b.dischargeDate        || ocrData.dischargeDate   || "",
      treatmentSummary:     b.treatmentSummary     || ocrData.treatmentSummary     || "",
      dischargeAdvice:      b.dischargeAdvice      || ocrData.dischargeAdvice      || "",
      conditionAtDischarge: b.conditionAtDischarge || ocrData.conditionAtDischarge || "",
      billNumber:           b.billNumber           || ocrData.billNumber      || "",
      totalAmount:          b.totalAmount          || ocrData.totalAmount     || "",
      extractedText:        b.extractedText        || ocrData.extractedText   || "",
      ocrProcessed:         !!(b.extractedText || ocrData.extractedText),
      ocrConfidence:        ocrData.ocrConfidence  || "",
      medicines,
      labTests,
      lineItems,
      filePath:         req.file?.filename     || "",
      fileOriginalName: req.file?.originalname  || "",
      fileMimeType:     req.file?.mimetype      || "",
    });

    if (req.file?.filename) {
      console.log(`📎 File saved: ${req.file.filename} (${req.file.originalname}, ${req.file.mimetype})`);
    } else {
      console.log("📋 Record saved without file attachment");
    }

    return successResponse(res, 201, "Record saved successfully", { record });
  } catch (error) {
    if (req.file?.path) { try { require("fs").unlinkSync(req.file.path); } catch (_) {} }
    next(error);
  }
};

// GET /api/records
const getRecords = async (req, res, next) => {
  try {
    const { search, recordType, startDate, endDate, page = 1, limit = 10 } = req.query;

    // Base filter: user owns OR uploaded the record
    const baseFilter = {
      $or: [{ ownerUserId: req.user._id }, { uploadedByUserId: req.user._id }],
      isDeleted: false,
    };

    if (recordType) baseFilter.recordType = recordType;
    if (startDate || endDate) {
      baseFilter.visitDate = {};
      if (startDate) baseFilter.visitDate.$gte = new Date(startDate);
      if (endDate)   baseFilter.visitDate.$lte = new Date(endDate);
    }

    // Search needs to be wrapped so it ANDs with $or above
    let query = baseFilter;
    if (search) {
      query = {
        $and: [
          baseFilter,
          { $or: [
            { doctorName:   { $regex: search, $options: "i" } },
            { hospitalName: { $regex: search, $options: "i" } },
            { diagnosis:    { $regex: search, $options: "i" } },
          ]},
        ],
      };
    }

    const total   = await MedicalRecord.countDocuments(query);
    const records = await MedicalRecord.find(query)
      .sort({ visitDate: -1 })
      .skip((parseInt(page) - 1) * parseInt(limit))
      .limit(parseInt(limit))
      .populate("uploadedByUserId", "fullName email role");

    return successResponse(res, 200, "Records fetched", {
      records,
      pagination: { total, page: parseInt(page), pages: Math.ceil(total / parseInt(limit)), limit: parseInt(limit) },
    });
  } catch (error) { next(error); }
};

// GET /api/records/detail/:id
const getRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id).populate("uploadedByUserId", "fullName email role");
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");
    const hasAccess = await canAccessRecord(record, req.user._id, req.user.email);
    if (!hasAccess) return errorResponse(res, 403, "Access denied");
    return successResponse(res, 200, "Record fetched", { record });
  } catch (error) { next(error); }
};

// GET /api/records/detail/:id/download
const downloadRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");
    const hasAccess = await canAccessRecord(record, req.user._id, req.user.email);
    if (!hasAccess) return errorResponse(res, 403, "Access denied");

    const lines = [];
    const add = (label, value) => { if (value) lines.push(`${label}: ${value}`); };
    const divider = () => lines.push("─".repeat(50));

    lines.push("AAROGYAREKHA — EXTRACTED HEALTH DATA");
    lines.push(`Generated: ${new Date().toLocaleString()}`);
    divider();
    add("Record Type", record.recordType);
    add("Visit Date",  record.visitDate ? new Date(record.visitDate).toLocaleDateString("en-GB", { day: "2-digit", month: "long", year: "numeric" }) : "");
    add("Doctor",      record.doctorName);
    add("Hospital",    record.hospitalName);
    add("Diagnosis",   record.diagnosis);
    add("Notes",       record.notes);

    if (record.recordType === "Prescription" && record.medicines?.length > 0) {
      divider(); lines.push("PRESCRIBED MEDICINES");
      record.medicines.forEach((m, i) => lines.push(`  ${i+1}. ${m.name}${m.dosage?" | "+m.dosage:""}${m.frequency?" | "+m.frequency:""}${m.duration?" | "+m.duration:""}`));
    }
    if (record.recordType === "Lab Report") {
      divider(); add("Lab", record.labName); add("Patient", record.patientName); add("Impression", record.impression);
      if (record.labTests?.length > 0) {
        lines.push("TEST RESULTS");
        record.labTests.forEach((t) => lines.push(`  ${t.testName} | ${t.value} ${t.unit} | ${t.normalRange} | ${t.status}`));
      }
    }
    if (record.extractedText) { divider(); lines.push("RAW OCR TEXT"); lines.push(record.extractedText); }
    divider(); lines.push("END OF RECORD");

    res.setHeader("Content-Type", "text/plain; charset=utf-8");
    res.setHeader("Content-Disposition", `attachment; filename="record-${record.recordType}-${new Date(record.visitDate).toISOString().split("T")[0]}.txt"`);
    res.send(lines.join("\n"));
  } catch (error) { next(error); }
};

// GET /api/records/detail/:id/file
const serveFile = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");
    const hasAccess = await canAccessRecord(record, req.user._id, req.user.email);
    if (!hasAccess) return errorResponse(res, 403, "Access denied");
    if (!record.filePath) return errorResponse(res, 404, "No file attached to this record");

    const { UPLOADS_DIR } = require("../middleware/uploadMiddleware");
    const fs   = require("fs");
    const path = require("path");
    const filePath = path.join(UPLOADS_DIR, record.filePath);
    if (!fs.existsSync(filePath)) return errorResponse(res, 404, "File not found on server");

    res.setHeader("Content-Type", record.fileMimeType || "application/octet-stream");
    res.setHeader("Content-Disposition", `inline; filename="${encodeURIComponent(record.fileOriginalName || record.filePath)}"`);
    res.setHeader("Cache-Control", "private, max-age=3600");
    fs.createReadStream(filePath).pipe(res);
  } catch (error) { next(error); }
};

// PUT /api/records/:id
const updateRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");
    const hasAccess = await canAccessRecord(record, req.user._id, req.user.email, true);
    if (!hasAccess) return errorResponse(res, 403, "Access denied");

    const fields = ["recordType","doctorName","hospitalName","diagnosis","notes","visitDate","labName","patientName","impression","scanType","bodyPart","findings","admissionDate","dischargeDate","treatmentSummary","dischargeAdvice","conditionAtDischarge","billNumber","totalAmount"];
    fields.forEach(f => { if (req.body[f] !== undefined) record[f] = req.body[f]; });
    if (req.body.medicines  !== undefined) record.medicines  = parseJSON(req.body.medicines);
    if (req.body.labTests   !== undefined) record.labTests   = parseJSON(req.body.labTests);
    if (req.body.lineItems  !== undefined) record.lineItems  = parseJSON(req.body.lineItems);

    await record.save();
    return successResponse(res, 200, "Record updated", { record });
  } catch (error) { next(error); }
};

// DELETE /api/records/:id
const deleteRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");
    const hasAccess = await canAccessRecord(record, req.user._id, req.user.email, true);
    if (!hasAccess) return errorResponse(res, 403, "Access denied");
    record.isDeleted = true;
    await record.save();
    return successResponse(res, 200, "Record deleted successfully");
  } catch (error) { next(error); }
};

module.exports = { ocrExtract, uploadRecord, getRecords, getRecord, downloadRecord, serveFile, updateRecord, deleteRecord };
