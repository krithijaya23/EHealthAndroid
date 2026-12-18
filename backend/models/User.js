const mongoose = require('mongoose');
const bcrypt   = require('bcryptjs');

const userSchema = new mongoose.Schema(
  {
    fullName: {
      type: String,
      required: [true, 'Full name is required'],
      trim: true,
      maxlength: [100, 'Name cannot exceed 100 characters'],
    },
    email: {
      type: String,
      required: [true, 'Email is required'],
      unique: true,
      lowercase: true,
      trim: true,
      match: [/^\S+@\S+\.\S+$/, 'Please enter a valid email'],
    },
    password: {
      type: String,
      minlength: [6, 'Password must be at least 6 characters'],
      select: false,
    },
    role: {
      type: String,
      enum: ['patient', 'doctor'],
      default: 'patient',
    },

    // ── Doctor verification ────────────────────────────────────────────────
    // Set EXPLICITLY in the signup controller — no schema default is used so
    // we never accidentally auto-verify a doctor.
    // Patients  → 'verified' (set in controller)
    // Doctors   → 'pending'  (set in controller; admin promotes to 'verified')
    // Existing accounts without this field → treated as 'pending' by helpers below
    verificationStatus: {
      type: String,
      enum: ['pending', 'verified'],
    },

    profilePhoto: { type: String, default: null },
    googleId:     { type: String, default: null },
    authProvider: {
      type: String,
      enum: ['local', 'google'],
      default: 'local',
    },
    isActive:  { type: Boolean, default: true },
    lastLogin: { type: Date,    default: null },
  },
  { timestamps: true }
);

// ── Password hashing ───────────────────────────────────────────────────────
userSchema.pre('save', async function (next) {
  if (!this.isModified('password') || !this.password) return next();
  const salt = await bcrypt.genSalt(12);
  this.password = await bcrypt.hash(this.password, salt);
  next();
});

userSchema.methods.comparePassword = async function (enteredPassword) {
  if (!this.password) return false;
  return await bcrypt.compare(enteredPassword, this.password);
};

// ── Verification helpers ───────────────────────────────────────────────────
// Undefined verificationStatus → treated as 'pending' for doctors.
// This handles existing doctor accounts created before the field existed.

/** Returns true when this is a doctor who has been verified by admin. */
userSchema.methods.isVerifiedDoctor = function () {
  return this.role === 'doctor' && this.verificationStatus === 'verified';
};

/** Returns true when this is a doctor awaiting verification (or missing status). */
userSchema.methods.isPendingDoctor = function () {
  return this.role === 'doctor' && this.verificationStatus !== 'verified';
};

module.exports = mongoose.model('User', userSchema);
