package com.lockedvideoplayer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import com.lockedvideoplayer.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            // Take persistable permission
            contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            // Save the URI
            val prefs = getSharedPreferences("locked_video_player_prefs", Context.MODE_PRIVATE)
            prefs.edit().putString("video_folder_uri", it.toString()).apply()
            // Update UI
            updateFolderDisplay()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        updateFolderDisplay()
    }

    private fun setupUI() {
        binding.backButton.setOnClickListener {
            finish()
        }

        binding.changeFolderButton.setOnClickListener {
            openFolderPicker()
        }
    }

    private fun openFolderPicker() {
        folderPickerLauncher.launch(null)
    }

    private fun updateFolderDisplay() {
        val prefs = getSharedPreferences("locked_video_player_prefs", Context.MODE_PRIVATE)
        val uriString = prefs.getString("video_folder_uri", null)

        if (uriString != null) {
            val uri = Uri.parse(uriString)
            val docFile = DocumentFile.fromTreeUri(this, uri)
            val folderName = docFile?.name ?: uriString
            binding.currentFolderText.text = folderName
        } else {
            binding.currentFolderText.text = getString(R.string.folder_not_set)
        }
    }
}
