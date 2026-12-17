# AarogyaRekha – Health Pulse
## Android Application

Native Android application for the AarogyaRekha Health Record Manager platform.
Built with Java, Retrofit, MPAndroidChart, and Material Design components.

---

## Prerequisites

- Android Studio Hedgehog (2023.1.1) or newer
- JDK 8 or higher
- Android device or emulator running API 26+
- Your existing backend running (Node.js + Express)

---

## Step 1 — Open the Project

1. Open **Android Studio**
2. Click **Open**
3. Navigate to and select the `AarogyaRekha-Android` folder
4. Click **OK**
5. Wait for Gradle sync to complete (takes 2-5 minutes first time)

---

## Step 2 — Configure Backend URL

Open `app/build.gradle` and find this section:

```gradle
buildConfigField "String", "BASE_URL", '"http://10.0.2.2:5000/api/"'
```

Change the URL based on how you are testing:

| Scenario | URL to use |
|----------|-----------|
| Android Emulator → local backend | `http://10.0.2.2:5000/api/` |
| Physical phone on same WiFi | `http://YOUR_PC_IP:5000/api/` (e.g. `http://192.168.1.5:5000/api/`) |
| Deployed backend on Render | `https://your-app-name.onrender.com/api/` |

To find your PC IP on Windows: open Command Prompt and run `ipconfig`, look for IPv4 Address.

---

## Step 3 — Find your PC IP (for physical device)

```
ipconfig        (Windows)
ifconfig        (Mac / Linux)
```

Use the IPv4 address shown under your WiFi adapter.

---

## Step 4 — Sync and Build

After changing the URL:
1. Click **Sync Now** in the yellow bar at the top
2. Wait for sync to finish
3. Click the green **Run** button (or press `Shift+F10`)
4. Select your emulator or connected device

---

## Step 5 — Run the Backend

The Android app connects to your existing Node.js backend.
Make sure it is running before testing:

```bash
cd C:\Users\joyna\OneDrive\Desktop\EHealth\health-record-manager\backend
npm run dev
```

You should see:
```
✅ MongoDB connected successfully
🚀 Server running on port 5000
```

---

## Project Structure

```
AarogyaRekha-Android/
├── app/
│   ├── build.gradle              ← Change BASE_URL here
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/aarogyarekha/
│   │   │   ├── AarogyaRekhaApp.java       ← Notification channels
│   │   │   ├── ui/
│   │   │   │   ├── SplashActivity.java
│   │   │   │   ├── MainActivity.java      ← Bottom navigation host
│   │   │   │   ├── auth/                  ← Login, Signup, ForgotPassword
│   │   │   │   ├── dashboard/             ← Dashboard fragment
│   │   │   │   ├── records/               ← History, Upload, OCR Review, Detail
│   │   │   │   ├── analytics/             ← Charts + AI Summary
│   │   │   │   ├── profiles/              ← Family profile management
│   │   │   │   ├── settings/              ← Settings + logout
│   │   │   │   └── reminder/              ← Add/view/delete reminders
│   │   │   ├── data/
│   │   │   │   ├── api/                   ← Retrofit ApiClient + ApiService
│   │   │   │   └── model/                 ← All data models (POJO classes)
│   │   │   ├── reminder/                  ← BroadcastReceivers for alarms
│   │   │   └── utils/                     ← SessionManager, FileUtils, ReminderStorage
│   │   └── res/
│   │       ├── layout/                    ← All XML activity/fragment/item layouts
│   │       ├── drawable/                  ← Vector icons + background shapes
│   │       ├── navigation/nav_graph.xml   ← Bottom nav fragment routing
│   │       ├── menu/bottom_nav_menu.xml   ← Bottom navigation items
│   │       ├── values/                    ← Colors, strings, themes, dimens
│   │       └── xml/file_paths.xml         ← FileProvider paths
├── build.gradle                  ← Root build file
├── settings.gradle               ← Project settings
└── README.md                     ← This file
```

---

## Features Implemented

| Feature | Status |
|---------|--------|
| Login / Signup | Done |
| Forgot Password (OTP) | Done |
| Dashboard with stats | Done |
| Upload medical document | Done |
| AI + OCR extraction | Done (calls your backend) |
| Human-in-loop review | Done (OcrReviewActivity) |
| Medical history feed | Done |
| Record detail view | Done |
| Health analytics charts | Done (Line, Pie, Bar) |
| AI health summary | Done |
| Family profile management | Done |
| Settings + change password | Done |
| Medicine reminders | Done (AlarmManager) |
| Appointment reminders | Done |
| Notifications | Done |
| Session management | Done (SharedPreferences) |

---

## Common Issues

**Gradle sync fails — cannot find dependency**
- Go to File → Settings → Build → Gradle
- Make sure Gradle JDK is set to Java 8 or 11
- Click Sync Project with Gradle Files

**App crashes on start**
- Check that backend is running
- Verify BASE_URL in build.gradle is correct
- Check Logcat for the exact error

**Cannot connect to backend from emulator**
- Use `http://10.0.2.2:5000/api/` NOT `http://localhost:5000/api/`
- 10.0.2.2 is the emulator's alias for your PC's localhost

**Cannot connect from physical device**
- Both phone and PC must be on the same WiFi network
- Use your PC's local IP (from ipconfig), not localhost
- Make sure Windows Firewall allows port 5000

**OCR extraction not working**
- Backend must be running with Tesseract or Google Vision configured
- Check that the backend .env has correct GOOGLE_APPLICATION_CREDENTIALS path

---

## Backend Configuration Reference

The app uses these API endpoints from your existing backend:

```
POST   /api/auth/signup
POST   /api/auth/login
GET    /api/auth/me
POST   /api/auth/forgot-password
POST   /api/auth/verify-otp
POST   /api/auth/reset-password
GET    /api/profiles
POST   /api/profiles
GET    /api/records/:profileId
GET    /api/records/detail/:id
POST   /api/records/ocr-extract
POST   /api/records/upload
DELETE /api/records/:id
GET    /api/analytics/:profileId
GET    /api/analytics/dashboard
GET    /api/summary/:profileId
GET    /api/access/granted
GET    /api/access/shared-with-me
POST   /api/access/share
DELETE /api/access/revoke/:id
```

No backend changes are needed. The Android app is fully compatible
with your existing Node.js + Express + MongoDB backend.

---

## How to ZIP and share

To create a ZIP of this project:
1. Open File Explorer
2. Navigate to `C:\Users\joyna\OneDrive\Desktop\EHealth\`
3. Right-click on `AarogyaRekha-Android` folder
4. Select **Send to** → **Compressed (zipped) folder**
5. The ZIP is ready to share or import into another Android Studio

What to EXCLUDE from ZIP (already in .gitignore):
- `app/build/` folder
- `.gradle/` folder
- `local.properties` file

---

Built with love for AarogyaRekha – Health Pulse
