package com.sameerasw.essentials.ui.lite

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.provider.Settings
import com.sameerasw.essentials.utils.PermissionUtils
import com.sameerasw.essentials.utils.ShellUtils

data class AudioOutputDeviceUi(
    val name: String,
    val typeLabel: String,
    val isUsb: Boolean,
    val isBluetooth: Boolean,
    val sampleRatesLabel: String,
    val encodingsLabel: String,
    val supportsBitPerfect: Boolean,
)

data class AudioThreadInfo(
    val name: String,
    val pathType: String,
    val sampleRateHz: String,
    val halFormat: String,
    val channels: String,
    val frameCount: String,
    val isBitPerfect: Boolean,
)

data class BluetoothCodecSnapshot(
    val connectedDevice: String?,
    val activeCodec: String?,
    val sampleRate: String?,
    val ldacQuality: String?,
)

data class DozeSnapshot(
    val deepState: String,
    val lightState: String,
    val forceIdle: Boolean,
)

data class AudioPowerSnapshot(
    val outputDevices: List<AudioOutputDeviceUi>,
    val flingerThreads: List<AudioThreadInfo>,
    val usbAutoRoutingDisabled: Boolean,
    val btCodec: BluetoothCodecSnapshot,
    val doze: DozeSnapshot,
    val hasShizuku: Boolean,
)

object AudioPowerLabController {
    private val threadHeaderRegex = Regex("""Output thread [^,]+,\s*name\s+([^,]+),\s*tid\s+\d+,\s*type\s+\d+\s*\(([^)]+)\)""")
    private val sampleRateRegex = Regex("""Sample rate:\s*(\d+\s*Hz)""")
    private val halFormatRegex = Regex("""HAL format:\s*0x[0-9a-fA-F]+\s*\(([^)]+)\)""")
    private val channelCountRegex = Regex("""Channel count:\s*(\d+)""")
    private val frameCountRegex = Regex("""Normal frame count:\s*(\d+)""")

    fun loadSnapshot(context: Context): AudioPowerSnapshot {
        val hasShizuku = ShellUtils.hasPermission(context)
        val audioManager = context.getSystemService(AudioManager::class.java)
        val devices = readAudioDevices(audioManager)
        val threads = if (hasShizuku) readAudioFlingerThreads(context) else emptyList()
        val usbRoutingDisabled = isUsbAutoRoutingDisabled(context)
        val bt = if (hasShizuku) readBluetoothCodec(context) else BluetoothCodecSnapshot(null, null, null, null)
        val doze = if (hasShizuku) readDozeState(context) else DozeSnapshot("Requires Shizuku", "—", false)

        return AudioPowerSnapshot(
            outputDevices = devices,
            flingerThreads = threads,
            usbAutoRoutingDisabled = usbRoutingDisabled,
            btCodec = bt,
            doze = doze,
            hasShizuku = hasShizuku,
        )
    }

