package com.lockedvideoplayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lockedvideoplayer.databinding.ActivityVideoManagerBinding
import com.lockedvideoplayer.databinding.ItemVideoBinding

class VideoManagerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVideoManagerBinding
    private lateinit var videoAdapter: VideoAdapter
    private val videos = mutableListOf<VideoItem>()

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                YouTubeDownloadService.ACTION_DOWNLOAD_PROGRESS -> {
                    val progress = intent.getIntExtra(YouTubeDownloadService.EXTRA_PROGRESS, 0)
                    val status = intent.getStringExtra(YouTubeDownloadService.EXTRA_STATUS) ?: ""
                    updateDownloadProgress(progress, status)
                }
                YouTubeDownloadService.ACTION_DOWNLOAD_COMPLETE -> {
                    onDownloadComplete()
                }
                YouTubeDownloadService.ACTION_DOWNLOAD_ERROR -> {
                    val error = intent.getStringExtra(YouTubeDownloadService.EXTRA_ERROR) ?: getString(R.string.download_failed)
                    onDownloadError(error)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVideoManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        registerDownloadReceiver()
        loadVideos()
    }

    private fun setupUI() {
        binding.backButton.setOnClickListener {
            finish()
        }

        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.downloadButton.setOnClickListener {
            startYouTubeDownload()
        }

        // Setup RecyclerView
        videoAdapter = VideoAdapter(videos) { videoItem ->
            confirmDeleteVideo(videoItem)
        }
        binding.videoRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@VideoManagerActivity)
            adapter = videoAdapter
        }
    }

    private fun registerDownloadReceiver() {
        val filter = IntentFilter().apply {
            addAction(YouTubeDownloadService.ACTION_DOWNLOAD_PROGRESS)
            addAction(YouTubeDownloadService.ACTION_DOWNLOAD_COMPLETE)
            addAction(YouTubeDownloadService.ACTION_DOWNLOAD_ERROR)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(downloadReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(downloadReceiver, filter)
        }
    }

    private fun getFolderUri(): Uri? {
        val prefs = getSharedPreferences("locked_video_player_prefs", Context.MODE_PRIVATE)
        val uriString = prefs.getString("video_folder_uri", null)
        return uriString?.let { Uri.parse(it) }
    }

    private fun loadVideos() {
        videos.clear()

        val folderUri = getFolderUri()
        if (folderUri == null) {
            binding.emptyListText.visibility = View.VISIBLE
            binding.emptyListText.text = getString(R.string.no_folder_selected)
            binding.videoRecyclerView.visibility = View.GONE
            binding.downloadButton.isEnabled = false
            return
        }

        val docFile = DocumentFile.fromTreeUri(this, folderUri)
        if (docFile == null || !docFile.exists()) {
            binding.emptyListText.visibility = View.VISIBLE
            binding.videoRecyclerView.visibility = View.GONE
            return
        }

        for (file in docFile.listFiles()) {
            if (file.isFile && file.type?.startsWith("video/") == true) {
                videos.add(VideoItem(
                    uri = file.uri,
                    name = file.name ?: "Unknown",
                    size = file.length()
                ))
            }
        }

        if (videos.isEmpty()) {
            binding.emptyListText.visibility = View.VISIBLE
            binding.videoRecyclerView.visibility = View.GONE
        } else {
            binding.emptyListText.visibility = View.GONE
            binding.videoRecyclerView.visibility = View.VISIBLE
        }

        binding.videoCountText.text = getString(R.string.video_count, videos.size)
        videoAdapter.notifyDataSetChanged()
    }

    private fun startYouTubeDownload() {
        val url = binding.youtubeUrlInput.text.toString().trim()

        if (url.isEmpty() || !isValidYouTubeUrl(url)) {
            Toast.makeText(this, R.string.invalid_url, Toast.LENGTH_SHORT).show()
            return
        }

        val folderUri = getFolderUri()
        if (folderUri == null) {
            Toast.makeText(this, R.string.no_folder_selected, Toast.LENGTH_SHORT).show()
            return
        }

        // Show progress UI
        binding.downloadProgressLayout.visibility = View.VISIBLE
        binding.downloadButton.isEnabled = false
        binding.downloadProgressBar.progress = 0
        binding.downloadStatusText.text = getString(R.string.downloading)

        // Start download service
        val intent = Intent(this, YouTubeDownloadService::class.java).apply {
            putExtra(YouTubeDownloadService.EXTRA_URL, url)
            putExtra(YouTubeDownloadService.EXTRA_FOLDER_URI, folderUri.toString())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun isValidYouTubeUrl(url: String): Boolean {
        return url.contains("youtube.com") || url.contains("youtu.be") ||
               url.contains("youtube-nocookie.com")
    }

    private fun updateDownloadProgress(progress: Int, status: String) {
        binding.downloadProgressBar.progress = progress
        binding.downloadStatusText.text = status
    }

    private fun onDownloadComplete() {
        binding.downloadProgressLayout.visibility = View.GONE
        binding.downloadButton.isEnabled = true
        binding.youtubeUrlInput.text?.clear()
        Toast.makeText(this, R.string.download_complete, Toast.LENGTH_SHORT).show()
        loadVideos() // Refresh the list
    }

    private fun onDownloadError(error: String) {
        binding.downloadProgressLayout.visibility = View.GONE
        binding.downloadButton.isEnabled = true
        Toast.makeText(this, error, Toast.LENGTH_LONG).show()
    }

    private fun confirmDeleteVideo(videoItem: VideoItem) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_video)
            .setMessage(getString(R.string.confirm_delete) + "\n\n${videoItem.name}")
            .setPositiveButton(R.string.yes) { _, _ ->
                deleteVideo(videoItem)
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun deleteVideo(videoItem: VideoItem) {
        try {
            val docFile = DocumentFile.fromSingleUri(this, videoItem.uri)
            if (docFile?.delete() == true) {
                videos.remove(videoItem)
                videoAdapter.notifyDataSetChanged()
                binding.videoCountText.text = getString(R.string.video_count, videos.size)

                if (videos.isEmpty()) {
                    binding.emptyListText.visibility = View.VISIBLE
                    binding.videoRecyclerView.visibility = View.GONE
                }

                Toast.makeText(this, R.string.video_deleted, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, R.string.delete_failed, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, R.string.delete_failed, Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    override fun onResume() {
        super.onResume()
        loadVideos()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(downloadReceiver)
    }

    // Data class for video items
    data class VideoItem(
        val uri: Uri,
        val name: String,
        val size: Long
    )

    // RecyclerView Adapter
    inner class VideoAdapter(
        private val items: List<VideoItem>,
        private val onDeleteClick: (VideoItem) -> Unit
    ) : RecyclerView.Adapter<VideoAdapter.ViewHolder>() {

        inner class ViewHolder(private val itemBinding: ItemVideoBinding) :
            RecyclerView.ViewHolder(itemBinding.root) {

            fun bind(item: VideoItem) {
                itemBinding.videoNameText.text = item.name
                itemBinding.videoSizeText.text = formatFileSize(item.size)
                itemBinding.deleteButton.setOnClickListener {
                    onDeleteClick(item)
                }
            }
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val itemBinding = ItemVideoBinding.inflate(
                layoutInflater, parent, false
            )
            return ViewHolder(itemBinding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount() = items.size

        private fun formatFileSize(size: Long): String {
            return when {
                size < 1024 -> "$size B"
                size < 1024 * 1024 -> "%.1f KB".format(size / 1024.0)
                size < 1024 * 1024 * 1024 -> "%.1f MB".format(size / (1024.0 * 1024.0))
                else -> "%.2f GB".format(size / (1024.0 * 1024.0 * 1024.0))
            }
        }
    }
}
