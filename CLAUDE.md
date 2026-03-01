<!-- CLAUDE.md — Project Level
     Scope: Applies to ALL work under c:\claude_companion\
     This file is the top-level instruction set for the Claude Companion project. -->

# Claude Companion

## Project Overview

Android voice chat app using Kotlin + Jetpack Compose + Material 3.
WebRTC voice chat via OpenAI Realtime API with function calling support.

- **Package:** `com.claudecompanion.app`
- **Firebase project:** `claude-companion-app`
- **Cloud Functions:** `functions/` (Node 22, TypeScript)
- **Compose BOM:** `2024.01.00`, **Compiler Extension:** `1.5.8`

## Build & Deploy

```bash
# Build
JAVA_HOME="C:\\Program Files\\Android\\Android Studio\\jbr" cmd.exe //c ".\\gradlew.bat assembleDebug"

# Build + install to device
JAVA_HOME="C:\\Program Files\\Android\\Android Studio\\jbr" cmd.exe //c ".\\gradlew.bat installDebug -PandroidSerial=9ARAX0LYQ9"

# Deploy Cloud Functions
cd functions && npx firebase deploy --only functions
```

- **Physical device:** Pixel 3a XL (Android 11), serial `9ARAX0LYQ9`
- **ADB path:** `$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe`
- **Firebase CLI config:** `~/.config/configstore/firebase-tools.json` (not APPDATA)

## Architecture

```
App Launch → MainActivity → ChatScreen
  → ChatViewModel.startChat() → OpenAIRealtimeClient (WebRTC)
  → AI greets: "I'm here."
  → User speaks → AI responds
  → Function calls: send_data (save to Firestore), end_chat (close session)
  → AI says "Discontinuing." → app closes

FCM Push → ChatFCMService → saves instructions → posts notification
  → User taps notification → MainActivity → ChatScreen (with instructions)
```

### Key Files

```
app/src/main/java/com/claudecompanion/app/
  ClaudeCompanionApp.kt          — Application class, notification channels
  MainActivity.kt                — Main activity, navigation
  viewmodel/ChatViewModel.kt     — Chat logic, function call handling, end_chat
  realtime/OpenAIRealtimeClient.kt — WebRTC + DataChannel to OpenAI
  realtime/RealtimeSessionConfig.kt — Session config (voice, tools, instructions)
  realtime/RealtimeEvent.kt      — Client/server event definitions
  ui/screens/ChatScreen.kt       — Chat UI (Compose)
  ui/navigation/AppNavigation.kt — Navigation routes
  fcm/ChatFCMService.kt          — FCM message handler
  fcm/NotificationHelper.kt      — Notification builders
  config/ApiConfig.kt             — API endpoints
functions/src/index.ts            — Cloud Function: sendData (Firestore write)
```

## Known Issues

- **Compose BOM 2024.01.00 + indeterminate progress indicators crash**: `CircularProgressIndicator` and `LinearProgressIndicator` (indeterminate variants) use `keyframes` APIs not in this BOM. Use `AudioWaveformIndicator` or `Text` instead.
- **Node 24 on Windows**: Parses `-e` inline scripts as TypeScript — regex with `\\` breaks. Use script files.
- **Android 12+ foreground service mic restriction**: Services started from background can't access mic. Use full-screen intent notification → Activity instead.
- **Theme.NoDisplay crash**: Activities with `Theme.NoDisplay` MUST call `finish()` in `onCreate()`.
- **Wake word / screen-on / boot receiver**: All removed. Android locks these down too aggressively (mic denied from background services, activity launch restrictions, camera gesture conflicts).

## State System (three-tier)

Three tiers of persistent state, modeled after the Designer system:

1. **`MEMORY.md`** (auto-memory at `~/.claude/projects/c--claude-companion/memory/`) — Claude Code's durable knowledge. Architecture, known issues, user preferences. Updated when stable patterns are confirmed.

2. **`CLAUDE.md`** (this file) — Project-level instructions. Build commands, architecture, key files, known issues. Static reference, updated when the project structure changes.

3. **`sessions/YYYY-MM-DD.md`** — Daily append-only journal. One file per day. Each entry is timestamped with a summary of what was done.

### Session Recovery

On startup:
1. Read `CLAUDE.md` (loaded automatically)
2. Read `MEMORY.md` (loaded automatically)
3. Load today's and yesterday's session logs from `sessions/`
4. Briefly summarize recent work and ask if the user wants to resume or start fresh

### Daily Logs

Session logs are date-stamped files in `sessions/`:
- **One file per day:** `YYYY-MM-DD.md`
- **Append-only:** each significant milestone adds a timestamped entry
- **Entry format:**
  ```
  ## HH:MM — Summary

  Details of what was done.
  ```
- Update the daily log at the end of a session or when significant work is completed

## User Preferences

- Keep responses concise
- Deploy to device after code changes (don't just build)
- No unnecessary features or over-engineering
- Test on physical device (Pixel 3a XL)
