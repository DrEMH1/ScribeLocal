package com.scribelocal.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.scribelocal.R
import com.scribelocal.data.audio.RecordingFiles
import com.scribelocal.data.audio.WavWriter
import com.scribelocal.domain.model.ProcessingStatus
import com.scribelocal.domain.model.Recording
import com.scribelocal.domain.model.RecordingError
import com.scribelocal.domain.model.RecordingPhase
import com.scribelocal.domain.model.RecordingSessionState
import com.scribelocal.domain.repository.NoteRepository
import com.scribelocal.worker.ProcessingScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.sqrt

@AndroidEntryPoint
class AudioRecordingService : Service() {

    @Inject lateinit var noteRepository: NoteRepository
    @Inject lateinit var sessionStore: RecordingSessionStore
    @Inject lateinit var processingScheduler: ProcessingScheduler

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recordJob: Job? = null

    @Volatile private var audioRecord: AudioRecord? = null
    private var writer: WavWriter? = null
    private var outputFile: File? = null
    private var failure: RecordingError? = null

    @Volatile private var paused = false
    @Volatile private var stopRequested = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startSession()
            ACTION_PAUSE -> setPaused(true)
            ACTION_RESUME -> setPaused(false)
            ACTION_STOP -> requestStop()
            else -> if (recordJob == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopRequested = true
        runCatching { audioRecord?.stop() }
        super.onDestroy()
    }

    private fun startSession() {
        if (recordJob?.isActive == true) return

        if (!promoteToForeground()) {
            endService(RecordingError.FOREGROUND_START_FAILED)
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            endService(RecordingError.MIC_PERMISSION)
            return
        }

        if (availableBytes() < MIN_FREE_BYTES) {
            endService(RecordingError.LOW_STORAGE)
            return
        }

        val minBuffer = AudioRecord.getMinBufferSize(
            WavWriter.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            endService(RecordingError.MIC_UNAVAILABLE)
            return
        }

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                WavWriter.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer * 2, READ_FRAMES * 4)
            )
        } catch (_: SecurityException) {
            endService(RecordingError.MIC_PERMISSION)
            return
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            endService(RecordingError.MIC_UNAVAILABLE)
            return
        }

        val file = RecordingFiles.newRecordingFile(this)
        val wav = try {
            WavWriter.create(file)
        } catch (_: IOException) {
            record.release()
            endService(RecordingError.WRITE_FAILED)
            return
        }

        audioRecord = record
        writer = wav
        outputFile = file
        failure = null
        paused = false
        stopRequested = false

        sessionStore.update {
            RecordingSessionState(phase = RecordingPhase.RECORDING)
        }

        record.startRecording()
        recordJob = scope.launch {
            runLoop(record, wav)
            finalizeSession()
        }
    }

    private fun runLoop(record: AudioRecord, wav: WavWriter) {
        val pcm = ShortArray(READ_FRAMES)
        var lastEmit = 0L

        while (!stopRequested) {
            val read = record.read(pcm, 0, pcm.size)
            if (read < 0) {
                if (!stopRequested) failure = RecordingError.AUDIO_READ_FAILED
                break
            }
            if (read == 0 || paused) continue

            try {
                wav.writePcm(pcm, read)
            } catch (_: IOException) {
                failure = RecordingError.WRITE_FAILED
                break
            }

            val now = System.currentTimeMillis()
            if (now - lastEmit >= AMPLITUDE_INTERVAL_MS) {
                lastEmit = now
                val rms = computeRms(pcm, read)
                val elapsed = WavWriter.durationMs(wav.framesWritten)
                sessionStore.update { state ->
                    state.copy(
                        elapsedMs = elapsed,
                        amplitudes = (state.amplitudes + rms).takeLast(MAX_AMPLITUDES)
                    )
                }
            }
        }
    }

    private suspend fun finalizeSession() {
        sessionStore.update { it.copy(phase = RecordingPhase.SAVING) }

        val frames = writer?.framesWritten ?: 0L
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { writer?.close() }
        writer = null

        val file = outputFile
        outputFile = null

        var savedId: Long? = null
        if (failure == null && file != null && frames > 0) {
            val now = System.currentTimeMillis()
            val title = DateFormat.getDateTimeInstance(
                DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault()
            ).format(Date(now))
            savedId = noteRepository.createRecording(
                Recording(
                    title = title,
                    createdAt = now,
                    durationMs = WavWriter.durationMs(frames),
                    audioPath = file.absolutePath,
                    status = ProcessingStatus.QUEUED
                )
            )
            processingScheduler.enqueue(savedId)
        } else {
            file?.delete()
        }

        val err = failure
        sessionStore.update {
            RecordingSessionState(
                phase = RecordingPhase.IDLE,
                error = err,
                lastSavedRecordingId = savedId
            )
        }

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun setPaused(value: Boolean) {
        if (recordJob?.isActive != true) return
        paused = value
        sessionStore.update {
            it.copy(phase = if (value) RecordingPhase.PAUSED else RecordingPhase.RECORDING)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun requestStop() {
        stopRequested = true
    }

    private fun endService(error: RecordingError) {
        sessionStore.update { RecordingSessionState(phase = RecordingPhase.IDLE, error = error) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun promoteToForeground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        true
    } catch (_: Exception) {
        false
    }

    private fun buildNotification(): Notification {
        val toggleAction = if (paused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = getString(if (paused) R.string.recording_resume else R.string.recording_pause)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(
                getString(if (paused) R.string.recording_state_paused else R.string.recording_state_recording)
            )
            .setOngoing(true)
            .addAction(0, toggleLabel, servicePendingIntent(toggleAction, 1))
            .addAction(0, getString(R.string.recording_stop_save), servicePendingIntent(ACTION_STOP, 2))
            .build()
    }

    private fun servicePendingIntent(action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            this,
            code,
            Intent(this, AudioRecordingService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.recording_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun computeRms(samples: ShortArray, count: Int): Float {
        var sum = 0.0
        for (i in 0 until count) {
            val v = samples[i] / 32768.0
            sum += v * v
        }
        return (sqrt(sum / count) * 3.0).toFloat().coerceIn(0f, 1f)
    }

    private fun availableBytes(): Long = StatFs(filesDir.absolutePath).availableBytes

    companion object {
        const val ACTION_START = "com.scribelocal.action.RECORD_START"
        const val ACTION_PAUSE = "com.scribelocal.action.RECORD_PAUSE"
        const val ACTION_RESUME = "com.scribelocal.action.RECORD_RESUME"
        const val ACTION_STOP = "com.scribelocal.action.RECORD_STOP"

        private const val CHANNEL_ID = "voice_recording"
        private const val NOTIFICATION_ID = 4001
        private const val READ_FRAMES = 1024
        private const val AMPLITUDE_INTERVAL_MS = 60L
        private const val MAX_AMPLITUDES = 120
        private const val MIN_FREE_BYTES = 50L * 1024 * 1024

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, intentFor(context, ACTION_START))
        }

        fun pause(context: Context) {
            context.startService(intentFor(context, ACTION_PAUSE))
        }

        fun resume(context: Context) {
            context.startService(intentFor(context, ACTION_RESUME))
        }

        fun stop(context: Context) {
            context.startService(intentFor(context, ACTION_STOP))
        }

        fun intentFor(context: Context, action: String): Intent =
            Intent(context, AudioRecordingService::class.java).setAction(action)
    }
}
