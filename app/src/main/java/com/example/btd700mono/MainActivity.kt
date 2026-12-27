package com.example.btd700mono

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

private const val ACTION_USB_PERM = "com.example.btd700mono.USB_PERM"

private const val GET_AUDIO_MODE = 0x01
private const val SET_AUDIO_MODE = 0x02
private const val SET_CODEC = 0x04
private const val GET_CODEC_IN_USE = 0x05
private const val GET_DONGLE_STATE = 0x06
private const val SET_BT_CONNECT = 0x14

private const val TRANSPORT_CLASSIC = 1

private val MODES = listOf("HQ" to 0, "Gaming" to 1, "Broadcast" to 2)
private val CODECS = listOf("aptX" to 1, "Adaptive" to 2, "Lossless" to 3, "LC3" to 5)
private val STATES = listOf("None", "Disconnected", "Connected", "Streaming audio", "Streaming voice")

private data class UiState(
    val message: String = "Plug in the BTD 700",
    val ready: Boolean = false,
    val needsPermission: Boolean = false,
    val state: String = "--",
    val mode: Int? = null,
    val codecMask: Int = 0,
)

class MainActivity : ComponentActivity() {
    private lateinit var usbManager: UsbManager
    private lateinit var client: Btd700HidClient
    private var ui by mutableStateOf(UiState())

    // All USB I/O runs one at a time on this dispatcher.
    private val usb = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var transport = TRANSPORT_CLASSIC
    private var pollJob: Job? = null
    private var updateJob: Job? = null
    private var sending = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_USB_PERM -> connect(askPermission = false)
                UsbManager.ACTION_USB_DEVICE_DETACHED -> scope.launch {
                    if (withContext(usb) { client.findDevice() } == null) {
                        withContext(usb) { client.close() }
                        ui = UiState()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(UsbManager::class.java)
        client = Btd700HidClient(usbManager)

        val filter = IntentFilter(ACTION_USB_PERM).apply {
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    // Keep the screen in step with the dongle, only while the app is visible.
    override fun onStart() {
        super.onStart()
        pollJob = scope.launch {
            while (isActive) {
                if (!sending && updateJob?.isActive != true) connect(askPermission = false)
                delay(3000)
            }
        }
    }

    override fun onStop() {
        pollJob?.cancel()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        scope.cancel()
        client.close()
        super.onDestroy()
    }

    private fun connect(askPermission: Boolean) {
        val device = client.findDevice()
        if (device == null) {
            ui = UiState()
            return
        }
        if (!usbManager.hasPermission(device)) {
            ui = UiState(message = "USB permission needed", needsPermission = true)
            if (askPermission) {
                // Mutable so the system can attach the result; explicit so Android 14+ allows it.
                val intent = PendingIntent.getBroadcast(
                    this, 0, Intent(ACTION_USB_PERM).setPackage(packageName),
                    PendingIntent.FLAG_MUTABLE,
                )
                usbManager.requestPermission(device, intent)
            }
            return
        }
        updateJob = scope.launch {
            val opened = withContext(usb) { client.isOpen || client.open(device) }
            if (opened) refresh() else ui = UiState(message = "Could not open the dongle")
        }
    }

    private suspend fun refresh() {
        val next = withContext(usb) {
            val state = client.command(GET_DONGLE_STATE)?.getOrNull(0)?.toInt()
            val audio = client.command(GET_AUDIO_MODE)
            val codec = client.command(GET_CODEC_IN_USE)
            audio?.getOrNull(1)?.toInt()?.takeIf { it != 0 }?.let { transport = it }
            UiState(
                message = if (state == null) "Dongle not responding" else "BTD 700 ready",
                ready = state != null,
                state = state?.let { STATES.getOrNull(it) } ?: "--",
                mode = audio?.getOrNull(0)?.toInt(),
                codecMask = codec?.getOrNull(0)?.toInt()?.and(0xFF) ?: 0,
            )
        }
        if (!sending) ui = next
    }

    private fun send(cmd: Int, vararg args: Int) {
        scope.launch {
            sending = true
            ui = ui.copy(ready = false, message = "Sending…")
            val ok = withContext(usb) { client.command(cmd, *args) != null }
            delay(1000) // the headset needs a moment to renegotiate
            sending = false
            refresh()
            if (!ok) ui = ui.copy(message = "Command failed")
        }
    }

    @Composable
    private fun selectedColors() = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Screen() {
        Column(
            modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(ui.message, style = MaterialTheme.typography.titleMedium)
            Text("Bluetooth: ${ui.state}")

            if (ui.needsPermission) {
                Button(onClick = { connect(askPermission = true) }) { Text("Allow USB") }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MODES.forEach { (label, value) ->
                    FilterChip(
                        selected = ui.mode == value,
                        enabled = ui.ready,
                        onClick = { send(SET_AUDIO_MODE, value, transport) },
                        label = { Text(label) },
                        colors = selectedColors(),
                    )
                }
            }

            HorizontalDivider()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CODECS.forEach { (label, bit) ->
                    FilterChip(
                        selected = ui.codecMask and (1 shl bit) != 0,
                        enabled = ui.ready,
                        onClick = { send(SET_CODEC, 1 shl bit) },
                        label = { Text(label) },
                        colors = selectedColors(),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = ui.ready, onClick = { send(SET_BT_CONNECT, 1) }) { Text("Connect") }
                OutlinedButton(enabled = ui.ready, onClick = { send(SET_BT_CONNECT, 0) }) { Text("Disconnect") }
            }
        }
    }
}
