package uz.myai

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var box: KeyStoreBox
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var send: Button
    private var tts: TextToSpeech? = null
    private var canSpeak = false
    private val history = JSONArray()
    private val prefs by lazy { getSharedPreferences("cfg", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = KeyStoreBox(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        log = TextView(this).apply { textSize = 17f; setPadding(32, 32, 32, 32); setTextIsSelectable(true) }
        scroll = ScrollView(this).apply { addView(log) }
        input = EditText(this).apply { hint = "Xabar yozing"; maxLines = 4 }
        send = button("Yuborish") { submit(input.text.toString()) }
        val row = LinearLayout(this).apply {
            addView(button("Gapirish") { listen() }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(send, LinearLayout.LayoutParams(0, -2, 1f))
            addView(button("Jim") { tts?.stop() }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(button("Sozlamalar") { settings() })
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(input)
        root.addView(row)
        setContentView(root)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                canSpeak = (tts?.setLanguage(Locale("uz", "UZ")) ?: -2) >= TextToSpeech.LANG_AVAILABLE
            }
            if (!canSpeak) add("Eslatma", "Telefonda o'zbekcha ovoz topilmadi, javoblar matnda chiqadi.")
        }
        if (box.load().isEmpty()) settings()
    }

    private fun button(label: String, action: () -> Unit) =
        Button(this).apply { text = label; setOnClickListener { action() } }

    private fun add(who: String, text: String) {
        log.append("$who: $text\n\n")
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun message(role: String, text: String) =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun submit(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || !send.isEnabled) return
        val key = box.load()
        if (key.isEmpty()) return settings()
        input.setText("")
        send.isEnabled = false
        add("Siz", text)
        history.put(message("user", text))
        val snapshot = JSONArray(history.toString())
        val model = prefs.getString("model", "gemini-3.8-flash")!!
        thread {
            val result = runCatching { Gemini.ask(key, model, snapshot) }
            runOnUiThread {
                send.isEnabled = true
                result.onSuccess {
                    history.put(message("model", it))
                    add("AI", it)
                    if (canSpeak) tts?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "reply")
                }.onFailure {
                    history.remove(history.length() - 1)
                    input.setText(text)
                    add("Xato", it.message ?: "Noma'lum xato")
                }
            }
        }
    }

    private fun listen() {
        tts?.stop()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
        runCatching { startActivityForResult(intent, 1) }
            .onFailure { add("Xato", "Ovoz tanish xizmati topilmadi (Google ilovasini o'rnating).") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 1 && resultCode == RESULT_OK) {
            data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { submit(it) }
        }
    }

    private fun settings() {
        val key = EditText(this).apply { hint = "Gemini API kaliti (bo'sh qolsa, o'zgarmaydi)"; inputType = 129 }
        val model = EditText(this).apply { setText(prefs.getString("model", "gemini-3.8-flash")) }
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 0)
            addView(key)
            addView(model)
        }
        AlertDialog.Builder(this).setTitle("Sozlamalar").setView(view)
            .setPositiveButton("Saqlash") { _, _ ->
                if (key.text.isNotBlank()) box.save(key.text.toString().trim())
                prefs.edit().putString("model", model.text.toString().trim()).apply()
            }
            .setNegativeButton("Bekor", null).show()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
