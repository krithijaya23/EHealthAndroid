const mongoose = require('mongoose');

/**
 * Extended professional profile for doctor-role users.
 * Created when a doctor fills in their professional details.
 * One document per doctor user (1-to-1 with User where role='doctor').
 */
const doctorProfileSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      unique: true,
    },
    specialization: { type: String, trim: true, default: '' },
    hospital:       { type: String, trim: true, default: '' },
    qualification:  { type: String, trim: true, default: '' },
    experience:     { type: Number, default: 0 },  // years
    bio:            { type: String, trim: true, default: '' },
    phone:          { type: String, trim: true, default: '' },
  },
  { timestamps: true }
);

module.exports = mongoose.model('DoctorProfile', doctorProfileSchema);