    private fun readAudioDevices(audioManager: AudioManager?): List<AudioOutputDeviceUi> {
        if (audioManager == null) return emptyList()
        val raw = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return raw
            .filter { dev ->
                dev.type in setOf(
                    AudioDeviceInfo.TYPE_USB_DEVICE,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_USB_ACCESSORY,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                )
            }.map { dev ->
                val isUsb = dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
                val isBt = dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                val typeLabel =
                    when (dev.type) {
                        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB DAC"
                        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
                        AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE Audio"
                        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired"
                        else -> "Built-in speaker"
                    }
                val rates =
                    dev.sampleRates
                        .sorted()
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(" · ") { sr ->
                            if (sr % 1000 == 0) "${sr / 1000} kHz" else "${sr / 1000.0} kHz"
                        } ?: "System default"
                val encodings =
                    dev.encodings
                        .toList()
                        .mapNotNull { enc ->
                            when (enc) {
                                AudioFormat.ENCODING_PCM_16BIT -> "16-bit"
                                AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit"
                                AudioFormat.ENCODING_PCM_32BIT -> "32-bit"
                                AudioFormat.ENCODING_PCM_FLOAT -> "Float"
                                else -> null
                            }
                        }.distinct()
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(" · ") ?: "PCM"

                val bitPerfectSupported =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isUsb) {
                        runCatching {
                            audioManager
                                .getSupportedMixerAttributes(dev)
                                .any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
                        }.getOrDefault(false)
                    } else {
                        false
                    }

                AudioOutputDeviceUi(
                    name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel,
                    typeLabel = typeLabel,
                    isUsb = isUsb,
                    isBluetooth = isBt,
                    sampleRatesLabel = rates,
                    encodingsLabel = encodings,
                    supportsBitPerfect = bitPerfectSupported,
                )
            }.sortedWith(compareByDescending<AudioOutputDeviceUi> { it.isUsb }.thenByDescending { it.isBluetooth })
    }

    private fun readAudioFlingerThreads(context: Context): List<AudioThreadInfo> {
        val raw =
            ShellUtils.runCommandWithOutput(
                context,
                "dumpsys media.audio_flinger | grep -E 'Output thread|Sample rate:|HAL format:|Channel count:|Normal frame count:|BitPerfect'",
                "USB Audio Inspector",
                notifyOnError = false,
            ) ?: return emptyList()

        val threads = mutableListOf<AudioThreadInfo>()
        var name: String? = null
        var pathType = "MIXER"
        var sr = "—"
        var fmt = "—"
        var ch = "2"
        var frames = "—"
        var bitPerfect = false

        fun flush() {
            val n = name ?: return
            threads.add(
                AudioThreadInfo(
                    name = n,
                    pathType = pathType,
                    sampleRateHz = sr,
                    halFormat = fmt.removePrefix("AUDIO_FORMAT_"),
                    channels = "${ch}ch",
                    frameCount = frames,
                    isBitPerfect = bitPerfect || pathType.contains("DIRECT", ignoreCase = true),
                ),
            )
        }

        for (line in raw.lineSequence()) {
            val h = threadHeaderRegex.find(line)
            if (h != null) {
                flush()
                name = h.groupValues[1].trim()
                pathType = h.groupValues[2].trim()
                sr = "—"
                fmt = "—"
                ch = "2"
                frames = "—"
                bitPerfect = false
                continue
            }
            sampleRateRegex.find(line)?.let { sr = it.groupValues[1] }
            halFormatRegex.find(line)?.let { fmt = it.groupValues[1] }
            channelCountRegex.find(line)?.let { ch = it.groupValues[1] }
            frameCountRegex.find(line)?.let { frames = "${it.groupValues[1]} frm" }
            if (line.contains("true", ignoreCase = true) && line.contains("BitPerfect", ignoreCase = true)) {
                bitPerfect = true
            }
        }
        flush()
        return threads.take(6)
    }

    fun isUsbAutoRoutingDisabled(context: Context): Boolean =
        try {
            Settings.Secure.getInt(context.contentResolver, "usb_audio_automatic_routing_disabled", 0) == 1
        } catch (_: Exception) {
            false
        }

    fun setUsbAutoRoutingDisabled(
        context: Context,
        disabled: Boolean,
    ): Boolean {
        val value = if (disabled) 1 else 0
        if (PermissionUtils.canWriteSecureSettings(context)) {
            val ok =
                runCatching {
                    Settings.Secure.putInt(context.contentResolver, "usb_audio_automatic_routing_disabled", value)
                }.getOrDefault(false)
            if (ok) return true
        }
        if (ShellUtils.hasPermission(context)) {
            ShellUtils.runCommand(context, "settings put secure usb_audio_automatic_routing_disabled $value", "USB Audio")
            return true
        }
        return false
    }

    private fun readBluetoothCodec(context: Context): BluetoothCodecSnapshot {
        val raw =
            ShellUtils.runCommandWithOutput(
                context,
                "dumpsys bluetooth_manager | grep -iE 'mActiveDevice:|CodecConfig|codecType:|sampleRate:|codecSpecific1:' | head -n 20",
                "Bluetooth Codec",
                notifyOnError = false,
            ).orEmpty()

        val activeDevice = Regex("""mActiveDevice:\s*([^\n]+)""").find(raw)?.groupValues?.getOrNull(1)?.trim()
        val codec = Regex("""codecType:\s*([A-Za-z0-9_]+)""").find(raw)?.groupValues?.getOrNull(1)?.trim()
        val sr = Regex("""sampleRate:\s*([A-Za-z0-9_]+)""").find(raw)?.groupValues?.getOrNull(1)?.trim()
        val ldacSpec = Regex("""codecSpecific1:\s*(\d+)""").find(raw)?.groupValues?.getOrNull(1)?.trim()
        val ldacLabel =
            when (ldacSpec) {
                "1000" -> "990 kbps (Quality)"
                "1001" -> "660 kbps (Balanced)"
                "1002" -> "330 kbps (Connection)"
                "1003" -> "Best effort (Adaptive)"
                else -> ldacSpec
            }
        return BluetoothCodecSnapshot(
            connectedDevice = activeDevice?.takeIf { it != "null" },
            activeCodec = codec,
            sampleRate = sr,
            ldacQuality = ldacLabel,
        )
    }

    fun setLdacQualityProp(
        context: Context,
        qualityIndex: Int,
    ): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val value =
            when (qualityIndex) {
                0 -> 1000 // 990 kbps
                1 -> 1001 // 660 kbps
                2 -> 1002 // 330 kbps
                else -> 1003 // Adaptive
            }
        ShellUtils.runCommand(context, "setprop persist.bluetooth.a2dp_offload.ldac.quality $value", "LDAC Quality")
        return true
    }

    private fun readDozeState(context: Context): DozeSnapshot {
        val raw =
            ShellUtils.runCommandWithOutput(
                context,
                "dumpsys deviceidle | grep -E 'mState=|mForceIdle=' | head -n 5",
                "Deep Doze",
                notifyOnError = false,
            ).orEmpty()
        val deep = Regex("""mState=([A-Z_]+)""").find(raw)?.groupValues?.getOrNull(1) ?: "UNKNOWN"
        val light = Regex("""mLightState=([A-Z_]+)""").find(raw)?.groupValues?.getOrNull(1) ?: "UNKNOWN"
        val forced = raw.contains("mForceIdle=true")
        return DozeSnapshot(deepState = deep, lightState = light, forceIdle = forced)
    }

    fun forceDeepDoze(context: Context): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "dumpsys deviceidle force-idle", "Deep Doze")
        return true
    }

    fun exitDeepDoze(context: Context): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "dumpsys deviceidle unforce", "Deep Doze")
        return true
    }
}
