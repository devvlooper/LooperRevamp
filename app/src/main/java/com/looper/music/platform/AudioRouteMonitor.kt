package com.looper.music.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AudioRouteEvent {
    data object BecomingNoisy : AudioRouteEvent
    data object BluetoothConnected : AudioRouteEvent
    data object OutputDevicesChanged : AudioRouteEvent
}

enum class AudioOutputRoute(val key: String) {
    USB("usb"),
    WIRED("wired"),
    DOCK("dock"),
    BLUETOOTH("bluetooth"),
    HEARING_AID("hearingAid"),
    HDMI("hdmi"),
    SPEAKER("speaker"),
}

data class AudioRouteState(
    val route: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    val deviceId: Int? = null,
    val deviceName: String? = null,
    val deviceKind: String = route.key,
    val isBluetooth: Boolean = route == AudioOutputRoute.BLUETOOTH || route == AudioOutputRoute.HEARING_AID,
    val isWired: Boolean = route == AudioOutputRoute.WIRED,
    val isUsb: Boolean = route == AudioOutputRoute.USB,
    val isSpeaker: Boolean = route == AudioOutputRoute.SPEAKER,
) {
    val autoEqDeviceKey: String
        get() = when (route) {
            AudioOutputRoute.BLUETOOTH, AudioOutputRoute.HEARING_AID -> "bluetooth"
            AudioOutputRoute.WIRED -> "wired"
            AudioOutputRoute.USB, AudioOutputRoute.DOCK, AudioOutputRoute.HDMI -> "usb"
            AudioOutputRoute.SPEAKER -> "speaker"
        }
}

/**
 * Monitors audio route changes (headset unplugged / Bluetooth audio output
 * connected / Wired, USB, Bluetooth, Speaker sink transitions) for both
 * `PlaybackController` BT resume and `AutoEqRepository` per-device auto-switch.
 */
