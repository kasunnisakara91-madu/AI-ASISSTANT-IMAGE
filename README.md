# CHAT LANKA

A modern, dark-blue WhatsApp-inspired **Android messaging application** built with **Kotlin & Jetpack Compose**, paired with a complete **Node.js + Express + MongoDB Atlas + Socket.IO + WebRTC** backend.

## Features

- **Modern Dark Blue Design**: Dark navy background (`#07101E`), vibrant blue accents (`#2563EB` / `#38BDF8`), gradient rounded chat bubbles, custom CHAT LANKA brand logo & adaptive launcher icon, animated splash screen, and optional Light/Dark theme switch.
- **Username & Password Authentication**:
  - Instant registration with **Username**, **Password**, **Confirm Password**, **WhatsApp Phone Number**, and **Profile Name** (no OTP, SMS, email verification, or Google login required).
  - Secure `bcryptjs` password hashing and JWT sessions stored persistently on device with remember-login, change-password, and logout.
- **WhatsApp Number Contact System**:
  - Search CHAT LANKA users by WhatsApp phone number or `@username` (used as contact identifiers inside CHAT LANKA).
  - Add/remove contacts, view live online status and last seen (respecting privacy controls), open user profiles, and start 1-on-1 conversations.
- **Real-Time Messaging**:
  - Instant Socket.IO messaging with local Room offline caching.
  - Share text, photos (Gallery / Camera), videos (with Media3 ExoPlayer), documents, and recorded voice notes.
  - Replies, emoji reactions, message editing, delete for me / delete for everyone, delivery & read ticks, typing indicators, and global/in-chat message search.
- **Groups & 24h Status Updates**:
  - Create group chats with custom group pictures, descriptions, member management, and group administrator promotions/demotions.
  - Post 24-hour text statuses (custom color palette) and photo statuses with viewer count tracking.
- **WebRTC Voice & Video Calls**:
  - Real-time peer-to-peer WebRTC calling (`stream-webrtc-android` + Socket.IO signaling + STUN) with mute, speakerphone, camera toggle, camera switching, and persistent call logs.
- **Notifications, Privacy & Security**:
  - Real-time message and incoming call notifications with configurable channel toggles.
  - Last Seen & Profile Photo visibility controls, Read Receipts toggle, and User Blocking.

---

## Backend Setup (`server/`) with MongoDB Atlas

### 1. Create a Free MongoDB Atlas Cluster
1. Sign in at [MongoDB Atlas](https://www.mongodb.com/atlas) and create a free shared cluster.
2. Under **Database Access**, create a database user with read/write permissions.
3. Under **Network Access**, allow access from your backend host IP (or `0.0.0.0/0` for cloud hosts such as Render/Railway).
4. Copy the **Connection String** (`mongodb+srv://<user>:<password>@cluster0...`).

### 2. Run on Localhost (Windows / Mac / Linux)
You can run the backend locally on your computer with either **local MongoDB** (`mongodb://127.0.0.1:27017/chat_lanka`) or a free **MongoDB Atlas** URI:
- **Windows:** Double-click `server/start-local.bat` (or run `cd server && npm install && npm run local`).
- **Mac / Linux:** Run `chmod +x server/start-local.sh && ./server/start-local.sh` (or `cd server && npm install && npm run local`).

On first launch, `npm run local` automatically creates `server/.env` with a secure `JWT_SECRET` and prints the exact URLs to enter in the app:
- **Android Emulator:** `http://10.0.2.2:3000` (quick **Emulator** preset button inside the app)
- **Physical Phone on same Wi-Fi:** `http://<Your-PC-LAN-IP>:3000` (printed in the terminal on startup)
- **Physical Phone over USB Cable:** Run `adb reverse tcp:3000 tcp:3000` and tap **USB ADB** (`http://localhost:3000`) inside the app

### 3. Deploy to Cloud (`server/`)
1. Install dependencies:
   ```bash
   cd server
   npm install
   ```
2. Create `server/.env` from `server/.env.example`:
   ```env
   PORT=3000
   MONGODB_URI=mongodb+srv://username:password@cluster0.mongodb.net/chat_lanka?retryWrites=true&w=majority
   JWT_SECRET=replace_with_a_long_random_secret_at_least_32_characters
   APP_ORIGIN=*
   MAX_UPLOAD_MB=25
   ```
3. Start the server:
   ```bash
   npm start
   ```
4. Verify health:
   - `GET http://localhost:3000/api/health` should return `{ "ok": true, "database": "connected" }`.

Deploy the `server/` directory to **Render**, **Railway**, **Fly.io**, or a VPS supporting WebSockets (Socket.IO) and HTTPS.

> **Security Note:** MongoDB credentials (`MONGODB_URI`) and `JWT_SECRET` belong **only** in `server/.env` on your server—never put them in `.env` at the repo root or in Android source code.

---

## Android Configuration (`CHAT_LANKA_API_URL`)

You can point the Android app to your backend in **two ways**:
1. **In-App Runtime Configuration (No Rebuild Needed)**:
   - Tap the **Server URL** chip on the **Login** or **Register** screen (or **Settings → Backend Server (CHAT_LANKA_API_URL)**), enter your deployed URL (e.g. `https://chat-lanka-api.onrender.com` or `http://10.0.2.2:3000` for Android Emulator), tap **Test Connection**, and **Save**.
2. **Build-Time Configuration**:
   - In root `.env` (gitignored) or GitHub repository variables, set `CHAT_LANKA_API_URL=https://your-backend-url.example.com` (or `BACKEND_BASE_URL`).

---

## GitHub Actions APK Build

The existing `.github/workflows/android-build.yml` workflow is preserved intact:
1. Push your changes to GitHub.
2. Go to **Actions → Android APK Build → Run workflow** (or push to `main`).
3. Download the compiled debug APK artifact from the GitHub Actions run summary.

---

## Troubleshooting

- **Cannot reach backend from Android Emulator**: Use `http://10.0.2.2:3000` when running `server/` locally on your computer.
- **Cannot reach backend from a physical Android phone**: Deploy `server/` to an HTTPS host (Render/Railway/ngrok) or use your machine's LAN IP (`http://192.168.x.x:3000`).
- **Voice or Video calls have no audio/video**: Grant Microphone and Camera permissions when prompted by CHAT LANKA. Both devices must be able to reach STUN servers (`stun.l.google.com:19302`) or be on compatible networks.
