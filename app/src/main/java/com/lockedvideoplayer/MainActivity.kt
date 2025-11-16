package com.lockedvideoplayer

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.lockedvideoplayer.databinding.ActivityMainBinding
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: SharedPreferences
    private var player: ExoPlayer? = null

    private var isInPlaybackMode = false
    private var isLocked = false
    private var currentPlaylistSize = 0
    private var failedVideoCount = 0

    // For unlock combo detection (Volume Up + Volume Down)
    private var volumeUpPressedAt: Long = 0
    private var volumeDownPressedAt: Long = 0
    private val COMBO_THRESHOLD_MS = 1000L

    private val handler = Handler(Looper.getMainLooper())
    private var statusFadeRunnable: Runnable? = null

    // Screen state receiver
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    if (isInPlaybackMode && isLocked) {
                        enableImmersiveMode()
                    }
                }
            }
        }
    }

    // Folder picker launcher
    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            // Take persistable permission
            contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            // Save the URI
            prefs.edit().putString(PREF_FOLDER_URI, it.toString()).apply()
            // Update UI
            updateHomeScreenState()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        setupUI()
        registerScreenReceiver()

        // Check if folder is configured
        if (getFolderUri() == null) {
            showSetupScreen()
        } else {
            showHomeScreen()
            updateHomeScreenState()
        }
    }

    private fun setupUI() {
        // Setup screen - choose folder button
        binding.chooseFolderButton.setOnClickListener {
            openFolderPicker()
        }

        // Home screen - play button
        binding.playButton.setOnClickListener {
            startPlayback()
        }

        // Home screen - manage videos button
        binding.manageVideosButton.setOnClickListener {
            startActivity(Intent(this, VideoManagerActivity::class.java))
        }

        // Home screen - settings button
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(screenReceiver, filter)
    }

    private fun openFolderPicker() {
        folderPickerLauncher.launch(null)
    }

    private fun getFolderUri(): Uri? {
        val uriString = prefs.getString(PREF_FOLDER_URI, null)
        return uriString?.let { Uri.parse(it) }
    }

    private fun showSetupScreen() {
        binding.setupScreen.visibility = View.VISIBLE
        binding.homeScreen.visibility = View.GONE
        binding.playbackScreen.visibility = View.GONE
    }

    private fun showHomeScreen() {
        binding.setupScreen.visibility = View.GONE
        binding.homeScreen.visibility = View.VISIBLE
        binding.playbackScreen.visibility = View.GONE
        isInPlaybackMode = false
        isLocked = false

        // Reset volume key tracking
        volumeUpPressedAt = 0
        volumeDownPressedAt = 0
    }

    private fun showPlaybackScreen() {
        binding.setupScreen.visibility = View.GONE
        binding.homeScreen.visibility = View.GONE
        binding.playbackScreen.visibility = View.VISIBLE
        isInPlaybackMode = true
    }

    private fun updateHomeScreenState() {
        val folderUri = getFolderUri() ?: return

        val videos = discoverVideos(folderUri)

        if (videos.isEmpty()) {
            binding.playButton.isEnabled = false
            binding.statusText.visibility = View.VISIBLE
            binding.statusText.text = getString(R.string.no_videos_found) + "\n" + getString(R.string.add_videos_message)
            binding.videoCountText.visibility = View.GONE
        } else {
            binding.playButton.isEnabled = true
            binding.statusText.visibility = View.GONE
            binding.videoCountText.visibility = View.VISIBLE
            binding.videoCountText.text = getString(R.string.video_count, videos.size)
        }
    }

    private fun discoverVideos(folderUri: Uri): List<Uri> {
        val docFile = DocumentFile.fromTreeUri(this, folderUri) ?: return emptyList()
        val videoUris = mutableListOf<Uri>()

        try {
            for (file in docFile.listFiles()) {
                if (file.isFile && file.type?.startsWith("video/") == true) {
                    videoUris.add(file.uri)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return videoUris
    }

    private fun startPlayback() {
        val folderUri = getFolderUri() ?: return

        val videos = discoverVideos(folderUri).toMutableList()
        if (videos.isEmpty()) {
            Toast.makeText(this, R.string.no_videos_found, Toast.LENGTH_SHORT).show()
            return
        }

        // Shuffle the playlist
        videos.shuffle()
        currentPlaylistSize = videos.size
        failedVideoCount = 0

        showPlaybackScreen()
        initializePlayer(videos)
        enterLockedMode()
    }

    private fun initializePlayer(videoUris: List<Uri>) {
        // Release any existing player
        releasePlayer()

        player = ExoPlayer.Builder(this).build().also { exoPlayer ->
            binding.playerView.player = exoPlayer

            // Create media items from URIs
            val mediaItems = videoUris.map { uri ->
                MediaItem.fromUri(uri)
            }

            // Set the playlist
            exoPlayer.setMediaItems(mediaItems)

            // Add listener for playback events
            exoPlayer.addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    updatePlaybackStatus()
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_ENDED -> {
                            // Playlist finished
                            onPlaybackFinished()
                        }
                        Player.STATE_READY -> {
                            updatePlaybackStatus()
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    handlePlaybackError()
                }
            })

            // Start playback
            exoPlayer.prepare()
            exoPlayer.play()

            updatePlaybackStatus()
        }
    }

    private fun updatePlaybackStatus() {
        player?.let { p ->
            val current = p.currentMediaItemIndex + 1
            val total = currentPlaylistSize
            binding.playbackStatusText.text = getString(R.string.playing_video, current, total)

            // Show status briefly then fade
            binding.playbackStatusText.alpha = 1f
            binding.playbackStatusText.visibility = View.VISIBLE

            statusFadeRunnable?.let { handler.removeCallbacks(it) }
            statusFadeRunnable = Runnable {
                binding.playbackStatusText.animate()
                    .alpha(0.3f)
                    .setDuration(500)
                    .start()
            }
            handler.postDelayed(statusFadeRunnable!!, 3000)
        }
    }

    private fun handlePlaybackError() {
        failedVideoCount++

        // Show error message briefly
        binding.errorOverlay.text = getString(R.string.skipping_video)
        binding.errorOverlay.visibility = View.VISIBLE

        handler.postDelayed({
            binding.errorOverlay.visibility = View.GONE

            player?.let { p ->
                if (p.hasNextMediaItem()) {
                    // Skip to next video
                    p.seekToNextMediaItem()
                } else if (failedVideoCount >= currentPlaylistSize) {
                    // All videos failed
                    showAllVideosFailedError()
                } else {
                    // This was the last video
                    onPlaybackFinished()
                }
            }
        }, 2000)
    }

    private fun showAllVideosFailedError() {
        binding.errorOverlay.text = getString(R.string.no_playable_videos)
        binding.errorOverlay.visibility = View.VISIBLE

        handler.postDelayed({
            exitLockedMode()
            showHomeScreen()
            updateHomeScreenState()
        }, 3000)
    }

    private fun onPlaybackFinished() {
        exitLockedMode()
        releasePlayer()
        showHomeScreen()
        updateHomeScreenState()
    }

    private fun enterLockedMode() {
        isLocked = true
        enableImmersiveMode()

        // Keep screen on during playback
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Start lock task mode (screen pinning)
        // This will prompt user for permission on first use if not device owner
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                startLockTask()
            }
        } catch (e: Exception) {
            // Lock task may not be available, continue without it
            e.printStackTrace()
        }
    }

    private fun exitLockedMode() {
        isLocked = false

        // Remove keep screen on flag
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Stop lock task mode
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                if (activityManager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                    stopLockTask()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Exit immersive mode
        exitImmersiveMode()
    }

    private fun enableImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
            )
        }
    }

    private fun exitImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(true)
            window.insetsController?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (isInPlaybackMode && isLocked) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    volumeUpPressedAt = System.currentTimeMillis()
                    checkUnlockCombo()
                    return true // Consume to prevent volume change
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    volumeDownPressedAt = System.currentTimeMillis()
                    checkUnlockCombo()
                    return true // Consume to prevent volume change
                }
                KeyEvent.KEYCODE_BACK -> {
                    // Block back button during locked playback
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun checkUnlockCombo() {
        // Check if both volume keys pressed within threshold
        if (volumeUpPressedAt > 0 && volumeDownPressedAt > 0) {
            val timeDiff = abs(volumeUpPressedAt - volumeDownPressedAt)
            if (timeDiff < COMBO_THRESHOLD_MS) {
                onUnlockComboDetected()
            }
        }
    }

    private fun onUnlockComboDetected() {
        // Reset combo tracking
        volumeUpPressedAt = 0
        volumeDownPressedAt = 0

        // Stop playback and unlock
        player?.stop()
        exitLockedMode()
        releasePlayer()
        showHomeScreen()
        updateHomeScreenState()

        Toast.makeText(this, "Playback stopped", Toast.LENGTH_SHORT).show()
    }

    private fun releasePlayer() {
        player?.let {
            it.stop()
            it.release()
        }
        player = null
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && isInPlaybackMode && isLocked) {
            enableImmersiveMode()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isInPlaybackMode && isLocked) {
            enableImmersiveMode()
            // Resume playback if paused
            player?.play()
        } else if (!isInPlaybackMode && getFolderUri() != null) {
            // Refresh video count when returning from other activities
            updateHomeScreenState()
        }
    }

    override fun onPause() {
        super.onPause()
        // Player will pause automatically when activity is paused
    }

    override fun onStop() {
        super.onStop()
        // If app goes to background during playback, it will be reset
        if (isInPlaybackMode) {
            exitLockedMode()
            releasePlayer()
            isInPlaybackMode = false
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        // Clean up
        statusFadeRunnable?.let { handler.removeCallbacks(it) }
        unregisterReceiver(screenReceiver)
        releasePlayer()
    }

    override fun onBackPressed() {
        if (isInPlaybackMode && isLocked) {
            // Block back button during locked playback
            return
        }
        super.onBackPressed()
    }

    companion object {
        private const val PREFS_NAME = "locked_video_player_prefs"
        private const val PREF_FOLDER_URI = "video_folder_uri"
    }
}
