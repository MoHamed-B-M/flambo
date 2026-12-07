package com.pranshulgg.recordmaster.ui

import android.app.Activity
import android.os.Bundle
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.core.record.RecordingShortcut
import kotlinx.coroutines.launch

/**
 * Invisible trampoline that performs the discrete action chosen in
 * [ShortcutConfigActivity] (or the legacy toggle for old pinned shortcuts).
 */
class ShortcutHandlerActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as RecordMasterApp
        if (!app.automationTriggersEnabled) {
            runCatching {
                startActivity(
                    android.content.Intent(this, com.pranshulgg.recordmaster.MainActivity::class.java).apply {
                        action = com.pranshulgg.recordmaster.MainActivity.ACTION_AUTOMATION_DISABLED_TIP
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
            }
            finishAndRemoveTask()
            return
        }
        // Old pinned shortcuts carry no extra: keep them on the toggle.
        val action = intent?.getStringExtra(RecordingShortcut.EXTRA_ACTION)
            ?: RecordingShortcut.ACTION_TOGGLE_RECORD_STOP

        app.appScope.launch {
            try {
                val recorder = app.recorder
                when (action) {
                    RecordingShortcut.ACTION_RECORD -> recorder.startHeadless()
                    RecordingShortcut.ACTION_PAUSE -> recorder.pause()
                    RecordingShortcut.ACTION_STOP -> recorder.stop()
                    RecordingShortcut.ACTION_TOGGLE_RECORD_PAUSE -> {
                        val s = recorder.state.value
                        when {
                            !s.isRecording -> recorder.startHeadless()
                            s.isPaused -> recorder.resume()
                            else -> recorder.pause()
                        }
                    }
                    RecordingShortcut.ACTION_TOGGLE_RECORD_STOP -> recorder.toggleHeadless()
                }
            } catch (_: Exception) {
            } finally {
                val s = app.recorder.state.value
                runCatching { RecordingShortcut.refresh(app, s.isRecording, s.isPaused) }
            }
        }
        finishAndRemoveTask()
    }
}
