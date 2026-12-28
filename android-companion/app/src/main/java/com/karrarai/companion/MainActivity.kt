package com.karrarai.companion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
    private lateinit var chatContainer: LinearLayout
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
            setPadding(dp(16), dp(20), dp(16), dp(12))
            setBackgroundColor(Color.parseColor("#0F172A"))
        }

        root.addView(TextView(this).apply {
            text = "🤖 KARRAR AI"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(4))
        })

        root.addView(TextView(this).apply {
            text = "مساعدك الذكي متعدد اللغات"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, dp(12))
        })

        status = TextView(this).apply {
            text = "الحالة: جاهز"
            textSize = 14f
            setTextColor(Color.parseColor("#E2E8F0"))
            background = roundedBg(Color.parseColor("#1E293B"), 12)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        root.addView(status, params())

        keyInput = EditText(this).apply {
            hint = "مفتاح الاتصال السري"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            maxLines = 1
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            background = roundedBg(Color.parseColor("#1E293B"), 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setText(
                getSharedPreferences("karrar_prefs", MODE_PRIVATE)
                    .getString("api_key", "")
            )
        }
        keyInput.visibility =
            if (keyInput.text.isBlank()) View.VISIBLE else View.GONE
        root.addView(keyInput, params())

        root.addView(Button(this).apply {
            text = "⚙️ إعدادات الاتصال"
            textSize = 14f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#334155"), 12)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                keyInput.visibility =
                    if (keyInput.visibility == View.VISIBLE)
                        View.GONE else View.VISIBLE
            }
        }, params())

        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        chatScroll = ScrollView(this).apply {
            background = roundedBg(Color.parseColor("#1E293B"), 16)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            addView(chatContainer)
        }

        root.addView(
            chatScroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(12)
            }
        )

        commandInput = EditText(this).apply {
            hint = "اكتب رسالتك إلى KARRAR..."
            textSize = 16f
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            background = roundedBg(Color.parseColor("#1E293B"), 14)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        root.addView(commandInput, params())

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        buttons.addView(Button(this).apply {
            text = "🎙 صوت"
            textSize = 16f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#334155"), 14)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { startVoiceInput() }
        }, buttonParams())

        sendButton = Button(this).apply {
            text = "إرسال ➤"
            textSize = 16f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#22C55E"), 14)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { sendCommand() }
        }
        buttons.addView(sendButton, buttonParams())

        root.addView(buttons)

        val secondRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        secondRow.addView(Button(this).apply {
            text = "➕ محادثة جديدة"
            textSize = 14f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#1E293B"), 12)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener { startNewConversation() }
        }, buttonParams())

        secondRow.addView(Button(this).apply {
            text = "♿ إمكانية الوصول"
            textSize = 14f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#1E293B"), 12)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                startActivity(
                    Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                )
            }
        }, buttonParams())

        root.addView(secondRow)

        root.addView(Button(this).apply {
            text = "📋 السجل السحابي"
            textSize = 15f
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#334155"), 12)
            setPadding(0, dp(11), 0, dp(11))
            setOnClickListener { showHistory() }
        }, params())

        root.addView(TextView(this).apply {
            text = "☁️ الذاكرة: سحابية عبر KARRAR AI"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(10), 0, 0)
        })

        root.addView(TextView(this).apply {
            text = "الحماية: العمليات الحساسة تتطلب موافقتك الصريحة."
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(6), 0, 0)
        })

        setContentView(root)
        addMessage("KARRAR AI", "مرحباً بك! كيف أستطيع مساعدتك؟")
        loadHistory()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun roundedBg(color: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
        }
    }

    private fun params() =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }

    private fun buttonParams() =
        LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1f
        ).apply {
            leftMargin = dp(3)
            rightMargin = dp(3)
            bottomMargin = dp(8)
        }

    private fun addMessage(sender: String, message: String) {
        val isUser = sender == "أنت"
        val bubble = TextView(this).apply {
            text = "$sender:\n$message"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = roundedBg(
                Color.parseColor(if (isUser) "#2563EB" else "#334155"),
                16
            )
        }
        val bubbleParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(8)
            if (isUser) {
                gravity = Gravity.END
                leftMargin = dp(56)
                rightMargin = dp(4)
            } else {
                gravity = Gravity.START
                leftMargin = dp(4)
                rightMargin = dp(56)
            }
        }
        bubble.layoutParams = bubbleParams
        chatContainer.addView(bubble)
        chatScroll.post {
            chatScroll.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun openConversation(id: String) {
        sessionId = id
        getSharedPreferences("karrar_ids", MODE_PRIVATE)
            .edit().putString("session_id", sessionId).apply()
        chatContainer.removeAllViews()
        addMessage("KARRAR AI", "جاري فتح المحادثة...")
        loadHistory()
    }

    private fun deleteConversation(id: String) {
        status.text = "جاري حذف المحادثة..."
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val url = "$serverBase/conversations/" +
                    URLEncoder.encode(id, "UTF-8") +
                    "?user_id=" + URLEncoder.encode(userId, "UTF-8")
                connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "DELETE"
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                val code = connection.responseCode
                handler.post {
                    if (code in 200..299) {
                        status.text = "تم حذف المحادثة ✅"
                        if (id == sessionId) {
                            startNewConversation()
                        } else {
                            showHistory()
                        }
                    } else {
                        status.text = "تعذر حذف المحادثة"
                    }
                }
            } catch (e: Exception) {
                handler.post { status.text = "تعذر حذف المحادثة" }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun showHistory() {
        status.text = "جاري تحميل السجل السحابي..."
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val url = "$serverBase/conversations?user_id=" +
                    URLEncoder.encode(userId, "UTF-8")
                connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                val code = connection.responseCode
                val response = if (code in 200..299) {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } else {
                    ""
                }
                val items = try {
                    JSONArray(response.trim())
                } catch (e: Exception) {
                    JSONArray()
                }
                handler.post {
                    if (code !in 200..299) {
                        status.text = "تعذر تحميل السجل"
                    } else if (items.length() == 0) {
                        status.text = "لا توجد محادثات محفوظة"
                    } else {
                        status.text = "تم تحميل السجل ✅"
                        showHistoryDialog(items)
                    }
                }
            } catch (e: Exception) {
                handler.post { status.text = "تعذر تحميل السجل" }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun showHistoryDialog(items: JSONArray) {
        var dialog: AlertDialog? = null
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optString("id", "")
            if (id.isBlank()) continue
            val title = obj.optString("title", "محادثة").ifBlank { "محادثة" }
            val date = obj.optString("created_at", "").take(16).replace("T", " ")
            val count = obj.optInt("message_count", 0)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(Color.parseColor("#1E293B"), 12)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            val titleView = TextView(this).apply {
                text = title + (if (date.isNotBlank()) "\n" + date + " | الرسائل: " + count else "")
                textSize = 15f
                setTextColor(Color.WHITE)
                setOnClickListener {
                    dialog?.dismiss()
                    openConversation(id)
                }
            }
            row.addView(
                titleView,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            val deleteButton = Button(this).apply {
                text = "حذف"
                textSize = 13f
                setTextColor(Color.WHITE)
                background = roundedBg(Color.parseColor("#DC2626"), 10)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("حذف المحادثة")
                        .setMessage("هل تريد حذف هذه المحادثة نهائياً؟")
                        .setPositiveButton("حذف") { _, _ ->
                            dialog?.dismiss()
                            deleteConversation(id)
                        }
                        .setNegativeButton("إلغاء", null)
                        .show()
                }
            }
            row.addView(deleteButton)
            val rowParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            rowParams.bottomMargin = dp(8)
            column.addView(row, rowParams)
        }
        val scroll = ScrollView(this).apply { addView(column) }
        dialog = AlertDialog.Builder(this)
            .setTitle("السجل السحابي")
            .setView(scroll)
            .setNegativeButton("إغلاق", null)
            .create()
        dialog?.show()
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
                            chatContainer.removeAllViews()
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
        chatContainer.removeAllViews()
        addMessage("KARRAR AI", "بدأت محادثة جديدة ☁️")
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
            keyInput.visibility = View.VISIBLE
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
