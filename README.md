# J.A.R.V.I.S. — Samsung Galaxy S25 Ultra AI Assistant

A futuristic holographic J.A.R.V.I.S.-style AI assistant built specifically for the **Samsung Galaxy S25 Ultra**, featuring two ways to run:

1. **Native Android App (`android-app/`)** — Kotlin + Jetpack Compose + Android 13+ AGSL GPU Plasma Shader + Voice STT/TTS + Camera Vision + 21 real Android device control tools (apps, flashlight, alarms, timers, contacts, calls, WhatsApp, SMS, email, calendar, Maps navigation, media playback, volume, clipboard, live web search, persistent memory, and Accessibility system actions like Screenshot, Lock Screen, Home, Back, Notifications).
2. **Instant Web / PWA HUD (`web-pwa/index.html`)** — Zero-build animated holographic HUD you can open right now in Chrome or Samsung Internet and install via **Add to Home screen**.

---

## Holographic Animations Included
- **Cinematic Boot Sequence**: Spinning calibration rings, progress counter, and system link checks.
- **AGSL GPU Plasma Shader** (`Android 13+` / S25 Ultra): Real-time audio-reactive plasma waves and scanlines.
- **64-Band Radial Audio Spectrum**: Reacts live to your microphone voice input and J.A.R.V.I.S. speech output.
- **Counter-Rotating Segmented Rings, Hexagonal Lattice & 140-Particle Swarm** with orbiting satellite nodes and tap shockwaves.
- **Live Waveform Equalizer** and animated message cards.

---

## Option 1: Build APK for Your Samsung Galaxy S25 Ultra

### A) Using Android Studio (Mac / Windows)
1. Open the folder `android-app/` in **Android Studio**.
2. Wait for Gradle sync to finish.
3. Connect your **Samsung Galaxy S25 Ultra** via USB (with **USB Debugging** enabled) and click **Run**, or choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

### B) Automatic Cloud APK Build (No Android Studio Needed)
1. Push the `jarvis-s25-ultra` folder to a GitHub repository.
2. Open the **Actions** tab on GitHub and run **Build J.A.R.V.I.S. S25 Ultra APK** (defined in `.github/workflows/build-apk.yml`).
3. Download `Jarvis-S25-Ultra-Debug-APK` from the workflow artifacts and install `app-debug.apk` on your S25 Ultra.

---

## Option 2: Try the Web HUD Immediately
Run a quick local server or open `web-pwa/index.html` in a browser:
```bash
cd web-pwa && python3 -m http.server 8080
```
Then open `http://localhost:8080` (or access it from your S25 Ultra on the same Wi-Fi).

---

## Configuring AI Intelligence (Gemini / OpenAI / OpenRouter / Ollama)
1. Tap the **Settings / CONFIG** button in the top-right corner of the HUD.
2. Choose your provider:
   - **Google Gemini** (`gemini-2.5-flash` — recommended, supports fast Q&A, tool calling, and camera vision)
   - **OpenAI** (`gpt-4o-mini` or `gpt-4o`)
   - **OpenRouter** (access Claude, DeepSeek, Llama, etc.)
   - **Ollama** (local AI server over LAN or Termux)
3. Paste your API key and tap **SAVE**.
4. In the Android app Settings, you can also enable **Device Control Accessibility** (for Screenshot/Lock Screen/Navigation) and set J.A.R.V.I.S. as your **Default Digital Assistant**.
