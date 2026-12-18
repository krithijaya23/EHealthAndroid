const MedicalRecord = require("../models/MedicalRecord");
const FamilyProfile = require("../models/FamilyProfile");
const AccessControl = require("../models/AccessControl");
const { runOCR } = require("../services/ocrService");
const { successResponse, errorResponse } = require("../utils/apiResponse");
const { getUsableGrant, grantAllows, canAccessRecord, logAudit } = require("../middleware/permissions");

const parseJSON = (str, fallback = []) => {
  if (!str) return fallback;
  if (Array.isArray(str)) return str;
  try { return JSON.parse(str); } catch { return fallback; }
};

// POST /api/records/ocr-extract — OCR only, never persists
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

// POST /api/records/upload — saves into the OWNER's record collection.
// Normal upload → owner = authenticated user.
// Shared upload (ownerUserId supplied and different) → validates a usable,
// non-expired grant with upload permission and a profile owned by that owner.
const uploadRecord = async (req, res, next) => {
  try {
    const b = req.body;

    // ── Skip OCR on save if extraction already happened client-side ──────────
    // The review screen sends extractedText + all structured fields.
    // Re-running OCR here wastes 30-90 s and overwrites the user's corrections.
    // Only run OCR when no structured data was sent (e.g. doctor quick-upload).
    let ocrData = {};
    const hasClientData = !!(b.extractedText || b.labTests || b.medicines
        || b.doctorName || b.hospitalName || b.diagnosis);

    if (req.file && !hasClientData) {
      try {
        const buf = req.file.buffer || (req.file.path ? require("fs").readFileSync(req.file.path) : null);
        if (buf) ocrData = await runOCR(buf, req.file.mimetype, b.recordType || null);
      } catch (e) { console.error("OCR:", e.message); }
    } else if (req.file && hasClientData) {
      // File is present for storage only — no re-extraction needed
      console.log("📋 Skipping OCR re-extraction (client sent reviewed data)");
    }

    // ── Resolve the resource owner ──────────────────────────────────────────
    let ownerUserId = req.user._id;
    let uploadedByUserId = null;
    let grant = null;

    const requestedOwner = b.ownerUserId && b.ownerUserId !== req.user._id.toString()
      ? b.ownerUserId : null;

    if (requestedOwner) {
      // Shared-context upload — enforce permission + expiry + profile ownership
      grant = await getUsableGrant(requestedOwner, req.user);
      if (!grant) return errorResponse(res, 403, "Access denied — no active sharing permission for this owner");
      if (!grantAllows(grant, "upload"))
        return errorResponse(res, 403, "Upload permission not granted for this shared profile");
      if (b.profileId) {
        const profile = await FamilyProfile.findOne({ _id: b.profileId, ownerUserId: requestedOwner });
        if (!profile) return errorResponse(res, 403, "Shared profile does not belong to the record owner");
        if (!grant.coversProfile(b.profileId))
          return errorResponse(res, 403, "This shared profile is not covered by your access grant");
      } else {
        return errorResponse(res, 400, "A shared profile must be selected for shared uploads");
      }
      ownerUserId = requestedOwner;
      uploadedByUserId = req.user._id; // preserve recipient identity
      grant.lastActivityAt = new Date();
      await grant.save().catch(() => {});
    }

    const medicines = parseJSON(b.medicines).length > 0 ? parseJSON(b.medicines) : (ocrData.medicines || []);
    const labTests  = parseJSON(b.labTests).length  > 0 ? parseJSON(b.labTests)  : (ocrData.labTests  || []);
    const lineItems = parseJSON(b.lineItems).length > 0 ? parseJSON(b.lineItems) : (ocrData.lineItems || []);

    const record = await MedicalRecord.create({
      ownerUserId,
      uploadedByUserId,
      profileId:            b.profileId            || null,
      recordType:           b.recordType           || ocrData.documentType    || "Other",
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

    logAudit({
      ownerUserId,
      actorUserId: req.user._id,
      actorEmail: req.user.email,
      action: "record_uploaded",
      recordId: record._id,
      accessControlId: grant ? grant._id : null,
      profileId: record.profileId,
      detail: grant ? "uploaded via shared access" : "uploaded by owner",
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

// GET /api/records — own records (owner OR uploader), or a shared owner's
// records when ?ownerUserId= belongs to an owner who granted view access.
const getRecords = async (req, res, next) => {
  try {
    const { ownerUserId, profileId, search, recordType, startDate, endDate, page = 1, limit = 10 } = req.query;

    let targetOwner = req.user._id;
    let grant = null;

    if (ownerUserId && ownerUserId !== req.user._id.toString()) {
      grant = await getUsableGrant(ownerUserId, req.user);
      if (!grant) return errorResponse(res, 403, "Access denied or expired");
      if (!grantAllows(grant, "view")) return errorResponse(res, 403, "View permission not granted");
      targetOwner = ownerUserId;

      grant.lastActivityAt = new Date();
      await grant.save().catch(() => {});

      logAudit({ ownerUserId: targetOwner, actorUserId: req.user._id,
        actorEmail: req.user.email, action: "record_viewed",
        accessControlId: grant._id, profileId: profileId || null,
        detail: "recipient listed shared records" });
    }

    const baseFilter = {
      $or: [
        { ownerUserId: targetOwner },
        ...(targetOwner.equals(req.user._id) ? [{ uploadedByUserId: req.user._id }] : []),
      ],
      isDeleted: false,
      ...(targetOwner.equals(req.user._id) ? {} : { ownerUserId: targetOwner }),
    };

    if (targetOwner.equals(req.user._id) && !profileId) {
      // own full history — keep owner-or-uploader scope
    }
    if (profileId) baseFilter.profileId = profileId;

    if (recordType) baseFilter.recordType = recordType;
    if (startDate || endDate) {
      baseFilter.visitDate = {};
      if (startDate) baseFilter.visitDate.$gte = new Date(startDate);
      if (endDate)   baseFilter.visitDate.$lte = new Date(endDate);
    }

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
      .populate("uploadedByUserId", "fullName email role")
      .populate("lastEditedByUserId", "fullName email");

    return successResponse(res, 200, "Records fetched", {
      records,
      pagination: { total, page: parseInt(page), pages: Math.ceil(total / parseInt(limit)), limit: parseInt(limit) },
    });
  } catch (error) { next(error); }
};

// GET /api/records/detail/:id — owner / uploader / view-permitted recipient
const getRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id)
      .populate("uploadedByUserId", "fullName email role")
      .populate("lastEditedByUserId", "fullName email");
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");

    const { allowed, grant } = await canAccessRecord({ record, user: req.user, permission: "view" });
    if (!allowed) return errorResponse(res, 403, "Access denied");

    if (grant) {
      logAudit({ ownerUserId: record.ownerUserId, actorUserId: req.user._id,
        actorEmail: req.user.email, action: "record_viewed", recordId: record._id,
        accessControlId: grant._id, profileId: record.profileId });
    }

    const plain = record.toObject();
    plain.uploadedByName  = record.uploadedByUserId?.fullName  || null;
    plain.lastEditedByName = record.lastEditedByUserId?.fullName || null;

    return successResponse(res, 200, "Record fetched", { record: plain });
  } catch (error) { next(error); }
};

// GET /api/records/detail/:id/download — text export of extracted data
const downloadRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");
    const { allowed } = await canAccessRecord({ record, user: req.user, permission: "view" });
    if (!allowed) return errorResponse(res, 403, "Access denied");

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

// GET /api/records/detail/:id/file — original document stream
const serveFile = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");
    const { allowed } = await canAccessRecord({ record, user: req.user, permission: "view" });
    if (!allowed) return errorResponse(res, 403, "Access denied");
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

// PUT /api/records/:id — owner always; recipient only with usable edit grant
// covering the record's profile. Updates the OWNER's original document
// in place (same record id, same owner) and tracks who edited and when.
const updateRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");

    const { allowed, grant } = await canAccessRecord({ record, user: req.user, permission: "edit" });
    if (!allowed) return errorResponse(res, 403, "Edit permission not granted for this record");

    const b = req.body;
    const fields = ["recordType","doctorName","hospitalName","diagnosis","notes","visitDate","labName","patientName","impression","scanType","bodyPart","findings","admissionDate","dischargeDate","treatmentSummary","dischargeAdvice","conditionAtDischarge","billNumber","totalAmount"];
    fields.forEach(f => { if (b[f] !== undefined) record[f] = b[f]; });
    if (b.medicines  !== undefined) record.medicines  = parseJSON(b.medicines);
    if (b.labTests   !== undefined) record.labTests   = parseJSON(b.labTests);
    if (b.lineItems  !== undefined) record.lineItems  = parseJSON(b.lineItems);

    // Ownership preserved; editor identity + timestamp tracked
    record.lastEditedByUserId = req.user._id;
    record.lastEditedAt = new Date();
    await record.save();

    logAudit({ ownerUserId: record.ownerUserId, actorUserId: req.user._id,
      actorEmail: req.user.email, action: "record_edited", recordId: record._id,
      accessControlId: grant ? grant._id : null, profileId: record.profileId,
      detail: grant ? "edited via shared access" : "edited by owner" });

    const fresh = await MedicalRecord.findById(record._id)
      .populate("uploadedByUserId", "fullName email role")
      .populate("lastEditedByUserId", "fullName email");
    return successResponse(res, 200, "Record updated", { record: fresh });
  } catch (error) { next(error); }
};

// DELETE /api/records/:id — owner or original uploader only (recipients cannot delete)
const deleteRecord = async (req, res, next) => {
  try {
    const record = await MedicalRecord.findById(req.params.id);
    if (!record || record.isDeleted) return errorResponse(res, 404, "Record not found");

    const uid = req.user._id.toString();
    const isOwner    = record.ownerUserId && record.ownerUserId.toString() === uid;
    const isUploader = record.uploadedByUserId && record.uploadedByUserId.toString() === uid;
    if (!isOwner && !isUploader) return errorResponse(res, 403, "Only the record owner or uploader can delete this record");

    record.isDeleted = true;
    await record.save();

    logAudit({ ownerUserId: record.ownerUserId, actorUserId: req.user._id,
      actorEmail: req.user.email, action: "record_edited", recordId: record._id,
      profileId: record.profileId, detail: "record deleted (soft)" });

    return successResponse(res, 200, "Record deleted successfully");
  } catch (error) { next(error); }
};

module.exports = { ocrExtract, uploadRecord, getRecords, getRecord, downloadRecord, serveFile, updateRecord, deleteRecord };
