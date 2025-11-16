# Locked Random Video Player for Android

A kiosk-style video player for Android that plays videos from a selected folder in random order with screen locking to prevent accidental exits. Perfect for kids or distraction-free viewing.

## Features

- **One-tap playback**: Press play to start watching all videos from your selected folder
- **Random shuffle**: Videos play in a different random order each session
- **Screen locking**: Full-screen immersive mode with locked navigation
- **Secret unlock combo**: Press Volume Up + Volume Down together to stop and unlock
- **Auto-discovery**: Automatically finds all video files in the selected folder
- **Error handling**: Gracefully skips corrupted or unplayable videos
- **Offline**: Works completely offline, no internet required

## Requirements

- Android 7.0 (API 24) or higher
- Storage access permission (for video folder)

## Building the APK

### Option 1: Using Android Studio (Easiest)

1. **Install Android Studio**
   - Download from: https://developer.android.com/studio
   - Follow the installation wizard (it will install all required SDKs)

2. **Open the project**
   - Launch Android Studio
   - Click "Open" and select this project folder
   - Wait for Gradle sync to complete (may take a few minutes first time)

3. **Generate the APK**
   - Go to **Build** → **Build Bundle(s) / APK(s)** → **Build APK(s)**
   - Wait for the build to complete
   - Click "locate" in the notification to find your APK
   - APK location: `app/build/outputs/apk/debug/app-debug.apk`

### Option 2: Using Command Line (No Android Studio)

1. **Install Java JDK 17**
   ```bash
   # Ubuntu/Debian
   sudo apt install openjdk-17-jdk

   # macOS (using Homebrew)
   brew install openjdk@17

   # Windows: Download from https://adoptium.net/
   ```

2. **Install Android SDK Command Line Tools**
   - Download from: https://developer.android.com/studio#command-line-tools-only
   - Extract to a folder (e.g., `~/android-sdk/cmdline-tools/latest/`)
   - Set environment variables:
   ```bash
   export ANDROID_HOME=~/android-sdk
   export PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin
   export PATH=$PATH:$ANDROID_HOME/platform-tools
   ```

3. **Install required SDK components**
   ```bash
   sdkmanager "platforms;android-34" "build-tools;34.0.0"
   ```

4. **Create local.properties**
   ```bash
   echo "sdk.dir=$ANDROID_HOME" > local.properties
   ```

5. **Generate Gradle Wrapper** (if not present)
   ```bash
   # If you have Gradle installed
   gradle wrapper

   # Or download gradle-wrapper.jar manually
   mkdir -p gradle/wrapper
   curl -o gradle/wrapper/gradle-wrapper.jar \
     https://services.gradle.org/distributions/gradle-8.2-bin.zip
   ```

6. **Build the APK**
   ```bash
   ./gradlew assembleDebug
   ```

   APK will be at: `app/build/outputs/apk/debug/app-debug.apk`

### Option 3: Using Docker (Minimal Local Setup)

```bash
docker run --rm -v "$PWD":/project -w /project \
  mingc/android-build-box:latest \
  bash -c "./gradlew assembleDebug"
```

### Option 4: Online Build Services

- **GitHub Actions**: Push to GitHub and set up a workflow
- **Bitrise**: Free tier available for mobile CI/CD
- **AppCenter**: Microsoft's mobile DevOps

## Installing the APK

1. **Enable installation from unknown sources** on your device:
   - Go to Settings → Security
   - Enable "Unknown sources" or "Install unknown apps"

2. **Transfer the APK** to your device:
   - USB cable
   - Email to yourself
   - Cloud storage (Google Drive, Dropbox)
   - Direct download

3. **Install**:
   - Open the APK file on your device
   - Tap "Install"

## Usage

### First Launch (Admin Setup)

1. Open the app
2. Tap "Choose Video Folder"
3. Navigate to and select a folder containing your video files
4. The app will save this folder selection

### Playing Videos (Viewer)

1. Open the app
2. Tap the large **Play** button
3. Videos will play in random order in fullscreen
4. Screen is locked - no accidental exits

### Stopping Playback (Admin)

- **Secret Combo**: Press **Volume Up + Volume Down** together
- This will stop playback and return to the home screen

### Changing Video Folder (Admin)

1. From the home screen, tap the small ⚙️ settings icon
2. Select a new folder
3. The app will use this folder for future sessions

## Technical Notes

### Lock Task Mode (Screen Pinning)

The app uses Android's LockTask mode for maximum security. On first use:
- Android will ask permission to pin the app
- Accept to enable proper screen locking
- Volume Up + Down combo will unlock

For enterprise/kiosk deployments, the app can be whitelisted as a Device Owner for automatic lock task permission.

### Supported Video Formats

Any format supported by Android's MediaCodec:
- MP4 (H.264, H.265)
- MKV
- WebM
- 3GP
- And more...

### Power Button Behavior

- Power button will turn screen off/on
- Playback continues when screen wakes up
- Screen remains locked after wake

## Project Structure

```
app/
├── src/main/
│   ├── java/com/lockedvideoplayer/
│   │   └── MainActivity.kt          # Main application logic
│   ├── res/
│   │   ├── layout/
│   │   │   └── activity_main.xml    # UI layouts
│   │   ├── drawable/                # Icons and graphics
│   │   └── values/                  # Strings, colors, themes
│   └── AndroidManifest.xml          # App configuration
├── build.gradle.kts                 # App build configuration
└── proguard-rules.pro              # ProGuard rules
```

## Key Dependencies

- **AndroidX Media3 (ExoPlayer)**: Robust video playback
- **AndroidX DocumentFile**: Storage Access Framework support
- **Material Design 3**: Modern UI components

## Troubleshooting

### "No videos found" message
- Ensure videos are in the selected folder (not subfolders)
- Check that files are actual video files (MP4, MKV, etc.)
- Try selecting the folder again

### Unlock combo not working
- Press both Volume Up and Volume Down within 1 second
- Make sure to press them firmly
- Try pressing them almost simultaneously

### App crashes on startup
- Ensure Android 7.0+ is installed
- Clear app data and try again
- Reinstall the APK

### Videos won't play
- Check that the video file isn't corrupted
- Try playing the video in another app first
- Ensure storage permission is granted

## Contributing

Feel free to submit issues and pull requests for:
- Bug fixes
- Feature improvements
- Documentation updates

## License

This project is provided as-is for educational and personal use.

## Acknowledgments

- Built with AndroidX Media3 (ExoPlayer)
- Material Design components by Google
- Inspired by kiosk and digital signage applications
