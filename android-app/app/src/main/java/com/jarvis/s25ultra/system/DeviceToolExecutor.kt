package com.jarvis.s25ultra.system

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.jarvis.s25ultra.data.AiConfigRepository
import com.jarvis.s25ultra.data.TimetableEngine
import com.jarvis.s25ultra.model.DeviceTelemetry
import com.jarvis.s25ultra.model.MemoryCategory
import com.jarvis.s25ultra.model.TimetableSlot
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeviceToolExecutor(
    private val context: Context,
    private val configRepository: AiConfigRepository,
    private val sensorCore: RobotSensorCore? = null
) {
    private val timetableEngine = TimetableEngine(configRepository)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    fun readTelemetry(): DeviceTelemetry {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val charging = bm.isCharging

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val net = when {
            caps == null -> "OFFLINE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WI-FI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "5G/CELL"
            else -> "ONLINE"
        }

        return DeviceTelemetry(
            batteryPercent = pct,
            isCharging = charging,
            networkType = net,
            deviceModel = Build.MODEL ?: "Galaxy S25 Ultra",
            accessibilityActive = JarvisAccessibilityService.isConnected()
        )
    }

    fun executeTool(name: String, args: JSONObject): String {
        return runCatching {
            when (name) {
                "open_app" -> openApp(args.optString("app_name"))
                "toggle_flashlight" -> toggleFlashlight(args.optBoolean("enabled", true))
                "set_alarm" -> setAlarm(
                    args.optInt("hour", 8),
                    args.optInt("minute", 0),
                    args.optString("label", "Jarvis Alarm")
                )
                "set_timer" -> setTimer(
                    args.optInt("seconds", 60),
                    args.optString("label", "Jarvis Timer")
                )
                "make_call" -> makeCall(args.optString("phone_number"))
                "send_whatsapp" -> sendWhatsApp(
                    args.optString("phone_number"),
                    args.optString("message")
                )
                "send_sms" -> sendSms(
                    args.optString("phone_number"),
                    args.optString("message")
                )
                "open_system_settings" -> openSystemSettings(args.optString("panel"))
                "navigate_maps" -> navigateMaps(args.optString("destination"))
                "play_media" -> playMedia(args.optString("query"))
                "system_action" -> performSystemAction(args.optString("action"))
                "get_device_status" -> getDeviceStatus()
                "find_contact" -> findContact(args.optString("name"))
                "control_media" -> controlMedia(args.optString("command"))
                "adjust_volume" -> adjustVolume(args.optString("direction"), args.optInt("level_percent", -1))
                "open_url" -> openUrl(args.optString("url"))
                "send_email" -> sendEmail(
                    args.optString("to"),
                    args.optString("subject"),
                    args.optString("body")
                )
                "create_calendar_event" -> createCalendarEvent(
                    args.optString("title"),
                    args.optString("description"),
                    args.optString("location")
                )
                "copy_clipboard" -> copyToClipboard(args.optString("text"))
                "read_screen" -> readScreen()
                "tap_screen_text" -> tapScreenText(args.optString("text"))
                "type_on_screen" -> typeOnScreen(args.optString("text"))
                "scroll_screen" -> scrollScreen(args.optString("direction"))
                "set_ringer_mode" -> setRingerMode(args.optString("mode"))
                "open_camera_mode" -> openCameraMode(args.optString("mode"))
                "list_installed_apps" -> listInstalledApps(args.optString("filter"))
                "manage_timetable" -> {
                    val action = args.optString("action", "LIST").uppercase(Locale.ROOT)
                    if (action == "ADD") {
                        val slot = TimetableSlot(
                            hour = args.optInt("hour", 8).coerceIn(0, 23),
                            minute = args.optInt("minute", 0).coerceIn(0, 59),
                            title = args.optString("title", "Routine Task")
                        )
                        configRepository.addOrUpdateTimetableSlot(slot)
                        "Added %02d:%02d — %s to timetable.".format(slot.hour, slot.minute, slot.title)
                    } else {
                        timetableEngine.formatTimetable()
                    }
                }
                "search_web" -> searchWeb(args.optString("query"))
                "remember_fact" -> {
                    val key = args.optString("key")
                    val value = args.optString("value")
                    val cat = runCatching {
                        MemoryCategory.valueOf(args.optString("category", "PERSONAL").uppercase())
                    }.getOrDefault(MemoryCategory.PERSONAL)
                    val importance = args.optInt("importance", 3)
                    configRepository.saveMemoryFact(key, value, cat, importance)
                    "Saved to Jay Sir's personal memory vault: [$key] = $value"
                }
                "recall_memory" -> configRepository.getMemorySummary()
                else -> "Unknown tool: $name"
            }
        }.getOrElse { err ->
            "Tool '$name' failed: ${err.message ?: "unknown error"}"
        }
    }

    fun tryLocalFallbackCommand(prompt: String): String? {
        val original = prompt.trim()
        val lower = original.lowercase(Locale.ROOT)

        timetableEngine.tryHandleTimetableCommand(original)?.let { return it }

        // Exact math expression evaluation
        val mathMatch = Regex("^(?:calculate|calc|solve|kitna hoga|hisab)?\\s*([0-9]+(?:\\.[0-9]+)?\\s*[+\\-*/x×÷]\\s*[0-9]+(?:\\.[0-9]+)?(?:\\s*[+\\-*/x×÷]\\s*[0-9]+(?:\\.[0-9]+)?)*)\\s*\\??$", RegexOption.IGNORE_CASE).find(original)
        if (mathMatch != null) {
            val expr = mathMatch.groupValues[1].replace('x', '*').replace('×', '*').replace('÷', '/')
            val ans = evalSimpleMath(expr)
            if (ans != null) return "Calculation result: $ans"
        }

        // Volume percentage (e.g. "volume 70%", "awaaz 50 percent")
        Regex("(?:volume|awaaz|awaz|sound).*?(\\d{1,3})\\s*(?:%|percent)?").find(lower)?.let { m ->
            val pct = m.groupValues[1].toIntOrNull()
            if (pct != null && pct in 0..100) return adjustVolume("", pct)
        }

        // Dynamic timer (e.g. "set timer for 10 minutes", "5 minute ka timer", "30 sec timer")
        Regex("timer.*?(\\d+)\\s*(sec|second|seconds|min|minute|minutes|hr|hour|hours)|(\\d+)\\s*(sec|second|seconds|min|minute|minutes|hr|hour|hours).*?timer").find(lower)?.let { m ->
            val num = (m.groupValues[1].ifBlank { m.groupValues[3] }).toIntOrNull()
            val unit = m.groupValues[2].ifBlank { m.groupValues[4] }
            if (num != null && num > 0) {
                val secs = when {
                    unit.startsWith("hr") || unit.startsWith("hour") -> num * 3600
                    unit.startsWith("min") -> num * 60
                    else -> num
                }
                return setTimer(secs, "Jarvis Timer")
            }
        }

        // Dynamic alarm (e.g. "alarm 7:30", "subah 6 baje alarm", "alarm for 18:45")
        if ("alarm" in lower) {
            Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje)?").find(lower)?.let { m ->
                var hr = m.groupValues[1].toIntOrNull() ?: 8
                val min = m.groupValues[2].toIntOrNull() ?: 0
                val ampm = m.groupValues[3]
                if (ampm == "pm" && hr < 12) hr += 12
                if (ampm == "am" && hr == 12) hr = 0
                if ("shaam" in lower || "raat" in lower) {
                    if (hr in 1..11) hr += 12
                }
                return setAlarm(hr, min, "Jarvis Alarm")
            }
        }

        // Dynamic call by number or contact name (English + Hinglish + Hindi)
        Regex("^(?:please\\s+|can you\\s+)?(?:call|dial|ring|phone lagao|phone karo|call karo|call krdo|call laga do)\\s+(.+)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            val target = m.groupValues[1].replace(Regex("(?i)\\b(ko|please)\\b$"), "").trim()
            return callByNameOrNumber(target)
        }
        Regex("^(.+?)\\s+ko\\s+(?:call|phone)\\s+(?:karo|krdo|lagao|laga do|karna)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            val target = m.groupValues[1].trim()
            return callByNameOrNumber(target)
        }

        // Dynamic navigation
        Regex("^(?:navigate to|maps to|directions to|rasta dikhao)\\s+(.+)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            return navigateMaps(m.groupValues[1].trim())
        }

        // Dynamic YouTube/media play
        Regex("^(?:play|youtube|gaana bajao|song bajao|play song)\\s+(.+)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            val q = m.groupValues[1].trim()
            if (q.isNotBlank() && q.lowercase() !in listOf("music", "song", "gaana", "media")) {
                return playMedia(q)
            }
        }

        // Dynamic tap / type via Accessibility
        Regex("^(?:tap|click|press)\\s+(.+)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            return tapScreenText(m.groupValues[1].trim())
        }
        Regex("^(.+?)\\s+(?:par tap karo|dabao)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            return tapScreenText(m.groupValues[1].trim())
        }
        Regex("^(?:type|likho)\\s+(.+)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            return typeOnScreen(m.groupValues[1].trim())
        }

        // Dynamic "open <any app>" or "<any app> kholo"
        Regex("^(?:open|launch|start)\\s+([a-zA-Z0-9 ._+-]{2,32})$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.lowercase() == "settings") return openSystemSettings("main")
            return openApp(target)
        }
        Regex("^([a-zA-Z0-9 ._+-]{2,32})\\s+(?:kholo|open karo|chalu karo)$", RegexOption.IGNORE_CASE).find(original)?.let { m ->
            val target = m.groupValues[1].trim()
            if ("flashlight" !in target.lowercase() && "torch" !in target.lowercase()) {
                if (target.lowercase() == "settings") return openSystemSettings("main")
                return openApp(target)
            }
        }

        return when {
            ("flashlight" in lower || "torch" in lower || "light" in lower) &&
                ("on" in lower || "chalu" in lower || "jalao" in lower || "enable" in lower || "kholo" in lower) ->
                toggleFlashlight(true)
            ("flashlight" in lower || "torch" in lower || "light" in lower) &&
                ("off" in lower || "band" in lower || "bujhao" in lower || "disable" in lower) ->
                toggleFlashlight(false)
            "battery" in lower || "device status" in lower || "storage" in lower || "halat" in lower || "diagnostics" in lower || "ram" in lower ->
                getDeviceStatus()
            "briefing" in lower || "aaj ka brief" in lower || "daily brief" in lower ->
                buildMorningBriefing()
            "study mode" in lower -> {
                setRingerMode("VIBRATE")
                setTimer(3000, "Study Focus 50m")
                "Study Mode activated: Phone vibrate par kar diya aur 50 minute ka focus timer set kar diya hai."
            }
            "sleep mode" in lower -> {
                setRingerMode("SILENT")
                "Sleep Mode activated: Phone silent kar diya hai. Aaram se so jaao!"
            }
            "read screen" in lower || "screen padho" in lower || "screen pe kya" in lower -> readScreen()
            "screenshot" in lower || "screen shot" in lower -> performSystemAction("SCREENSHOT")
            "lock screen" in lower || "phone lock" in lower || "screen band" in lower ->
                performSystemAction("LOCK_SCREEN")
            "go home" in lower || "home screen" in lower || "ghar jao" in lower ->
                performSystemAction("HOME")
            "go back" in lower || "wapas" in lower || "piche" in lower ->
                performSystemAction("BACK")
            "notification" in lower -> performSystemAction("NOTIFICATIONS")
            "quick settings" in lower -> performSystemAction("QUICK_SETTINGS")
            "scroll down" in lower || "niche karo" in lower -> scrollScreen("DOWN")
            "scroll up" in lower || "upar karo" in lower -> scrollScreen("UP")
            "silent" in lower -> setRingerMode("SILENT")
            "vibrate" in lower -> setRingerMode("VIBRATE")
            "ring" in lower && "mode" in lower -> setRingerMode("NORMAL")
            "pause" in lower && ("music" in lower || "gaana" in lower || "song" in lower || "video" in lower) ->
                controlMedia("PAUSE")
            ("play" in lower || "resume" in lower || "chalu" in lower) &&
                ("music" in lower || "gaana" in lower || "song" in lower) -> controlMedia("PLAY")
            "next" in lower && ("song" in lower || "gaana" in lower || "track" in lower) ->
                controlMedia("NEXT")
            "volume up" in lower || "awaaz badhao" in lower || "awaz badhao" in lower ->
                adjustVolume("UP", -1)
            "volume down" in lower || "awaaz kam" in lower || "awaz kam" in lower ->
                adjustVolume("DOWN", -1)
            "mute" in lower || "awaaz band" in lower -> adjustVolume("MUTE", -1)
            else -> null
        }
    }

    private fun callByNameOrNumber(target: String): String {
        val digits = target.filter { it.isDigit() || it == '+' }
        if (digits.length >= 6) return makeCall(digits)
        val contactResult = findContact(target)
        val firstNumber = Regex(":\\s*([+0-9\\- ()]{6,})").find(contactResult)?.groupValues?.get(1)
        return if (!firstNumber.isNullOrBlank()) {
            makeCall(firstNumber)
        } else {
            contactResult
        }
    }

    private fun evalSimpleMath(expr: String): String? {
        return runCatching {
            val tokens = Regex("(\\d+(?:\\.\\d+)?|[+\\-*/])").findAll(expr).map { it.value }.toList()
            if (tokens.isEmpty()) return null
            val nums = mutableListOf<Double>()
            val ops = mutableListOf<String>()
            for (t in tokens) {
                val d = t.toDoubleOrNull()
                if (d != null) {
                    if (ops.isNotEmpty() && (ops.last() == "*" || ops.last() == "/")) {
                        val op = ops.removeAt(ops.lastIndex)
                        val prev = nums.removeAt(nums.lastIndex)
                        nums.add(if (op == "*") prev * d else prev / d)
                    } else {
                        nums.add(d)
                    }
                } else {
                    ops.add(t)
                }
            }
            var total = nums[0]
            for (i in ops.indices) {
                total = if (ops[i] == "+") total + nums[i + 1] else total - nums[i + 1]
            }
            if (total % 1.0 == 0.0) total.toLong().toString() else "%.4f".format(total).trimEnd('0').trimEnd('.')
        }.getOrNull()
    }

    private fun openApp(appName: String): String {
        if (appName.isBlank()) return "App name cannot be empty."
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(launcherIntent, 0)
        val target = appName.lowercase(Locale.ROOT).trim()

        val bestMatch = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.ROOT) == target
        } ?: apps.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase(Locale.ROOT)
            val pkg = it.activityInfo.packageName.lowercase(Locale.ROOT)
            target in label || target in pkg
        }

        if (bestMatch == null) {
            return "Could not find an installed app matching '$appName'."
        }

        val launch = pm.getLaunchIntentForPackage(bestMatch.activityInfo.packageName)
            ?: return "App '${bestMatch.loadLabel(pm)}' has no launchable activity."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return "Launched ${bestMatch.loadLabel(pm)}."
    }

    private fun toggleFlashlight(enabled: Boolean): String {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val lensFacing = chars.get(CameraCharacteristics.LENS_FACING)
            hasFlash && lensFacing == CameraCharacteristics.LENS_FACING_BACK
        } ?: cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "No hardware flashlight found on this device."

        cm.setTorchMode(cameraId, enabled)
        return if (enabled) "Flashlight turned ON." else "Flashlight turned OFF."
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Alarm intent opened for %02d:%02d (%s).".format(hour, minute, label)
    }

    private fun setTimer(seconds: Int, label: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Timer set for $seconds seconds ($label)."
    }

    private fun makeCall(phoneNumber: String): String {
        val clean = phoneNumber.trim()
        if (clean.isEmpty()) return "Phone number is required."
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return if (hasCallPerm) "Calling $clean now." else "Opened dialer for $clean (grant Call permission for instant calling)."
    }

    private fun sendWhatsApp(phoneNumber: String, message: String): String {
        val digits = phoneNumber.filter { it.isDigit() }
        val encoded = URLEncoder.encode(message, "UTF-8")
        val url = if (digits.isNotEmpty()) {
            "https://wa.me/$digits?text=$encoded"
        } else {
            "https://wa.me/?text=$encoded"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened WhatsApp compose screen."
    }

    private fun sendSms(phoneNumber: String, message: String): String {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phoneNumber)}")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened SMS composer for $phoneNumber."
    }

    private fun openSystemSettings(panel: String): String {
        val action = when (panel.lowercase(Locale.ROOT)) {
            "wifi", "wi-fi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_WIFI
            } else {
                Settings.ACTION_WIFI_SETTINGS
            }
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "volume", "sound" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_VOLUME
            } else {
                Settings.ACTION_SOUND_SETTINGS
            }
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "assistant" -> Settings.ACTION_VOICE_INPUT_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return "Opened system settings panel: $panel."
    }

    private fun navigateMaps(destination: String): String {
        if (destination.isBlank()) return "Destination is required."
        val uri = Uri.parse("google.navigation:q=${Uri.encode(destination)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Launched Maps navigation to $destination."
    }

    private fun playMedia(query: String): String {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened media search for '$query'."
    }

    private fun performSystemAction(action: String): String {
        val svc = JarvisAccessibilityService.instance
        if (svc == null) {
            openSystemSettings("accessibility")
            return "J.A.R.V.I.S. Device Control Accessibility Service is not enabled yet. Opened Accessibility Settings so you can toggle it on."
        }
        val ok = svc.performSystemAction(action)
        return if (ok) "Executed system action: $action." else "System action '$action' failed or is unsupported."
    }

    private fun getDeviceStatus(): String {
        val t = readTelemetry()
        val stat = StatFs(Environment.getDataDirectory().path)
        val availGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)
        val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)
        val hwDiag = sensorCore?.readFullHardwareDiagnostics().orEmpty()
        val time = SimpleDateFormat("EEE, MMM d yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        return buildString {
            append("${t.deviceModel} | Battery: ${t.batteryPercent}% (${if (t.isCharging) "Charging" else "On Battery"})")
            append(" | Storage: ${availGb}GB/${totalGb}GB | Network: ${t.networkType}")
            if (hwDiag.isNotBlank()) append(" | $hwDiag")
            append(" | Time: $time")
        }
    }

    private fun buildMorningBriefing(): String {
        val status = getDeviceStatus()
        val tt = timetableEngine.formatTimetable()
        return "Daily Robot Briefing:\n$status\n\nTimetable:\n$tt"
    }

    private fun readScreen(): String {
        val svc = JarvisAccessibilityService.instance
            ?: return "Accessibility Service not enabled. Ask Jay Sir to enable Device Control Accessibility in Settings."
        return svc.readVisibleScreenText()
    }

    private fun tapScreenText(text: String): String {
        val svc = JarvisAccessibilityService.instance
            ?: return "Accessibility Service not enabled."
        if (text.isBlank()) return "Target text cannot be empty."
        return if (svc.clickByText(text)) {
            "Tapped '$text' on screen."
        } else {
            "Could not find clickable element matching '$text' on current screen."
        }
    }

    private fun typeOnScreen(text: String): String {
        val svc = JarvisAccessibilityService.instance
            ?: return "Accessibility Service not enabled."
        return if (svc.typeTextIntoFocused(text)) {
            "Typed '$text' into active input field."
        } else {
            "No focused editable text field found on screen."
        }
    }

    private fun scrollScreen(direction: String): String {
        val svc = JarvisAccessibilityService.instance
            ?: return "Accessibility Service not enabled."
        return if (svc.scrollDirection(direction)) {
            "Scrolled screen $direction."
        } else {
            "Scroll '$direction' failed."
        }
    }

    private fun setRingerMode(mode: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return runCatching {
            when (mode.uppercase(Locale.ROOT)) {
                "SILENT" -> am.ringerMode = AudioManager.RINGER_MODE_SILENT
                "VIBRATE" -> am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                "NORMAL", "RING" -> am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                else -> return "Use SILENT, VIBRATE, or NORMAL."
            }
            "Phone ringer mode set to $mode."
        }.getOrElse {
            openSystemSettings("volume")
            "Opened Sound panel (Do Not Disturb permission needed for silent toggle)."
        }
    }

    private fun openCameraMode(mode: String): String {
        val action = if (mode.equals("VIDEO", ignoreCase = true)) {
            MediaStore.ACTION_VIDEO_CAPTURE
        } else {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return "Opened S25 Ultra Camera ($mode mode)."
    }

    private fun listInstalledApps(filter: String): String {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val apps = pm.queryIntentActivities(launcherIntent, 0)
            .map { it.loadLabel(pm).toString() }
            .distinct()
            .filter { filter.isBlank() || it.contains(filter, ignoreCase = true) }
            .sorted()
            .take(30)
        return if (apps.isEmpty()) "No matching apps found." else apps.joinToString(", ")
    }

    private fun findContact(nameQuery: String): String {
        if (nameQuery.isBlank()) return "Contact name is required."
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return "READ_CONTACTS permission is not granted yet."

        val matches = mutableListOf<String>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%${nameQuery.trim()}%")
        context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            while (cursor.moveToNext() && matches.size < 5) {
                val name = cursor.getString(0) ?: "Unknown"
                val number = cursor.getString(1) ?: ""
                matches.add("$name: $number")
            }
        }
        return if (matches.isEmpty()) {
            "No contacts found matching '$nameQuery'."
        } else {
            matches.joinToString("\n")
        }
    }

    private fun controlMedia(command: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (command.uppercase(Locale.ROOT)) {
            "PLAY" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "PAUSE" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "TOGGLE", "PLAY_PAUSE" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "NEXT" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "PREVIOUS", "PREV" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "STOP" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return "Unsupported media command '$command'. Use PLAY, PAUSE, TOGGLE, NEXT, PREVIOUS, or STOP."
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return "Dispatched media command: $command."
    }

    private fun adjustVolume(direction: String, levelPercent: Int): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        if (levelPercent in 0..100) {
            val max = am.getStreamMaxVolume(stream)
            val target = (max * (levelPercent / 100f)).toInt().coerceIn(0, max)
            am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
            return "Media volume set to $levelPercent%."
        }
        when (direction.uppercase(Locale.ROOT)) {
            "UP" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "DOWN" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "MUTE" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            "UNMUTE" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            else -> return "Specify direction UP, DOWN, MUTE, UNMUTE, or level_percent (0-100)."
        }
        return "Adjusted media volume ($direction)."
    }

    private fun openUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return "URL cannot be empty."
        val finalUrl = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened $finalUrl in browser."
    }

    private fun sendEmail(to: String, subject: String, body: String): String {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:${Uri.encode(to)}")
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened email composer for '$to'."
    }

    private fun createCalendarEvent(title: String, description: String, location: String): String {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Jarvis Event" })
            if (description.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, description)
            if (location.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, location)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened calendar event creator for '$title'."
    }

    private fun copyToClipboard(text: String): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("J.A.R.V.I.S.", text))
        return "Copied text to S25 Ultra clipboard."
    }

    fun searchWeb(query: String): String {
        if (query.isBlank()) return "Search query cannot be empty."
        val encoded = URLEncoder.encode(query, "UTF-8")
        val ddgReq = Request.Builder()
            .url("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
            .header("User-Agent", "EnidS25Ultra/2.2")
            .build()

        val results = mutableListOf<String>()
        runCatching {
            httpClient.newCall(ddgReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.isNotBlank()) {
                    val json = JSONObject(body)
                    val abstractText = json.optString("AbstractText")
                    if (abstractText.isNotBlank()) results.add(abstractText)
                    val answer = json.optString("Answer")
                    if (answer.isNotBlank()) results.add(answer)
                    val related = json.optJSONArray("RelatedTopics")
                    if (results.isEmpty() && related != null) {
                        for (i in 0 until minOf(2, related.length())) {
                            val item = related.optJSONObject(i)
                            val text = item?.optString("Text").orEmpty()
                            if (text.isNotBlank()) results.add(text)
                        }
                    }
                }
            }
        }

        if (results.isEmpty()) {
            val hasHindi = query.any { it in '\u0900'..'\u097F' }
            val langs = if (hasHindi) listOf("hi", "en") else listOf("en", "hi")
            for (lang in langs) {
                val extract = searchWikipediaTopExtract(lang, query)
                if (!extract.isNullOrBlank()) {
                    results.add(extract)
                    break
                }
            }
        }

        return if (results.isNotEmpty()) {
            results.joinToString("\n").take(900)
        } else {
            "No instant web abstract found for '$query'."
        }
    }

    private fun searchWikipediaTopExtract(lang: String, query: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=1&format=json"
            val req = Request.Builder().url(searchUrl).header("User-Agent", "EnidS25Ultra/2.2").build()
            val topTitle = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val arr = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("query")
                    ?.optJSONArray("search")
                if (arr != null && arr.length() > 0) arr.getJSONObject(0).optString("title") else null
            }
            if (topTitle.isNullOrBlank()) return null

            val summaryUrl = "https://$lang.wikipedia.org/api/rest_v1/page/summary/${URLEncoder.encode(topTitle.replace(' ', '_'), "UTF-8")}"
            val sumReq = Request.Builder().url(summaryUrl).header("User-Agent", "EnidS25Ultra/2.2").build()
            httpClient.newCall(sumReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                JSONObject(resp.body?.string().orEmpty()).optString("extract").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    companion object {
        fun buildOpenAiToolsArray(): JSONArray {
            return JSONArray().apply {
                put(tool("open_app", "Open any installed app on the Samsung S25 Ultra", mapOf("app_name" to "Name of the app, e.g. WhatsApp, Camera, YouTube"), listOf("app_name")))
                put(tool("toggle_flashlight", "Turn the rear camera flashlight on or off", mapOf("enabled" to "boolean:true or false"), listOf("enabled")))
                put(tool("set_alarm", "Set an alarm at a specific 24h hour and minute", mapOf("hour" to "integer:0-23", "minute" to "integer:0-59", "label" to "Alarm label"), listOf("hour", "minute")))
                put(tool("set_timer", "Start a countdown timer in seconds", mapOf("seconds" to "integer:Duration in seconds", "label" to "Timer label"), listOf("seconds")))
                put(tool("make_call", "Dial or call a phone number", mapOf("phone_number" to "Phone number to call"), listOf("phone_number")))
                put(tool("send_whatsapp", "Send a WhatsApp message", mapOf("phone_number" to "Phone number with country code (optional)", "message" to "Message text"), listOf("message")))
                put(tool("send_sms", "Compose an SMS message", mapOf("phone_number" to "Recipient number", "message" to "SMS body"), listOf("phone_number", "message")))
                put(tool("open_system_settings", "Open Android system settings panel (wifi, bluetooth, volume, display, battery, accessibility, assistant, main)", mapOf("panel" to "Settings panel name"), listOf("panel")))
                put(tool("navigate_maps", "Start turn-by-turn navigation in Maps", mapOf("destination" to "Address or place name"), listOf("destination")))
                put(tool("play_media", "Search or play music/video on YouTube", mapOf("query" to "Song or video query"), listOf("query")))
                put(tool("system_action", "Perform system action via Accessibility Service: HOME, BACK, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT, LOCK_SCREEN", mapOf("action" to "Action name"), listOf("action")))
                put(tool("get_device_status", "Get current battery, charging state, network type, time, and accessibility status", emptyMap(), emptyList()))
                put(tool("find_contact", "Search phone contacts by name to retrieve phone numbers", mapOf("name" to "Contact name to search"), listOf("name")))
                put(tool("control_media", "Control active music/video playback (PLAY, PAUSE, TOGGLE, NEXT, PREVIOUS, STOP)", mapOf("command" to "Media control command"), listOf("command")))
                put(tool("adjust_volume", "Adjust device media volume (direction: UP, DOWN, MUTE, UNMUTE or level_percent: 0-100)", mapOf("direction" to "UP, DOWN, MUTE, UNMUTE", "level_percent" to "integer:Optional 0-100 volume level"), emptyList()))
                put(tool("open_url", "Open a website URL in the browser", mapOf("url" to "Website URL"), listOf("url")))
                put(tool("send_email", "Compose an email in the email client", mapOf("to" to "Recipient email", "subject" to "Email subject", "body" to "Email body"), listOf("to", "subject", "body")))
                put(tool("create_calendar_event", "Create a new calendar event", mapOf("title" to "Event title", "description" to "Event notes", "location" to "Event location"), listOf("title")))
                put(tool("copy_clipboard", "Copy text to the device clipboard", mapOf("text" to "Text to copy"), listOf("text")))
                put(tool("read_screen", "Read all visible text currently displayed on the S25 Ultra screen via Accessibility", emptyMap(), emptyList()))
                put(tool("tap_screen_text", "Tap a visible button, link, or item on screen by its text", mapOf("text" to "Visible button or item text"), listOf("text")))
                put(tool("type_on_screen", "Type text into the currently focused input box on screen", mapOf("text" to "Text to enter"), listOf("text")))
                put(tool("scroll_screen", "Scroll the current screen (UP, DOWN, LEFT, RIGHT)", mapOf("direction" to "UP, DOWN, LEFT, or RIGHT"), listOf("direction")))
                put(tool("set_ringer_mode", "Switch phone ringer mode (NORMAL, VIBRATE, SILENT)", mapOf("mode" to "NORMAL, VIBRATE, or SILENT"), listOf("mode")))
                put(tool("open_camera_mode", "Open S25 Ultra Camera in PHOTO or VIDEO mode", mapOf("mode" to "PHOTO or VIDEO"), listOf("mode")))
                put(tool("list_installed_apps", "List installed apps on the S25 Ultra matching an optional filter", mapOf("filter" to "Optional app name filter"), emptyList()))
                put(tool("manage_timetable", "View or add an entry to Jay's daily timetable (action: LIST or ADD)", mapOf("action" to "LIST or ADD", "hour" to "integer:0-23", "minute" to "integer:0-59", "title" to "Task title"), listOf("action")))
                put(tool("search_web", "Search the live web for facts, news, or definitions", mapOf("query" to "Search query"), listOf("query")))
                put(tool("remember_fact", "Save a personal fact, feeling, person, or preference about Jay Sir into long-term memory", mapOf("key" to "Short fact key", "value" to "Fact detail", "category" to "PERSONAL, PREFERENCE, PEOPLE, EMOTION, GOAL, or FACT", "importance" to "integer:1 to 5"), listOf("key", "value")))
                put(tool("recall_memory", "Retrieve all saved memories from Jay Sir's Personal Brain Vault", emptyMap(), emptyList()))
            }
        }

        fun buildGeminiFunctionDeclarations(): JSONArray {
            val openAiTools = buildOpenAiToolsArray()
            val declarations = JSONArray()
            for (i in 0 until openAiTools.length()) {
                val fn = openAiTools.getJSONObject(i).getJSONObject("function")
                declarations.put(fn)
            }
            return declarations
        }

        private fun tool(
            name: String,
            description: String,
            params: Map<String, String>,
            required: List<String>
        ): JSONObject {
            val props = JSONObject()
            for ((k, desc) in params) {
                val (type, cleanDesc) = when {
                    desc.startsWith("boolean:") -> "boolean" to desc.removePrefix("boolean:")
                    desc.startsWith("integer:") -> "integer" to desc.removePrefix("integer:")
                    else -> "string" to desc
                }
                props.put(k, JSONObject().put("type", type).put("description", cleanDesc))
            }
            return JSONObject().put("type", "function").put(
                "function",
                JSONObject()
                    .put("name", name)
                    .put("description", description)
                    .put(
                        "parameters",
                        JSONObject()
                            .put("type", "object")
                            .put("properties", props)
                            .put("required", JSONArray(required))
                    )
            )
        }
    }
}
