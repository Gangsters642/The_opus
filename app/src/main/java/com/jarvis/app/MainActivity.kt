package com.jarvis.app

import android.Manifest
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var brain: BrainClient? = null
    private var voice: VoiceClient? = null
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private lateinit var recognizer: SpeechRecognizer
    private lateinit var log: TextView
    private lateinit var scrollView: ScrollView
    private lateinit var input: EditText
    private lateinit var anthropicField: EditText
    private lateinit var elevenField: EditText
    private lateinit var voiceIdField: EditText
    private lateinit var modelField: EditText

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        permissionLauncher.launch(
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS)
        )

        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.let { send(it) }
                }
                override fun onError(error: Int) { addLine("Mic error code: $error") }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale.US
        }

        reloadClients()
        addLine("THE UPOS ready. Settings mein keys daalein, phir bolein ya type karein.")
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }

        anthropicField = EditText(this).apply { hint = "Anthropic API key (brain)" }
        elevenField = EditText(this).apply { hint = "ElevenLabs API key" }
        voiceIdField = EditText(this).apply { hint = "ElevenLabs Voice ID" }
        modelField = EditText(this).apply { hint = "Model (default claude-sonnet-5-5)" }

        listOf(anthropicField, elevenField, voiceIdField, modelField).forEach { root.addView(it) }
        root.addView(Button(this).apply {
            text = "Save Settings"
            setOnClickListener { saveSettings() }
        })

        log = TextView(this).apply { textSize = 15f }
        scrollView = ScrollView(this).apply { addView(log) }
        root.addView(scrollView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        input = EditText(this).apply { hint = "Type ya bolein..." }
        root.addView(input)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(this).apply {
            text = "🎤 Bolo"
            setOnClickListener { listen() }
        })
        row.addView(Button(this).apply {
            text = "Send"
            setOnClickListener {
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) { input.setText(""); send(t) }
            }
        })
        root.addView(row)

        setContentView(root)
        loadFieldsFromStore()
    }

    private fun loadFieldsFromStore() {
        anthropicField.setText(Keys.get(this, Keys.ANTHROPIC))
        elevenField.setText(Keys.get(this, Keys.ELEVEN))
        voiceIdField.setText(Keys.get(this, Keys.VOICE_ID))
        modelField.setText(Keys.get(this, Keys.MODEL))
    }

    private fun saveSettings() {
        Keys.save(this, mapOf(
            Keys.ANTHROPIC to anthropicField.text.toString().trim(),
            Keys.ELEVEN to elevenField.text.toString().trim(),
            Keys.VOICE_ID to voiceIdField.text.toString().trim(),
            Keys.MODEL to modelField.text.toString().trim()
        ))
        reloadClients()
        addLine("Settings save ho gayi.")
    }

    private fun reloadClients() {
        val anth = Keys.get(this, Keys.ANTHROPIC)
        val model = Keys.get(this, Keys.MODEL).ifBlank { "claude-sonnet-5-5" }
        brain = if (anth.isNotBlank()) BrainClient(anth, model) else null

        val eleven = Keys.get(this, Keys.ELEVEN)
        val vid = Keys.get(this, Keys.VOICE_ID)
        voice = if (eleven.isNotBlank() && vid.isNotBlank()) VoiceClient(eleven, vid) else null
    }

    private fun listen() {
        recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        })
    }

    private fun send(text: String) {
        addLine("Aap: $text")
        val b = brain ?: return addLine("Pehle Settings mein Anthropic key daalein.")
        scope.launch {
            try {
                val reply = b.chat(text) { name, input ->
                    addLine("⚙ $name")
                    Tools.run(this@MainActivity, name, input)
                }
                addLine("THE UPOS: $reply")
                speak(reply)
            } catch (e: Exception) {
                addLine("Error: ${e.message}")
            }
        }
    }

    private fun speak(text: String) {
        val v = voice
        if (v == null) { fallbackSpeak(text); return }
        scope.launch {
            try {
                val file: File = v.synthesize(this@MainActivity, text)
                playFile(file)
            } catch (e: Exception) {
                addLine("ElevenLabs error, default voice use ho rahi hai.")
                fallbackSpeak(text)
            }
        }
    }

    private fun playFile(file: File) {
        player?.release()
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            prepare()
            start()
        }
    }

    private fun fallbackSpeak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    private fun addLine(line: String) {
        log.append("$line\n\n")
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        recognizer.destroy()
        player?.release()
        tts?.shutdown()
        scope.coroutineContext[SupervisorJob]?.cancel()
        super.onDestroy()
    }
}
