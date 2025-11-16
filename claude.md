# Claude Code Configuration

## Project Overview
Locked Random Video Player - A kiosk-style Android video player for kids with YouTube download capabilities.

## Key Features
- Random video playback from selected folder
- Screen locking during playback (immersive mode + LockTask)
- YouTube video downloading via yt-dlp
- Video management (add, delete, list videos)
- Volume Up + Volume Down unlock combo

## Tech Stack
- Language: Kotlin
- Min SDK: 26 (Android 8.0)
- Target SDK: 34
- Video Player: AndroidX Media3 (ExoPlayer)
- YouTube Download: youtubedl-android (yt-dlp wrapper)
- Storage: Storage Access Framework (SAF)

## Architecture
- Single Activity with ViewBinding
- SharedPreferences for folder URI persistence
- DocumentFile API for file operations
- Background service for YouTube downloads

## Important Patterns
- Use Storage Access Framework for all file operations
- Handle URI permissions with takePersistableUriPermission
- Always check for null URIs and handle gracefully
- Use immersive mode flags for fullscreen
- Consume volume key events for unlock combo detection

## File Structure
```
app/src/main/
├── java/com/lockedvideoplayer/
│   ├── MainActivity.kt           # Main UI and playback logic
│   ├── VideoManagerActivity.kt   # Video list and management
│   ├── SettingsActivity.kt       # App settings
│   └── YouTubeDownloadService.kt # Background download service
├── res/
│   ├── layout/                   # XML layouts
│   ├── values/                   # Strings, colors, themes
│   └── drawable/                 # Icons and graphics
└── AndroidManifest.xml          # App configuration
```

## Build Commands
```bash
# Debug build
./gradlew assembleDebug

# Release build
./gradlew assembleRelease

# Clean build
./gradlew clean assembleDebug
```

## Testing Notes
- Test on Android 8.0+ devices
- Verify LockTask mode works with screen pinning
- Test YouTube download with various URL formats
- Verify SAF folder permissions persist across app restarts
