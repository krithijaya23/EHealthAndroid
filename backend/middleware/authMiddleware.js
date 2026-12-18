const jwt  = require("jsonwebtoken");
const User = require("../models/User");
const { errorResponse } = require("../utils/apiResponse");

// ── protect ───────────────────────────────────────────────────────────────────
// Verifies the JWT and loads the full user document onto req.user.
// Every protected route must start with this middleware.
const protect = async (req, res, next) => {
  let token;
  if (req.headers.authorization && req.headers.authorization.startsWith("Bearer")) {
    token = req.headers.authorization.split(" ")[1];
  }
  if (!token) {
    return res.status(401).json({ success: false, message: "Not authorized, no token" });
  }
  try {
    const decoded = jwt.verify(token, process.env.JWT_SECRET);
    const user = await User.findById(decoded.id).select("-password");
    if (!user) {
      return res.status(401).json({ success: false, message: "User not found" });
    }
    if (!user.isActive) {
      return res.status(401).json({ success: false, message: "Account is deactivated" });
    }
    req.user = user;
    next();
  } catch (error) {
    return res.status(401).json({ success: false, message: "Not authorized, token failed" });
  }
};

// ── authorize ─────────────────────────────────────────────────────────────────
// Generic role-gate. Only checks req.user.role.
// Use requirePatient / requireVerifiedDoctor for more specific guards.
const authorize = (...roles) => {
  return (req, res, next) => {
    if (!roles.includes(req.user.role)) {
      return res.status(403).json({
        success: false,
        message: `Role '${req.user.role}' is not authorized to access this route`,
      });
    }
    next();
  };
};

// ── requirePatient ────────────────────────────────────────────────────────────
// Allows ONLY patients. Blocks doctors (verified or not) from write operations
// such as upload, edit, delete, and profile management.
// Family-member grants go through grant-level checks in permissions.js, not here.
const requirePatient = (req, res, next) => {
  if (req.user.role !== "patient") {
    return errorResponse(res, 403,
      "Only patients can perform this action. Doctors have read-only access.");
  }
  next();
};

// ── requireVerifiedDoctor ─────────────────────────────────────────────────────
// Allows ONLY verified doctors. Blocks patients and pending doctors.
// Used for doctor-specific read routes that require a valid grant check
// in the controller (this middleware alone does NOT check grants).
const requireVerifiedDoctor = (req, res, next) => {
  if (req.user.role !== "doctor") {
    return errorResponse(res, 403, "Only doctors can access this route.");
  }
  if (req.user.isPendingDoctor()) {
    return errorResponse(res, 403,
      "Your doctor account is pending verification. Contact admin to get verified.");
  }
  next();
};

// ── blockPendingDoctors ───────────────────────────────────────────────────────
// Applied to ALL routes that access patient data (records, profiles, analytics,
// summaries). Prevents pending doctors from using their token to reach any
// protected patient-data endpoint, regardless of other checks.
const blockPendingDoctors = (req, res, next) => {
  if (req.user.isPendingDoctor()) {
    return errorResponse(res, 403,
      "Your doctor account is pending verification. You cannot access patient data until verified.");
  }
  next();
};

module.exports = { protect, authorize, requirePatient, requireVerifiedDoctor, blockPendingDoctors };
