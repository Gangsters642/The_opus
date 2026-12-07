package com.jarvis.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.telephony.SmsManager
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

object Tools {

    private const val NO_A11Y =
        "Screen control off hai. Settings > Accessibility > THE UPOS Screen Control on karein."

    private fun a11y() = JarvisAccessibilityService.instance

    fun definitions(): JSONArray = JSONArray().apply {
        put(tool("open_app", "Open an installed app by its name, e.g. WhatsApp, YouTube, Camera.",
            mapOf("app_name" to "string"), listOf("app_name")))
        put(tool("open_url", "Open a web link in the browser.",
            mapOf("url" to "string"), listOf("url")))
        put(tool("web_search", "Search Google for a query.",
            mapOf("query" to "string"), listOf("query")))
        put(tool("dial_number", "Directly call a phone number.",
            mapOf("number" to "string"), listOf("number")))
        put(tool("send_sms", "Send a text message. Confirm with user first.",
            mapOf("number" to "string", "message" to "string"), listOf("number", "message")))
        put(tool("set_alarm", "Set an alarm at a 24-hour time.",
            mapOf("hour" to "integer", "minute" to "integer", "label" to "string"), listOf("hour", "minute")))
        put(tool("set_timer", "Start a countdown timer.",
            mapOf("seconds" to "integer", "label" to "string"), listOf("seconds")))
        put(tool("set_volume", "Set media volume from 0 to 100.",
            mapOf("level" to "integer"), listOf("level")))
        put(tool("toggle_flashlight", "Turn flashlight on or off.",
            mapOf("on" to "boolean"), listOf("on")))
        put(tool("open_settings", "Open a settings page: wifi, bluetooth, display, battery, apps, location, or main.",
            mapOf("page" to "string"), listOf("page")))
        put(tool("media_control", "Control music playback: play_pause, next, previous.",
            mapOf("action" to "string"), listOf("action")))
        put(tool("get_battery", "Get the battery percentage.", emptyMap(), emptyList()))
        put(tool("read_screen", "Read visible text on the current screen (needs accessibility).",
            emptyMap(), emptyList()))
        put(tool("click_text", "Click the on-screen element containing this text.",
            mapOf("text" to "string"), listOf("text")))
        put(tool("type_text", "Type text into the focused input field.",
            mapOf("text" to "string"), listOf("text")))
        put(tool("scroll", "Scroll the current screen. direction: up or down.",
            mapOf("direction" to "string"), listOf("direction")))
        put(tool("tap", "Tap at screen coordinates in pixels.",
            mapOf("x" to "number", "y" to "number"), listOf("x", "y")))
        put(tool("global_action", "Press a system button: back, home, recents, notifications, quick_settings, screenshot.",
            mapOf("action" to "string"), listOf("action")))
    }

    private fun tool(
        name: String,
        description: String,
        props: Map<String, String>,
        required: List<String>
    ): JSONObject {
        val properties = JSONObject()
        props.forEach { (k, type) -> properties.put(k, JSONObject().put("type", type)) }
        return JSONObject()
            .put("name", name)
            .put("description", description)
            .put("input_schema", JSONObject()
                .put("type", "object")
                .put("properties", properties)
                .put("required", JSONArray(required)))
    }

    fun run(ctx: Context, name: String, i: JSONObject): String = try {
        when (name) {
            "open_app" -> openApp(ctx, i.getString("app_name"))

            "open_url" -> { start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(i.getString("url")))); "Link khol diya" }

            "web_search" -> {
                val q = Uri.encode(i.getString("query"))
                start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")))
                "Search khol di"
            }

            "dial_number" -> {
                start(ctx, Intent(Intent.ACTION_CALL, Uri.parse("tel:${i.getString("number")}")))
                "Call laga di"
            }

            "send_sms" -> {
                @Suppress("DEPRECATION")
                SmsManager.getDefault().sendTextMessage(
                    i.getString("number"), null, i.getString("message"), null, null
                )
                "SMS bhej diya"
            }

            "set_alarm" -> {
                start(ctx, Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, i.getInt("hour"))
                    .putExtra(AlarmClock.EXTRA_MINUTES, i.getInt("minute"))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, i.optString("label", "THE UPOS"))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                "Alarm set ho gaya"
            }

            "set_timer" -> {
                start(ctx, Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, i.getInt("seconds"))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, i.optString("label", "THE UPOS"))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                "Timer start ho gaya"
            }

            "set_volume" -> {
                val am = ctx.getSystemService(AudioManager::class.java)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val level = i.getInt("level").coerceIn(0, 100)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, level * max / 100, 0)
                "Volume $level% par set"
            }

            "toggle_flashlight" -> {
                val cm = ctx.getSystemService(CameraManager::class.java)
                val on = i.getBoolean("on")
                cm.setTorchMode(cm.cameraIdList[0], on)
                "Flashlight ${if (on) "on" else "off"}"
            }

            "open_settings" -> {
                val action = when (i.getString("page")) {
                    "wifi" -> Settings.ACTION_WIFI_SETTINGS
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                    "display" -> Settings.ACTION_DISPLAY_SETTINGS
                    "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                    "apps" -> Settings.ACTION_APPLICATION_SETTINGS
                    "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
                    else -> Settings.ACTION_SETTINGS
                }
                start(ctx, Intent(action))
                "Settings khol di"
            }

            "media_control" -> {
                val code = when (i.getString("action")) {
                    "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                    "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                }
                val am = ctx.getSystemService(AudioManager::class.java)
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                "Media control done"
            }

            "get_battery" -> {
                val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                "Battery ${level * 100 / scale}%"
            }

            "read_screen" -> a11y()?.readScreen() ?: NO_A11Y

            "click_text" -> a11y()?.let {
                if (it.clickText(i.getString("text"))) "Clicked" else "Ye text screen par nahi mila"
            } ?: NO_A11Y

            "type_text" -> a11y()?.let {
                if (it.typeText(i.getString("text"))) "Typed" else "Koi text field focus mein nahi"
            } ?: NO_A11Y

            "scroll" -> a11y()?.let {
                if (it.scroll(i.getString("direction") != "up")) "Scrolled" else "Scrollable area nahi mila"
            } ?: NO_A11Y

            "tap" -> a11y()?.let {
                it.tap(i.getDouble("x").toFloat(), i.getDouble("y").toFloat()); "Tapped"
            } ?: NO_A11Y

            "global_action" -> a11y()?.globalAction(i.getString("action")) ?: NO_A11Y

            else -> "Unknown tool: $name"
        }
    } catch (e: Exception) {
        "Error: ${e.message ?: e.javaClass.simpleName}"
    }

    private fun openApp(ctx: Context, name: String): String {
        val pm = ctx.packageManager
        val apps = pm.getInstalledApplications(0)
        val match = apps.firstOrNull { pm.getApplicationLabel(it).toString().equals(name, true) }
            ?: apps.firstOrNull { pm.getApplicationLabel(it).toString().contains(name, true) }
            ?: return "App nahi mili: $name"
        val launch = pm.getLaunchIntentForPackage(match.packageName)
            ?: return "Ye app launch nahi ho sakti"
        start(ctx, launch)
        return "${pm.getApplicationLabel(match)} khol di"
    }

    private fun start(ctx: Context, intent: Intent) {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
