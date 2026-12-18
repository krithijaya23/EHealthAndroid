const mongoose = require('mongoose');

/**
 * Records that a patient has explicitly added a doctor to their list.
 * This is separate from an AccessControl grant:
 *   - A patient may ADD a doctor (this document) without yet granting record access.
 *   - A patient may GRANT access to a family member who is not in this collection.
 * Both are needed: this collection drives the "My Doctors" list;
 * AccessControl drives what that doctor can actually see.
 */
const doctorPatientSchema = new mongoose.Schema(
  {
    patientUserId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
    },
    doctorUserId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
    },
    // Snapshot of the doctor's details at the time of adding —
    // avoids a second DB round-trip on every list load.
    doctorEmail:        { type: String, lowercase: true, trim: true },
    doctorName:         { type: String, default: '' },
    doctorSpecialization: { type: String, default: '' },
    doctorHospital:     { type: String, default: '' },
    // Status of the relationship
    status: {
      type: String,
      enum: ['active', 'removed'],
      default: 'active',
    },
    addedAt: { type: Date, default: Date.now },
  },
  { timestamps: true }
);

// A patient cannot add the same doctor twice
doctorPatientSchema.index({ patientUserId: 1, doctorUserId: 1 }, { unique: true });

module.exports = mongoose.model('DoctorPatientRelationship', doctorPatientSchema);
