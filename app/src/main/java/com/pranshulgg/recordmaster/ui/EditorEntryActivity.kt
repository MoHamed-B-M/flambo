package com.pranshulgg.recordmaster.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.pranshulgg.recordmaster.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Android "Open with" / "Edit with" entry point. The incoming document is
 * copied into a private session immediately; the original URI is never edited.
 */
class EditorEntryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri == null) {
            Toast.makeText(this, "No audio file was provided", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        persistReadPermission(uri)
        lifecycleScope.launch {
            val staged = withContext(Dispatchers.IO) { stage(uri) }
            if (staged == null) {
                Toast.makeText(this@EditorEntryActivity, "Couldn't open this audio file", Toast.LENGTH_SHORT).show()
                finish()
                return@launch
            }

            val editorIntent = Intent(this@EditorEntryActivity, MainActivity::class.java).apply {
                action = MainActivity.ACTION_EDIT_AUDIO
                putExtra(MainActivity.EXTRA_EDITOR_PATH, staged.absolutePath)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(editorIntent)
            finish()
        }
    }

    private fun persistReadPermission(uri: Uri) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if ((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) return
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    private fun stage(uri: Uri): File? {
        return try {
            val dir = File(cacheDir, "editor_sessions/${System.currentTimeMillis()}")
            if (!dir.mkdirs() && !dir.exists()) return null
            val rawName = uri.lastPathSegment?.substringAfterLast('/') ?: "audio.m4a"
            val name = rawName.replace(Regex("[/\\\\:*?\"<>|]"), "_")
            val target = File(dir, name)

            when (uri.scheme) {
                "content" -> contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: return null
                "file" -> {
                    val path = uri.path ?: return null
                    val source = File(path)
                    if (!source.exists()) return null
                    source.copyTo(target, overwrite = true)
                }
                else -> return null
            }

            target.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Exception) {
            null
        }
    }
}
