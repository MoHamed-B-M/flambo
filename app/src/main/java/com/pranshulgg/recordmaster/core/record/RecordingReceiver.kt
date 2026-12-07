package com.pranshulgg.recordmaster.core.record

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.pranshulgg.recordmaster.MainActivity
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.RecordMasterApp
import kotlinx.coroutines.launch

/**
 * Headless automation entry: Key Mapper / Tasker "send broadcast" with one of
 * the actions below. Exported on purpose; disabled unless the user opts in via
 * Settings → Automation, so no other app can drive the recorder by default.
 */
class RecordingReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TOGGLE = "com.flambo.recorder.ACTION_TOGGLE"
        const val ACTION_START = "com.flambo.recorder.ACTION_START"
        const val ACTION_STOP = "com.flambo.recorder.ACTION_STOP"
        private const val TIP_CHANNEL_ID = "flambo_automation_tips"
        private const val TIP_NOTIFICATION_ID = 8021
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != ACTION_TOGGLE && action != ACTION_START && action != ACTION_STOP) return

        val app = context.applicationContext as? RecordMasterApp ?: return
        if (!app.automationTriggersEnabled) {
            notifyAutomationDisabled(context)
            return
        }

        val pending = goAsync()
        app.appScope.launch {
            try {
                when (action) {
                    ACTION_STOP -> app.recorder.stop()
                    ACTION_START -> app.recorder.startHeadless()
                    ACTION_TOGGLE -> app.recorder.toggleHeadless()
                }
                val s = app.recorder.state.value
                RecordingShortcut.refresh(app, s.isRecording, s.isPaused)
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * A broadcast receiver cannot reliably start an activity from the
     * background on Android 10+, so post a notification that opens the tip
     * (and Settings > Automation) when the user taps it.
     */
    private fun notifyAutomationDisabled(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    TIP_CHANNEL_ID,
                    "Automation tips",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Reminders about Flambo automation triggers"
                }
            )
        }
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_AUTOMATION_DISABLED_TIP
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, TIP_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_recording)
            .setContentTitle("Automation triggers are off")
            .setContentText("Enable Automation triggers in Settings to use Key Mapper shortcuts.")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(TIP_NOTIFICATION_ID, notification) }
    }

}