@Singleton
class AudioRouteMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private val knownAudioDeviceIds = mutableSetOf<Int>()
    private var registered = false
    private var lastBluetoothConnectKey: String? = null
    private var lastBluetoothConnectAtMs: Long = 0L

    @Volatile
    var resumeOnBluetoothConnect: Boolean = false

    private val _events = MutableSharedFlow<AudioRouteEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<AudioRouteEvent> = _events.asSharedFlow()

    private val _currentRoute = MutableStateFlow(AudioRouteState())
    val currentRoute: StateFlow<AudioRouteState> = _currentRoute.asStateFlow()

    private val _routeChanges = MutableSharedFlow<AudioRouteState>(extraBufferCapacity = 16)
    val routeChanges: SharedFlow<AudioRouteState> = _routeChanges.asSharedFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val newlyConnectedBtDevices = addedDevices.filter { device ->
                knownAudioDeviceIds.add(device.id) && isBluetoothAudioOutput(device)
            }
            if (addedDevices.any { it.isSink }) {
                updateRouteAndEmitIfChanged(forceEvent = true)
            }
            if (newlyConnectedBtDevices.isNotEmpty() && resumeOnBluetoothConnect) {
                val now = System.currentTimeMillis()
                val key = newlyConnectedBtDevices.firstOrNull()?.productName?.toString().orEmpty()
                val isDuplicateWindow = key == lastBluetoothConnectKey && (now - lastBluetoothConnectAtMs) < 1_500L
                if (!isDuplicateWindow) {
                    lastBluetoothConnectKey = key
                    lastBluetoothConnectAtMs = now
                    _events.tryEmit(AudioRouteEvent.BluetoothConnected)
                }
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            removedDevices.forEach { knownAudioDeviceIds.remove(it.id) }
            if (removedDevices.any { it.isSink }) {
                updateRouteAndEmitIfChanged(forceEvent = true)
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                _events.tryEmit(AudioRouteEvent.BecomingNoisy)
                updateRouteAndEmitIfChanged(forceEvent = false)
            }
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(noisyReceiver, filter)
        }
        knownAudioDeviceIds.clear()
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .forEach { knownAudioDeviceIds.add(it.id) }
        refreshRoute()
        audioManager.registerAudioDeviceCallback(deviceCallback, handler)
        registered = true
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(noisyReceiver) }
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        knownAudioDeviceIds.clear()
        registered = false
    }

    fun refreshRoute(): AudioRouteState {
        val next = resolveCurrentRouteState()
        val prev = _currentRoute.value
        _currentRoute.value = next
        if (next.route != prev.route || next.deviceId != prev.deviceId || next.deviceName != prev.deviceName) {
            _routeChanges.tryEmit(next)
        }
        return next
    }

    fun isBluetoothRouteActive(): Boolean = _currentRoute.value.isBluetooth

    fun isLosslessCapableRoute(): Boolean = when (_currentRoute.value.route) {
        AudioOutputRoute.USB, AudioOutputRoute.WIRED, AudioOutputRoute.HDMI, AudioOutputRoute.DOCK -> true
        AudioOutputRoute.BLUETOOTH, AudioOutputRoute.HEARING_AID, AudioOutputRoute.SPEAKER -> false
    }

    private fun updateRouteAndEmitIfChanged(forceEvent: Boolean) {
        val next = resolveCurrentRouteState()
        val prev = _currentRoute.value
        val changed = next.route != prev.route ||
            next.deviceId != prev.deviceId ||
            next.deviceName != prev.deviceName
        _currentRoute.value = next
        if (changed) {
            _routeChanges.tryEmit(next)
        }
        if (forceEvent || changed) {
            _events.tryEmit(AudioRouteEvent.OutputDevicesChanged)
        }
    }

    private fun resolveCurrentRouteState(): AudioRouteState {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrNull()
            .orEmpty()
        val active = outputs
            .mapNotNull { device -> classifyRoute(device)?.let { route -> device to route } }
            .minByOrNull { (_, route) -> priorityOf(route) }

        if (active == null) {
            return AudioRouteState(route = AudioOutputRoute.SPEAKER)
        }
        val (device, route) = active
        val name = device.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        return AudioRouteState(
            route = route,
            deviceId = device.id,
            deviceName = name,
            deviceKind = route.key,
            isBluetooth = route == AudioOutputRoute.BLUETOOTH || route == AudioOutputRoute.HEARING_AID,
            isWired = route == AudioOutputRoute.WIRED,
            isUsb = route == AudioOutputRoute.USB,
            isSpeaker = route == AudioOutputRoute.SPEAKER,
        )
    }

    private fun classifyRoute(device: AudioDeviceInfo): AudioOutputRoute? {
        if (!device.isSink) return null
        return when {
            device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_USB_ACCESSORY -> AudioOutputRoute.USB

            device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                device.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
                device.type == AudioDeviceInfo.TYPE_AUX_LINE -> AudioOutputRoute.WIRED

            device.type == AudioDeviceInfo.TYPE_DOCK ||
                device.type == AudioDeviceInfo.TYPE_DOCK_ANALOG -> AudioOutputRoute.DOCK

            isBluetoothAudioOutput(device) ->
                if (device.type == AudioDeviceInfo.TYPE_HEARING_AID) AudioOutputRoute.HEARING_AID
                else AudioOutputRoute.BLUETOOTH

            device.type == AudioDeviceInfo.TYPE_HDMI ||
                device.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                device.type == AudioDeviceInfo.TYPE_HDMI_EARC -> AudioOutputRoute.HDMI

            device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
                device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> AudioOutputRoute.SPEAKER

            else -> null
        }
    }

    private fun priorityOf(route: AudioOutputRoute): Int = when (route) {
        AudioOutputRoute.USB -> 0
        AudioOutputRoute.WIRED -> 1
        AudioOutputRoute.DOCK -> 2
        AudioOutputRoute.BLUETOOTH -> 3
        AudioOutputRoute.HEARING_AID -> 4
        AudioOutputRoute.HDMI -> 5
        AudioOutputRoute.SPEAKER -> 6
    }

    private fun isBluetoothAudioOutput(device: AudioDeviceInfo): Boolean {
        if (!device.isSink) return false
        if (device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            device.type == AudioDeviceInfo.TYPE_HEARING_AID
        ) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            device.type == AudioDeviceInfo.TYPE_BLE_BROADCAST
    }
}
