package uz.myai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Gemini {
    private const val SYSTEM = "Sen shaxsiy yordamchisan. O'zbek tilida (lotin) qisqa va aniq javob ber; " +
        "foydalanuvchi boshqa tilda yozsa, o'sha tilda. Hozircha telefon, pochta, kalendar va internetga " +
        "ulanmagansan: bajarmagan ishingni bajardim dema. Bilmasang, ochiq ayt."

    fun ask(apiKey: String, model: String, history: JSONArray): String {
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
            .put("contents", history)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val con = url.openConnection() as HttpURLConnection
        try {
            con.requestMethod = "POST"
            con.connectTimeout = 15000
            con.readTimeout = 60000
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json")
            con.setRequestProperty("x-goog-api-key", apiKey)
            con.outputStream.use { it.write(body.toString().toByteArray()) }
            val ok = con.responseCode in 200..299
            val text = (if (ok) con.inputStream else con.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (!ok) error("Server xatosi ${con.responseCode}: ${text.take(300)}")
            val parts = JSONObject(text).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
        } finally {
            con.disconnect()
        }
    }
}
