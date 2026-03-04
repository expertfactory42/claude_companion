package com.claudecompanion.app.realtime

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.claudecompanion.app.config.ApiConfig
import com.twilio.audioswitch.AudioDevice
import com.twilio.audioswitch.AudioSwitch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

enum class ConnectionState {
    DISCONNECTED, CONNECTING, CONNECTED, ERROR
}

class OpenAIRealtimeClient(private val context: Context) {

    companion object {
        private const val TAG = "RealtimeClient"
        private const val EPHEMERAL_KEY_URL = "https://api.openai.com/v1/realtime/sessions"
        private const val SDP_EXCHANGE_URL = "https://api.openai.com/v1/realtime"
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // AudioSwitch for reliable audio device routing (speaker/earpiece/bluetooth)
    private val audioSwitch = AudioSwitch(
        context = context,
        loggingEnabled = true,
        preferredDeviceList = listOf(
            AudioDevice.Speakerphone::class.java,
            AudioDevice.BluetoothHeadset::class.java,
            AudioDevice.WiredHeadset::class.java,
            AudioDevice.Earpiece::class.java,
        )
    )

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null
    private var localAudioTrack: AudioTrack? = null
    private var audioSource: AudioSource? = null

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<ServerEvent>(extraBufferCapacity = 256)
    val events: SharedFlow<ServerEvent> = _events.asSharedFlow()

    private val _audioDevices = MutableStateFlow<List<AudioDevice>>(emptyList())
    val audioDevices: StateFlow<List<AudioDevice>> = _audioDevices.asStateFlow()

    private val _selectedAudioDevice = MutableStateFlow<AudioDevice?>(null)
    val selectedAudioDevice: StateFlow<AudioDevice?> = _selectedAudioDevice.asStateFlow()

    private var sessionConfig = RealtimeSessionConfig()
    private var autoTriggerResponse = false

    init {
        // Start monitoring audio devices early
        audioSwitch.start { devices, selected ->
            Log.d(TAG, "AudioSwitch: selected=$selected, devices=$devices")
            _audioDevices.value = devices
            _selectedAudioDevice.value = selected
        }
    }

    suspend fun connect(config: RealtimeSessionConfig = RealtimeSessionConfig(), triggerResponse: Boolean = false) {
        if (_connectionState.value == ConnectionState.CONNECTING ||
            _connectionState.value == ConnectionState.CONNECTED) return

        sessionConfig = config
        autoTriggerResponse = triggerResponse
        _connectionState.value = ConnectionState.CONNECTING

        try {
            withContext(Dispatchers.IO) {
                val ephemeralKey = getEphemeralKey(config)
                initializeWebRTC()
                createPeerConnection()
                setupDataChannel()
                addLocalAudioTrack()
                val offer = createOffer()
                val answer = exchangeSDP(offer, ephemeralKey, config.model)
                setRemoteDescription(answer)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Connection failed: ${e.message}", e)
            _connectionState.value = ConnectionState.ERROR
        }
    }

    private fun getEphemeralKey(config: RealtimeSessionConfig): String {
        val body = JSONObject().apply {
            put("model", config.model)
            put("voice", config.voice)
        }.toString()

        val request = Request.Builder()
            .url(EPHEMERAL_KEY_URL)
            .addHeader("Authorization", "Bearer ${ApiConfig.openAiApiKey}")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        val response = httpClient.newCall(request).execute()
        if (!response.isSuccessful) {
            val errorBody = response.body?.string() ?: ""
            throw Exception("Ephemeral key request failed: ${response.code} $errorBody")
        }

        val responseBody = response.body?.string() ?: throw Exception("Empty response")
        val json = JSONObject(responseBody)

        return json.optJSONObject("client_secret")?.optString("value")
            ?: json.optString("value")
            ?: throw Exception("No ephemeral key in response")
    }

    private fun initializeWebRTC() {
        // Use JavaAudioDeviceModule with hardware AEC/NS (like AlfredAI)
        val audioDeviceModule = JavaAudioDeviceModule.builder(context)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions()
        )

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setOptions(PeerConnectionFactory.Options())
            .setAudioDeviceModule(audioDeviceModule)
            .createPeerConnectionFactory()
    }

    private fun createPeerConnection() {
        val rtcConfig = PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        peerConnection = peerConnectionFactory!!.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    Log.d(TAG, "PeerConnection state: $newState")
                    when (newState) {
                        PeerConnection.PeerConnectionState.CONNECTED -> {
                            _connectionState.value = ConnectionState.CONNECTED
                            // Activate AudioSwitch AFTER connection (critical timing)
                            audioSwitch.activate()
                            Log.d(TAG, "AudioSwitch activated")
                        }
                        PeerConnection.PeerConnectionState.DISCONNECTED,
                        PeerConnection.PeerConnectionState.CLOSED -> {
                            _connectionState.value = ConnectionState.DISCONNECTED
                        }
                        PeerConnection.PeerConnectionState.FAILED -> {
                            _connectionState.value = ConnectionState.ERROR
                        }
                        else -> {}
                    }
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidate(candidate: IceCandidate?) {}
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                override fun onAddStream(stream: MediaStream?) {}
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onDataChannel(channel: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    Log.d(TAG, "Remote track added")
                }
            }
        ) ?: throw Exception("Failed to create PeerConnection")
    }

    private fun setupDataChannel() {
        val dcInit = DataChannel.Init()
        dataChannel = peerConnection!!.createDataChannel("oai-events", dcInit)
        dataChannel!!.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(amount: Long) {}

            override fun onStateChange() {
                val state = dataChannel?.state()
                Log.d(TAG, "DataChannel state: $state")
                if (state == DataChannel.State.OPEN) {
                    sendSessionUpdate()
                }
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                val data = ByteArray(buffer.data.remaining())
                buffer.data.get(data)
                val text = String(data, Charsets.UTF_8)
                try {
                    val event = ServerEvent.parse(text)
                    _events.tryEmit(event)
                    when (event) {
                        is ServerEvent.ErrorEvent -> Log.e(TAG, "Server error: ${event.message}")
                        is ServerEvent.SessionCreated -> Log.d(TAG, "Session created: ${event.sessionId}")
                        is ServerEvent.SessionUpdated -> {
                            Log.d(TAG, "Session updated")
                            if (autoTriggerResponse) {
                                autoTriggerResponse = false
                                triggerResponse()
                            }
                        }
                        is ServerEvent.ResponseDone -> {
                            Log.d(TAG, "Event: ResponseDone (failed=${event.failedMessage != null})")
                        }
                        else -> Log.v(TAG, "Event: ${event::class.simpleName}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse event: ${e.message}")
                }
            }
        })
    }

    private fun addLocalAudioTrack() {
        // No MediaConstraints on audio source — AEC handled by JavaAudioDeviceModule
        val audioConstraints = MediaConstraints()
        audioSource = peerConnectionFactory!!.createAudioSource(audioConstraints)
        localAudioTrack = peerConnectionFactory!!.createAudioTrack("mic-audio", audioSource)
        localAudioTrack!!.setEnabled(true)
        peerConnection!!.addTrack(localAudioTrack)
    }

    private suspend fun createOffer(): SessionDescription {
        val deferred = CompletableDeferred<SessionDescription>()

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        }

        peerConnection!!.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {
                peerConnection!!.setLocalDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        deferred.complete(sdp)
                    }
                    override fun onSetFailure(error: String?) {
                        deferred.completeExceptionally(Exception("Set local desc failed: $error"))
                    }
                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onCreateFailure(p0: String?) {}
                }, sdp)
            }
            override fun onCreateFailure(error: String?) {
                deferred.completeExceptionally(Exception("Create offer failed: $error"))
            }
            override fun onSetSuccess() {}
            override fun onSetFailure(error: String?) {}
        }, constraints)

        return deferred.await()
    }

    private fun exchangeSDP(offer: SessionDescription, ephemeralKey: String, model: String): SessionDescription {
        val request = Request.Builder()
            .url("$SDP_EXCHANGE_URL?model=$model")
            .addHeader("Authorization", "Bearer $ephemeralKey")
            .post(offer.description.toRequestBody("application/sdp".toMediaType()))
            .build()

        val response = httpClient.newCall(request).execute()
        if (!response.isSuccessful) {
            val errorBody = response.body?.string() ?: ""
            throw Exception("SDP exchange failed: ${response.code} $errorBody")
        }

        val answerSdp = response.body?.string() ?: throw Exception("Empty SDP answer")
        return SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
    }

    private suspend fun setRemoteDescription(answer: SessionDescription) {
        val deferred = CompletableDeferred<Unit>()

        peerConnection!!.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                Log.d(TAG, "Remote description set successfully")
                deferred.complete(Unit)
            }
            override fun onSetFailure(error: String?) {
                deferred.completeExceptionally(Exception("Set remote desc failed: $error"))
            }
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onCreateFailure(p0: String?) {}
        }, answer)

        deferred.await()
    }

    private fun sendSessionUpdate() {
        val event = ClientEvent.SessionUpdate(sessionConfig)
        sendDataChannelMessage(event.toJson())
        Log.d(TAG, "Sent session.update")
    }

    private fun sendDataChannelMessage(json: String) {
        val buffer = DataChannel.Buffer(
            ByteBuffer.wrap(json.toByteArray(Charsets.UTF_8)),
            false
        )
        dataChannel?.send(buffer)
    }

    fun triggerResponse() {
        val event = ClientEvent.ResponseCreate()
        sendDataChannelMessage(event.toJson())
        Log.d(TAG, "Sent response.create")
    }

    fun sendTextMessage(text: String) {
        val event = ClientEvent.ConversationItemCreate(text)
        sendDataChannelMessage(event.toJson())
        Log.d(TAG, "Sent conversation.item.create (text)")
        triggerResponse()
    }

    fun sendFunctionCallOutput(callId: String, output: String) {
        val event = ClientEvent.FunctionCallOutput(callId, output)
        sendDataChannelMessage(event.toJson())
        Log.d(TAG, "Sent function_call_output for callId=$callId")
        triggerResponse()
    }

    fun selectAudioDevice(device: AudioDevice) {
        audioSwitch.selectDevice(device)
        Log.d(TAG, "Selected audio device: $device")
    }

    fun setSpeaker(enabled: Boolean) {
        val target = if (enabled) {
            _audioDevices.value.firstOrNull { it is AudioDevice.Speakerphone }
        } else {
            _audioDevices.value.firstOrNull { it is AudioDevice.Earpiece }
        }
        if (target != null) {
            audioSwitch.selectDevice(target)
            Log.d(TAG, "Audio routed to: $target")
        }
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun disconnect() {
        audioSwitch.deactivate()
        Log.d(TAG, "AudioSwitch deactivated")

        dataChannel?.close()
        dataChannel = null

        localAudioTrack?.setEnabled(false)
        localAudioTrack?.dispose()
        localAudioTrack = null

        audioSource?.dispose()
        audioSource = null

        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null

        peerConnectionFactory?.dispose()
        peerConnectionFactory = null

        _connectionState.value = ConnectionState.DISCONNECTED
    }

    fun close() {
        disconnect()
        audioSwitch.stop()
    }
}
