package com.example.jarvis

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.KeyEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var heardText: TextView
    private lateinit var statusText: TextView
    private lateinit var permBadge: TextView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val io = Executors.newSingleThreadExecutor()

    private val apiEndpoint = BuildConfig.LLM_ENDPOINT
    private val apiKey = BuildConfig.LLM_API_KEY
    private val modelName = BuildConfig.LLM_MODEL

    private val contactMap = mapOf(
            "mom" to "+91 98300 11223",
            "mummy" to "+91 98300 11223",
            "maa" to "+91 98300 11223",
            "ma" to "+91 98300 11223",
            "amma" to "+91 98300 11223",
            "papa" to "+91 98300 44556",
            "dad" to "+91 98300 44556",
            "baba" to "+91 98300 44556",
            "father" to "+91 98300 44556",
            "rahul" to "+91 98745 22334",
            "dost" to "+91 98745 22334",
            "bro" to "+91 98745 22334",
            "priya" to "+91 98312 66778",
            "didi" to "+91 98312 66778",
            "office" to "+91 33 4000 8899",
            "boss" to "+91 33 4000 8899",
            "work" to "+91 33 4000 8899"
    )

    private val systemPrompt = """
        You are Jarvis, a full-control Android voice assistant.
        Understand Hindi, Hinglish, Bangla, Banglish, and English voice commands.
        Return ONLY valid JSON:
        {
          "say": "short reply in user's exact language mix",
          "steps": [
            {
              "action": "open_app|click_text|type_text|scroll|back|home|set_alarm|set_timer|flashlight|open_url|make_call|send_sms|set_volume|set_brightness|toggle_wifi|toggle_bluetooth|open_settings|navigate|play_music|google_search|screenshot|notifications|lock_screen|battery_status|reply",
              "target": "string",
              "text": "optional extra string (sms body / phone)",
              "value": 0,
              "hour": 0,
              "minute": 0,
              "delay_ms": 700
            }
          ]
        }
    """.trimIndent()

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchSpeechRecognizer()
        else statusText.text = "Microphone permission is required for voice commands."
    }

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?: return@registerForActivityResult
            heardText.text = "You: \"$spoken\""
            planAndRun(spoken)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#020617"))
            setPadding(56, 112, 56, 72)
        }

        val title = TextView(this).apply {
            text = "JARVIS"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            letterSpacing = 0.14f
        }
        val subtitle = TextView(this).apply {
            text = "Hindi · Hinglish · Bangla · English Phone Assistant"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 12, 0, 56)
        }

        val speakOrb = Button(this).apply {
            text = "SPEAK"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1D4ED8"))
                setStroke(10, Color.parseColor("#60A5FA"))
            }
            layoutParams = LinearLayout.LayoutParams(340, 340).apply {
                bottomMargin = 56
            }
            setOnClickListener { startVoiceInput() }
        }

        heardText = TextView(this).apply {
            text = "Tap SPEAK and command anything on your phone."
            textSize = 14f
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding(32, 28, 32, 28)
            background = cardBg("#0F172A")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

        statusText = TextView(this).apply {
            text = "Jarvis ready"
            textSize = 14f
            setTextColor(Color.parseColor("#93C5FD"))
            gravity = Gravity.CENTER
            setPadding(32, 28, 32, 28)
            background = cardBg("#0B162C")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 40 }
        }

        permBadge = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        val accBtn = Button(this).apply {
            text = "Enable Accessibility Service"
            setTextColor(Color.WHITE)
            background = cardBg("#1E293B")
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(speakOrb)
        root.addView(heardText)
        root.addView(statusText)
        root.addView(permBadge)
        root.addView(accBtn)

        setContentView(ScrollView(this).apply { addView(root) })

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.forLanguageTag("en-IN")
                ttsReady = true
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val accOk = JarvisAccessibilityService.instance != null
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        permBadge.text = "Mic: ${if (micOk) "OK" else "Off"}  ·  Accessibility: ${if (accOk) "ON" else "OFF"}"
    }

    private fun cardBg(hex: String) = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = 28f
        setStroke(2, Color.parseColor("#1E293B"))
    }

    private fun startVoiceInput() {
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        launchSpeechRecognizer()
    }

    private fun launchSpeechRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf("hi-IN", "bn-BD", "en-IN")
                )
            }
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            statusText.text = "No speech recognition service found on this device."
        }
    }

    private fun planAndRun(userText: String) {
        if (apiKey.isBlank()) {
            speak("Planner backend key is missing from BuildConfig.")
            return
        }
        io.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(apiEndpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    setRequestProperty("Authorization", "Bearer $apiKey")
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                val body = JSONObject().apply {
                    put("model", modelName)
                    put(
                        "messages",
                        JSONArray().apply {
                            put(JSONObject().put("role", "system").put("content", systemPrompt))
                            put(JSONObject().put("role", "user").put("content", userText))
                        }
                    )
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("HTTP $code: $raw")

                val content = JSONObject(raw)
                    .getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content")
                val plan = JSONObject(extractJson(content))
                val say = plan.optString("say", "Done")
                val steps = plan.optJSONArray("steps") ?: JSONArray()

                runOnUiThread { speak(say) }
                for (i in 0 until steps.length()) {
                    val step = steps.getJSONObject(i)
                    val delay = step.optLong("delay_ms", 700L).coerceIn(250L, 4000L)
                    runOnUiThread { executeStep(step) }
                    Thread.sleep(delay)
                }
            } catch (e: Exception) {
                runOnUiThread { speak("Error: ${e.message}") }
            } finally {
                conn?.disconnect()
            }
        }
    }

    private fun executeStep(step: JSONObject) {
        val action = step.optString("action", "reply")
        val target = step.optString("target", "")
        val extraText = step.optString("text", "")
        val value = step.optInt("value", 0)
        val svc = JarvisAccessibilityService.instance

        try {
            when (action) {
                "make_call" -> makeCall(target, extraText)
                "send_sms" -> sendSms(target, extraText)
                "set_volume" -> setMediaVolume(target, value)
                "set_brightness" -> setScreenBrightness(value)
                "toggle_wifi" -> openSettingsSection("wifi")
                "toggle_bluetooth" -> openSettingsSection("bluetooth")
                "open_settings" -> openSettingsSection(target)
                "set_timer" -> startActivity(
                    Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, if (value > 0) value else 300)
                        if (target.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, target)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    }
                )
                "set_alarm" -> startActivity(
                    Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, step.optInt("hour", 7).coerceIn(0, 23))
                        putExtra(AlarmClock.EXTRA_MINUTES, step.optInt("minute", 0).coerceIn(0, 59))
                        if (target.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, target)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    }
                )
                "navigate" -> startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(target)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "play_music" -> controlMusic(target)
                "google_search" -> startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(target)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "battery_status" -> {
                    val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                    val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    speak("Battery $pct percent bachi hai.")
                }
                "screenshot" -> svc?.takeScreenshotCompat()
                "notifications" -> svc?.openNotifications()
                "lock_screen" -> svc?.lockScreenCompat()
                "open_app" -> {
                    val pkg = resolvePackage(target) ?: return
                    if (svc?.openApp(pkg) != true) {
                        packageManager.getLaunchIntentForPackage(pkg)?.let {
                            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(it)
                        }
                    }
                }
                "click_text" -> svc?.clickByText(target)
                "type_text" -> svc?.typeIntoFocused(target)
                "scroll" -> svc?.scrollScreen(target.equals("up", true))
                "back" -> svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                "home" -> svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                "open_url" -> {
                    val uri = Uri.parse(target)
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                "flashlight" -> setFlashlight(target.equals("on", true) || target.equals("true", true))
            }
        } catch (e: Exception) {
            statusText.text = "Action failed ($action): ${e.message}"
        }
    }

    private fun resolvePhone(target: String, fallback: String): String {
        val key = target.trim().lowercase(Locale.ROOT)
        contactMap[key]?.let { return it }
        if (fallback.isNotBlank()) return fallback
        return target.filter { it.isDigit() || it == '+' }
    }

    private fun makeCall(target: String, fallbackNumber: String) {
        val number = resolvePhone(target, fallbackNumber)
        if (number.isBlank()) return
        val hasCall = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val intent = Intent(if (hasCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$number"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun sendSms(target: String, body: String) {
        val number = resolvePhone(target, "")
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun setMediaVolume(target: String, value: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        when {
            target.equals("mute", true) -> am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
            value > 0 -> {
                val lvl = ((value.coerceIn(0, 100) / 100f) * max).toInt()
                am.setStreamVolume(AudioManager.STREAM_MUSIC, lvl, AudioManager.FLAG_SHOW_UI)
            }
            target.equals("down", true) -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            else -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
        }
    }

    private fun setScreenBrightness(value: Int) {
        if (!Settings.System.canWrite(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            return
        }
        val b = ((value.coerceIn(10, 100) / 100f) * 255).toInt()
        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, b)
    }

    private fun openSettingsSection(section: String) {
        val action = when (section.lowercase(Locale.ROOT)) {
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun controlMusic(cmd: String) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val key = when (cmd.lowercase(Locale.ROOT)) {
            "pause", "stop" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            else -> {
                startActivity(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                    putExtra("query", cmd)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                return
            }
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    private fun resolvePackage(name: String): String? {
        val q = name.trim().lowercase(Locale.ROOT)
        val map = mapOf(
            "whatsapp" to "com.whatsapp",
            "youtube" to "com.google.android.youtube",
            "instagram" to "com.instagram.android",
            "camera" to "com.android.camera2",
            "clock" to "com.google.android.deskclock",
            "browser" to "com.android.chrome"
        )
        map[q]?.let { return it }
        val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        return apps.firstOrNull {
            packageManager.getApplicationLabel(it).toString().lowercase(Locale.ROOT).contains(q)
        }?.packageName
    }

    private fun setFlashlight(enabled: Boolean) {
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: run {
            statusText.text = "No camera flash available on this device."
            return
        }
        cm.setTorchMode(camId, enabled)
    }

    private fun speak(text: String) {
        statusText.text = "Jarvis: $text"
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_utt")
        }
    }

    private fun extractJson(s: String): String {
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        return if (start >= 0 && end > start) s.substring(start, end + 1)
        else JSONObject().put("say", s).put("steps", JSONArray()).toString()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        io.shutdown()
        super.onDestroy()
    }
}