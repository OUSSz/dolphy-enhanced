package com.droid.dolphy.bluetooth.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * Live Listen: streams the phone microphone to the user's connected Bluetooth
 * earbuds/headphones over A2DP (media output). Accessibility tool — the
 * user's OWN earbuds only. No SCO, no MODE_IN_COMMUNICATION: the system
 * routes USAGE_MEDIA audio to the connected A2DP device.
 */
class LiveListenEngine(private val context: Context) {

    companion object {
        private const val TAG = "LiveListenEngine"
        private const val SAMPLE_RATE = 44100
        private const val BUFFER_SIZE_FACTOR = 2
        private const val LEVEL_CALLBACK_MIN_INTERVAL_MS = 100L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager: AudioManager? by lazy {
        try {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } catch (e: Exception) {
            Log.e(TAG, "Error getting AudioManager", e)
            null
        }
    }

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var isListening = false

    private val lock = Object()

    /** Microphone gain multiplier, range 0.5..4.0, default 1.0. */
    @Volatile
    var micGain: Float = 1.0f

    /** Output volume, range 0.0..1.0, default 1.0. */
    @Volatile
    var outputVolume: Float = 1.0f

    /** RMS input level 0.0..1.0, invoked on the main thread, throttled to ~10 Hz. */
    var onLevel: ((Float) -> Unit)? = null

    /** Invoked on the main thread when start fails. */
    var onError: ((String) -> Unit)? = null

    private var lastLevelCallbackMs = 0L

    /**
     * Name of the connected Bluetooth A2DP output device, or null when no
     * Bluetooth audio device is connected.
     */
    @SuppressLint("MissingPermission")
    fun getA2dpDeviceName(): String? {
        return try {
            val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            devices?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                ?.productName?.toString()?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.e(TAG, "Error listing output devices", e)
            null
        }
    }

    fun isRunning(): Boolean = isListening

    /**
     * Starts the mic -> A2DP passthrough loop. Returns false when the audio
     * pipeline could not be created (onError is invoked with a message).
     */
    fun start(): Boolean {
        synchronized(lock) {
            if (isListening) return true
            stopInternal()

            val recordBufferSize = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (recordBufferSize == AudioRecord.ERROR ||
                recordBufferSize == AudioRecord.ERROR_BAD_VALUE
            ) {
                postError("Invalid record buffer size")
                return false
            }
            val actualBufferSize = recordBufferSize * BUFFER_SIZE_FACTOR

            val trackBufferSize = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (trackBufferSize == AudioTrack.ERROR ||
                trackBufferSize == AudioTrack.ERROR_BAD_VALUE
            ) {
                postError("Invalid track buffer size")
                return false
            }

            try {
                val record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    actualBufferSize
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    postError("AudioRecord initialization failed")
                    return false
                }

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(trackBufferSize * BUFFER_SIZE_FACTOR)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    record.release()
                    track.release()
                    postError("AudioTrack initialization failed")
                    return false
                }
                track.setVolume(outputVolume.coerceIn(0f, 1f))

                audioRecord = record
                audioTrack = track
                isListening = true

                thread(name = "LiveListenPassthrough") {
                    passthroughLoop(actualBufferSize)
                }
                Log.d(TAG, "Live Listen started: phone mic -> A2DP")
                return true
            } catch (e: Exception) {
                Log.e(TAG, "Error starting Live Listen", e)
                stopInternal()
                postError("Could not start listening")
                return false
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            isListening = false
            stopInternal()
        }
    }

    private fun passthroughLoop(bufferSize: Int) {
        val buffer = ShortArray(bufferSize / 2)
        val localRecord = audioRecord
        val localTrack = audioTrack
        try {
            localRecord?.startRecording()
            localTrack?.play()
            while (isListening &&
                localRecord != null &&
                localTrack != null &&
                localRecord.state == AudioRecord.STATE_INITIALIZED &&
                localTrack.state == AudioTrack.STATE_INITIALIZED
            ) {
                val read = localRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    applyGainAndReportLevel(buffer, read)
                    if (localTrack.state == AudioTrack.STATE_INITIALIZED &&
                        localTrack.playState == AudioTrack.PLAYSTATE_PLAYING
                    ) {
                        localTrack.write(buffer, 0, read)
                    }
                } else if (read < 0) {
                    Log.e(TAG, "AudioRecord read error: $read")
                    break
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Passthrough loop error", e)
        }
    }

    private fun applyGainAndReportLevel(buffer: ShortArray, count: Int) {
        val gain = micGain.coerceIn(0.5f, 4.0f)
        var sumSquares = 0.0
        for (i in 0 until count) {
            val gained = (buffer[i] * gain).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = gained.toShort()
            val normalized = gained / 32768.0
            sumSquares += normalized * normalized
        }
        val now = System.currentTimeMillis()
        if (now - lastLevelCallbackMs >= LEVEL_CALLBACK_MIN_INTERVAL_MS) {
            lastLevelCallbackMs = now
            val rms = sqrt(sumSquares / count).toFloat().coerceIn(0f, 1f)
            val callback = onLevel
            if (callback != null) {
                mainHandler.post { callback(rms) }
            }
        }
    }

    private fun postError(message: String) {
        val callback = onError
        if (callback != null) {
            mainHandler.post { callback(message) }
        } else {
            Log.e(TAG, message)
        }
    }

    private fun stopInternal() {
        try {
            val track = audioTrack
            audioTrack = null
            if (track != null) {
                try {
                    if (track.state == AudioTrack.STATE_INITIALIZED &&
                        track.playState == AudioTrack.PLAYSTATE_PLAYING
                    ) {
                        track.stop()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping AudioTrack", e)
                }
                try {
                    track.release()
                } catch (e: Exception) {
                    Log.e(TAG, "Error releasing AudioTrack", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in stopInternal (track)", e)
        }

        try {
            val record = audioRecord
            audioRecord = null
            if (record != null) {
                try {
                    if (record.state == AudioRecord.STATE_INITIALIZED &&
                        record.recordingState == AudioRecord.RECORDSTATE_RECORDING
                    ) {
                        record.stop()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping AudioRecord", e)
                }
                try {
                    record.release()
                } catch (e: Exception) {
                    Log.e(TAG, "Error releasing AudioRecord", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in stopInternal (record)", e)
        }
    }

    fun release() {
        isListening = false
        synchronized(lock) {
            stopInternal()
        }
        onLevel = null
        onError = null
    }
}
