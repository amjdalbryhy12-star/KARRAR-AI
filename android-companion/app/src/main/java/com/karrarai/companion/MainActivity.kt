package com.karrarai.companion

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var commandInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var chatBox: TextView
    private lateinit var chatScroll: ScrollView
    private lateinit var status: TextView
    private lateinit var sendButton: Button

    private lateinit var userId: String
    private lateinit var sessionId: String

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private val serverUrl =
        "https://karrar-ai-u3fx.onrender.com/android/command"

    private val serverBase =
        "https://karrar-ai-u3fx.onrender.com"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("karrar_ids", MODE_PRIVATE)

        userId = prefs.getString("user_id", null)
            ?: UUID.randomUUID().toString().also {
                prefs.edit().putString("user_id", it).apply()
            }

        sessionId = prefs.getString("session_id", null)
            ?: UUID.randomUUID().toString().also {
                prefs.edit().putString("session_id", it).apply()
            }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 25, 20, 16)
        }

        root.addView(TextView(this).apply {
            text = "🤖 KARRAR AI"
            textSize = 27f
            gravity = Gravity.CENTER
        })

        root.addView(TextView(this).apply {
            text = "مساعدك الذكي متعدد اللغات"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 5, 0, 15)
        })

        status = TextView(this).apply {
            text = "الحالة: جاهز"
            textSize = 14f
        }
        root.addView(status)

        keyInput = EditText(this).apply {
            hint = "مفتاح الاتصال السري"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            maxLines = 1
            setText(
                getSharedPreferences("karrar_prefs", MODE_PRIVATE)
                    .getString("api_key", "")
            )
        }
        root.addView(keyInput, params())

        chatBox = TextView(this).apply {
            text = "KARRAR: مرحباً بك! كيف أستطيع مساعدتك؟"
            textSize = 17f
            setPadding(12, 12, 12, 12)
        }

        chatScroll = ScrollView(this).apply {
            addView(chatBox)
        }

        root.addView(
            chatScroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 12
                bottomMargin = 12
            }
        )

        commandInput = EditText(this).apply {
            hint = "اكتب رسالتك إلى KARRAR..."
            textSize = 16f
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP
        }
        root.addView(commandInput, params())

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        buttons.addView(Button(this).apply {
            text = "🎙 صوت"
            setOnClickListener { startVoiceInput() }
        }, buttonParams())

        sendButton = Button(this).apply {
            text = "إرسال ➤"
            setOnClickListener { sendCommand() }
        }
        buttons.addView(sendButton, buttonParams())

        root.addView(buttons)

        root.addView(Button(this).apply {
            text = "محادثة جديدة"
            setOnClickListener { startNewConversation() }
        })

        root.addView(Button(this).apply {
            text = "إعدادات إمكانية الوصول"
            setOnClickListener {
                startActivity(
                    Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                )
            }
        })

        root.addView(TextView(this).apply {
            text = "☁️ الذاكرة: سحابية عبر KARRAR AI"
            textSize = 13f
            setPadding(0, 10, 0, 0)
        })

        root.addView(TextView(this).apply {
            text = "الحماية: العمليات الحساسة تتطلب موافقتك الصريحة."
            textSize = 12f
            setPadding(0, 8, 0, 0)
        })

        setContentView(root)
        loadHistory()
    }

    private fun params() =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 10 }

    private fun buttonParams() =
        LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1f
        )

    private fun addMessage(sender: String, message: String) {
        chatBox.append("\n\n$sender:\n$message")
        chatScroll.post {
            chatScroll.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun loadHistory() {
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val url = "$serverBase/conversations/$sessionId/messages?user_id=" +
                    URLEncoder.encode(userId, "UTF-8")
                connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 30000
                connection.readTimeout = 60000

                val code = connection.responseCode
                if (code in 200..299) {
                    val response = connection.inputStream.bufferedReader().use { it.readText() }
                    val trimmed = response.trim()
                    val items = when {
                        trimmed.startsWith("[") -> JSONArray(trimmed)
                        trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("messages") ?: JSONArray()
                        else -> JSONArray()
                    }
                    val lines = mutableListOf<Pair<String, String>>()
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val role = obj.optString("role", "")
                        val content = obj.optString("content", "")
                        if (content.isBlank()) continue
                        lines.add((if (role == "user") "أنت" else "KARRAR AI") to content)
                    }
                    if (lines.isNotEmpty()) {
                        handler.post {
                            chatBox.text = ""
                            lines.forEach { (sender, msg) -> addMessage(sender, msg) }
                            status.text = "تم استرجاع المحادثة ✅"
                        }
                    }
                }
            } catch (e: Exception) {
                handler.post { status.text = "تعذر استرجاع المحادثة" }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun startNewConversation() {
        sessionId = UUID.randomUUID().toString()
        getSharedPreferences("karrar_ids", MODE_PRIVATE)
            .edit().putString("session_id", sessionId).apply()
        chatBox.text = "KARRAR: بدأت محادثة جديدة ☁️"
        status.text = "جلسة جديدة جاهزة ✅"
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث إلى KARRAR")
        }
        try {
            startActivityForResult(intent, 100)
        } catch (_: Exception) {
            status.text = "التعرف على الصوت غير متاح"
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val spoken = data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                commandInput.setText(spoken)
                sendCommand()
            }
        }
    }

    private fun sendCommand() {
        val command = commandInput.text.toString().trim()
        val apiKey = keyInput.text.toString().trim()

        if (command.isEmpty()) {
            status.text = "اكتب رسالتك أولاً"
            return
        }
        if (apiKey.isEmpty()) {
            status.text = "أدخل مفتاح الاتصال أولاً"
            return
        }

        getSharedPreferences("karrar_prefs", MODE_PRIVATE)
            .edit().putString("api_key", apiKey).apply()

        commandInput.setText("")
        addMessage("أنت", command)
        status.text = "KARRAR يفكر الآن..."
        sendButton.isEnabled = false

        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(serverUrl).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 120000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connection.setRequestProperty("X-API-Key", apiKey)

                val body = JSONObject()
                    .put("command", command)
                    .put("user_id", userId)
                    .put("session_id", sessionId)
                    .toString()

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }

                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() } ?: ""

                handler.post {
                    try {
                        if (code in 200..299) {
                            val json = JSONObject(response)
                            val answer = json.optString("message", "لم يصل رد من KARRAR.")
                            val returnedSession = json.optString("session_id", "")
                            if (returnedSession.isNotBlank() && returnedSession != sessionId) {
                                sessionId = returnedSession
                                getSharedPreferences("karrar_ids", MODE_PRIVATE)
                                    .edit().putString("session_id", sessionId).apply()
                            }
                            addMessage("KARRAR AI", answer)
                            status.text = "متصل والذاكرة السحابية جاهزة ✅"
                        } else {
                            addMessage("النظام", "حدث خطأ HTTP $code\n$response")
                            status.text = "تعذر إكمال الطلب"
                        }
                    } catch (e: Exception) {
                        addMessage("النظام", "رد السيرفر غير مفهوم: ${e.message}")
                        status.text = "تعذر قراءة الرد"
                    } finally {
                        sendButton.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                handler.post {
                    addMessage("النظام", "تعذر الاتصال: ${e.message}")
                    status.text = "فشل الاتصال"
                    sendButton.isEnabled = true
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            executor.shutdown()
        }
        super.onDestroy()
    }
}
