# AI Assistant – Image Generator

A production-ready native **Android (Kotlin + Jetpack Compose)** image generation and editing studio powered by the official **OpenAI Images API**, paired with a deployable **Node.js + Express + MongoDB** backend for secure API key isolation and server-enforced rate limiting.

## Features
- **Text-to-Image & Image-to-Image Generation**: Create artwork from text prompts or upload reference photos (JPG, JPEG, PNG, WEBP) via the Android Photo Picker, Files, or Camera with automatic EXIF orientation normalization.
- **Multi-Step Image Editing**: Continue editing previously generated or uploaded images with iterative prompt history.
- **11 Curated Image Styles**: Realistic, Cinematic, Anime, 3D Art, Digital Art, Fantasy, Portrait, Pro Photo, Vintage, Cartoon, and Custom Style—appending style instructions without overwriting your prompt.
- **Generation Controls**: Aspect ratios (`1:1`, `3:4`, `4:3`, `9:16`, `16:9`), Quality (`Low`, `Medium`, `High`), and Image Count (`1–4`, dynamically capped by remaining quota).
- **Strict 7-Images-per-20-Minute Quota & Cooldown**:
  - Maximum 7 successfully generated/edited images per 20-minute window.
  - Failed API requests and image uploads never consume quota.
  - Multiple images in one request count individually.
  - Automatically unlocks and resets to `7/7` once the 20-minute server-timestamped cooldown expires.
- **Local Image History & Export**: Room-backed private device history, fullscreen pinch-to-zoom preview, Save to Device Gallery (`Pictures/AI Assistant`), Share sheet, and Copy Prompt.

---

## Security & Architecture
- **Production Backend Mode (Recommended for APK Distribution)**:
  - The Android app connects over HTTPS (`BACKEND_BASE_URL`) to the included `server/` Express + MongoDB backend.
  - `OPENAI_API_KEY` stays strictly on the server and is **never** packaged inside the APK or committed to GitHub.
- **Prototype Direct Mode (AI Studio Testing)**:
  - Configure `OPENAI_API_KEY` in the **AI Studio Secrets panel** (injected via `.env` / `BuildConfig` at build time) when testing locally before deploying the backend.

---

## Backend Setup (`server/`)
1. Navigate to `server/` and install dependencies:
   ```bash
   cd server
   npm install
   ```
2. Create `server/.env` from `server/.env.example`:
   ```env
   OPENAI_API_KEY=your_openai_api_key_here
   OPENAI_IMAGE_MODEL=gpt-image-2.6-flare
   OPENAI_EDIT_MODEL=gpt-image-2.6-sunburst
   MONGODB_URI=mongodb+srv://...
   PORT=3000
   APP_ORIGIN=https://your-app-origin.example.com
   TOKEN_SECRET=replace_with_long_random_secret_at_least_32_chars
   ```
3. Start the server:
   ```bash
   npm start
   ```

### Backend API Endpoints
- `GET /api/health` — Returns backend health, OpenAI key readiness, and configured models.
- `GET /api/image/limit` — Issues/verifies the signed installation token and returns `{ limit, used, remaining, isCooldownActive, cooldownSeconds, cooldownUntil }`.
- `POST /api/image/generate` — Validates prompt & settings, reserves quota atomically in MongoDB (`image_generation_limits`), calls `client.images.generate()`, refunds unused/failed slots, and returns generated images + updated quota.
- `POST /api/image/edit` — Accepts `multipart/form-data` (`images` + parameters), validates MIME/size, reserves quota atomically, calls `client.images.edit()`, and returns edited images + updated quota.

### Rate Limit Identity Note
For frictionless anonymous access, the backend pairs a persistent installation identifier (`X-Install-Id`) with a server-issued HMAC-signed JWT (`X-Session-Token`) so page reloads, local storage clears, or device clock changes cannot reset server-side usage. Note that anonymous device-based limits cannot guarantee perfect enforcement if a user uninstalls the app or deliberately switches devices; add user authentication if stricter per-account enforcement is required.

---

## GitHub Actions APK Build
1. Push this repository to GitHub (`.env` and `server/.env` are gitignored).
2. In your GitHub repository **Settings → Variables → Actions**, optionally set `BACKEND_BASE_URL` to your deployed HTTPS backend URL (e.g. `https://your-backend.onrender.com`).
3. Go to **Actions → Android APK Build → Run workflow** (`workflow_dispatch`) or push to `main`.
4. Download the compiled `ai-assistant-image-generator-debug-apk` artifact directly from the workflow run summary.

---

## Troubleshooting
- **Model Unavailable Error**: If `gpt-image-2.6-flare` or `gpt-image-2.6-sunburst` is not enabled on your OpenAI account, open the **Settings** tab inside the app (or update `OPENAI_IMAGE_MODEL` / `OPENAI_EDIT_MODEL` on the backend) to select a supported model such as `gpt-image-1` or `dall-e-3`.
- **Cooldown Active**: When `0/7` is reached, generation, editing, and regeneration lock automatically for 20 minutes and unlock as soon as the countdown reaches `00:00`.
