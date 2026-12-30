package id.mixdeck.app.audio

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.Process
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import id.mixdeck.app.MainActivity

class MixerForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "mixdeck_engine"
        const val NOTIF_ID = 1001
        const val ACTION_START = "id.mixdeck.app.action.START_ENGINE"
        const val ACTION_STOP = "id.mixdeck.app.action.STOP_ENGINE"
        const val ACTION_START_PROJECTION = "id.mixdeck.app.action.START_PROJECTION"
        const val ACTION_STOP_PROJECTION = "id.mixdeck.app.action.STOP_PROJECTION"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"
        const val EXTRA_SAMPLE_RATE = "extra_sample_rate"

        fun start(context: Context) {
            val intent = Intent(context, MixerForegroundService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MixerForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        fun startProjection(context: Context, resultCode: Int, data: Intent, sampleRate: Int) {
            val intent = Intent(context, MixerForegroundService::class.java).apply {
                action = ACTION_START_PROJECTION
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
                putExtra(EXTRA_SAMPLE_RATE, sampleRate)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopProjection(context: Context) {
            val intent = Intent(context, MixerForegroundService::class.java).setAction(ACTION_STOP_PROJECTION)
            context.startService(intent)
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var captureRecord: AudioRecord? = null
    @Volatile
    private var captureRunning = false
    private var captureThread: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopProjectionInternal()
                NativeAudioBridge.stopEngine()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_PROJECTION -> {
                stopProjectionInternal()
                promoteForeground(includeProjection = false)
                return START_STICKY
            }
            ACTION_START_PROJECTION -> {
                promoteForeground(includeProjection = true)
                startProjectionInternal(intent)
                return START_STICKY
            }
            else -> {
                promoteForeground(includeProjection = mediaProjection != null)
                return START_STICKY
            }
        }
    }

    private fun promoteForeground(includeProjection: Boolean) {
        createNotificationChannel()
        val notification = buildNotification(capturing = includeProjection)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            var fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            if (hasMic) {
                fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (includeProjection) {
                fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            startForeground(NOTIF_ID, notification, fgType)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startProjectionInternal(intent: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            AppCaptureStateHolder.setError("App Capture requires Android 10 or newer. Built-in Web Player still works.")
            return
        }
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            AppCaptureStateHolder.setError("Allow Microphone permission before starting App Audio Capture.")
            return
        }

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
        }
        val sampleRate = intent.getIntExtra(EXTRA_SAMPLE_RATE, 48000).coerceAtLeast(8000)

        if (resultCode != Activity.RESULT_OK || data == null) {
            AppCaptureStateHolder.setError("App Capture permission was cancelled.")
            return
        }

        stopProjectionInternal()

        try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, data)
            if (projection == null) {
                AppCaptureStateHolder.setError("Unable to start MediaProjection session.")
                return
            }

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopProjectionInternal()
                }
            }, null)
            mediaProjection = projection

            val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val audioFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()

            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT
            ).coerceAtLeast(4096)

            val record = AudioRecord.Builder()
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                projection.stop()
                mediaProjection = null
                AppCaptureStateHolder.setError("Failed to initialize App Capture audio stream.")
                return
            }

            captureRecord = record
            captureRunning = true
            record.startRecording()
            AppCaptureStateHolder.setCapturing(true)

            captureThread = Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
                val buf = FloatArray(1024) // 512 stereo frames
                while (captureRunning) {
                    val read = record.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                    if (read > 0) {
                        NativeAudioBridge.pushAppCapturePcm(buf, read)
                    } else if (read < 0) {
                        break
                    }
                }
            }, "MixDeck-AppCapture").apply { start() }
        } catch (t: Throwable) {
            stopProjectionInternal()
            AppCaptureStateHolder.setError(t.message ?: "App Capture failed to start.")
        }
    }

    private fun stopProjectionInternal() {
        captureRunning = false
        captureThread?.let { t ->
            runCatching { t.join(250) }
        }
        captureThread = null
        captureRecord?.let { r ->
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        captureRecord = null
        mediaProjection?.let { p ->
            runCatching { p.stop() }
        }
        mediaProjection = null
        NativeAudioBridge.clearAppCapture()
        AppCaptureStateHolder.setCapturing(false)
    }

    override fun onDestroy() {
        stopProjectionInternal()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MixDeck Audio Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps real-time mixer, sample pads, and app capture running in background"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(capturing: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MixerForegroundService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(if (capturing) "MixDeck Audio + App Capture" else "MixDeck Audio Engine Active")
            .setContentText("Real-time mixer and sample pads running")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Stop Engine", stopPending)
            .build()
    }
}
