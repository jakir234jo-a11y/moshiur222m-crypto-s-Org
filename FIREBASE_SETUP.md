# MS Messenger — Firebase & Deployment Guide

## Already Provisioned Automatically
- **Firebase Project**: `m-app-store-5dea4`
- **Cloud Firestore (Enterprise Named Database)**: `ai-studio-android-msmessen-a7abc6f8-bf80-4515-9777-a4727ff466b2`
- **Firebase Authentication**: Google Sign-In via Jetpack Credential Manager (`app/google-services.json` + SHA-1/SHA-256 registered)
- **Hardened Firestore Security Rules**: `firestore.rules` (verified against local emulator via `firestore.test.js` and deployed)

## Manual Firebase Console Setup (Optional Full-Scale Features)

### 1. Enable Firebase Storage (for >400 KB HD Media & Long Videos)
1. Open the [Firebase Console](https://console.firebase.google.com/project/m-app-store-5dea4/storage).
2. Click **Get Started** to initialize your default Storage bucket (`m-app-store-5dea4.firebasestorage.app`).
3. Deploy the included security rules:
   ```bash
   firebase deploy --only storage --project m-app-store-5dea4
   ```
4. While Firebase Storage is disabled, the Android app automatically compresses images and small voice notes into Firestore-safe payloads so messaging works out of the box.

### 2. Enable Firebase Cloud Messaging (FCM) & Cloud Functions
1. Upgrade the project to the **Blaze** plan in Firebase Console if you wish to deploy Cloud Functions (`functions/index.ts`).
2. Install dependencies and deploy functions:
   ```bash
   cd functions && npm install && npm run deploy
   ```
3. The Android client automatically registers its FCM token into `/users/{uid}.fcmToken` and handles push notifications in `MsMessagingService`.

### 3. Optional WebRTC TURN Server Configuration
- MS Messenger uses `stun:stun.l.google.com:19302` by default for peer-to-peer NAT traversal.
- For symmetric-NAT / strict cellular networks, open **Settings → Storage & Data → WebRTC STUN / TURN Server** inside the app and enter your TURN URL (e.g., `turn:your-turn-host:3478`), username, and credential.

### 4. Optional Email/Password or Phone Number Authentication (Manual Console Setup)
AI Studio provisions **Google Sign-In** (`GetSignInWithGoogleOption`) automatically. If you want to enable direct **Email/Password** or **Phone Number** sign-in methods for your project:
1. Open [Firebase Authentication Providers](https://console.firebase.google.com/project/m-app-store-5dea4/authentication/providers).
2. Click **Add new provider** and enable **Email/Password** and/or **Phone** (note: Phone SMS verification requires billing/test phone numbers configured in Firebase Console).
3. Download the updated `google-services.json` if prompted and replace `app/google-services.json` before wiring custom Email/Phone auth flows outside AI Studio's default Google Sign-In constraint.

### 5. Local Emulator & Build Verification
```bash
# Run Firestore security rules unit tests
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js

# Compile Android Debug APK
gradle :app:assembleDebug
```
