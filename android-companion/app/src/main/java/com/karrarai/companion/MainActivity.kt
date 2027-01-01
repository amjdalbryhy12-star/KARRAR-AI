package com.karrarai.companion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var commandInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var serverUrlInput: EditText
    private lateinit var chatContainer: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var status: TextView
    private lateinit var sendButton: Button
    private lateinit var plusButton: Button
    private lateinit var plusMenu: View
    private lateinit var drawerLayout: View
    private var settingsViews: List<View> = emptyList()

    private lateinit var userId: String
    private lateinit var sessionId: String

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private var serverBase = "https://karrar-ai-u3fx.onrender.com"
    private var serverUrl = "https://karrar-ai-u3fx.onrender.com/android/command"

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

        val connPrefs = getSharedPreferences("karrar_prefs", MODE_PRIVATE)
        serverBase = normalizeBase(connPrefs.getString("server_base", serverBase) ?: serverBase)
        serverUrl = "$serverBase/android/command"

        setContentView(R.layout.activity_main)

        commandInput = findViewById(R.id.messageInput)
        keyInput = findViewById(R.id.apiKeyInput)
        serverUrlInput = findViewById(R.id.serverUrlInput)
        chatContainer = findViewById(R.id.chatContainer)
        chatScroll = findViewById(R.id.chatScroll)
        status = findViewById(R.id.statusText)
        sendButton = findViewById(R.id.sendButton)
        plusButton = findViewById(R.id.plusButton)
        plusMenu = findViewById(R.id.plusMenu)
        drawerLayout = findViewById(R.id.drawerLayout)

        findViewById<View>(R.id.menuButton).background = roundedBg(Color.parseColor("#2F2F2F"), 24)
        findViewById<View>(R.id.inputBar).background = roundedBg(Color.parseColor("#2F2F2F"), 20)
        sendButton.background = roundedBg(Color.parseColor("#2563EB"), 22)

        keyInput.setText(connPrefs.getString("api_key", ""))
        serverUrlInput.setText(serverBase)

        val saveSettingsButton = findViewById<Button>(R.id.saveSettingsButton)
        settingsViews = listOf(serverUrlInput, keyInput, saveSettingsButton)
        val showSettings = keyInput.text.isBlank()
        settingsViews.forEach {
            it.visibility = if (showSettings) View.VISIBLE else View.GONE
        }

        fun hidePlusMenu() {
            plusMenu.visibility = View.GONE
            plusButton.text = "+"
        }

        findViewById<View>(R.id.menuButton).setOnClickListener {
            drawerLayout.visibility = View.VISIBLE
        }

        findViewById<View>(R.id.drawerScrim).setOnClickListener {
            drawerLayout.visibility = View.GONE
        }

        findViewById<Button>(R.id.settingsButton).setOnClickListener {
            val newVisibility = if (keyInput.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            settingsViews.forEach { it.visibility = newVisibility }
        }

        saveSettingsButton.setOnClickListener {
            val apiKey = keyInput.text.toString().trim()
            connPrefs.edit().putString("api_key", apiKey).apply()
            val rawBase = serverUrlInput.text.toString().trim()
            if (rawBase.isNotBlank()) {
                serverBase = normalizeBase(rawBase)
                serverUrl = "$serverBase/android/command"
                serverUrlInput.setText(serverBase)
                connPrefs.edit().putString("server_base", serverBase).apply()
            }
            status.text = "تم حفظ الاتصال ✅"
            Toast.makeText(this, "تم حفظ الاتصال", Toast.LENGTH_SHORT).show()
            settingsViews.forEach { it.visibility = View.GONE }
            drawerLayout.visibility = View.GONE
        }

        findViewById<Button>(R.id.accessibilityButton).setOnClickListener {
            drawerLayout.visibility = View.GONE
            startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.newChatButton).setOnClickListener {
            drawerLayout.visibility = View.GONE
            startNewConversation()
        }

        findViewById<Button>(R.id.historyButton).setOnClickListener {
            drawerLayout.visibility = View.GONE
            showHistory()
        }

        findViewById<Button>(R.id.micButton).setOnClickListener {
            startVoiceInput()
        }

        sendButton.setOnClickListener {
            sendCommand()
        }

        plusButton.setOnClickListener {
            val show = plusMenu.visibility != View.VISIBLE
            plusMenu.visibility = if (show) View.VISIBLE else View.GONE
            plusButton.text = if (show) "✕" else "+"
        }

        findViewById<Button>(R.id.cameraButton).setOnClickListener {
            hidePlusMenu()
            try {
                startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE), 101)
            } catch (e: Exception) {
                Toast.makeText(this, "الكاميرا غير متاحة", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.photosButton).setOnClickListener {
            hidePlusMenu()
            try {
                val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                intent.type = "image/*"
                startActivityForResult(intent, 102)
            } catch (e: Exception) {
                Toast.makeText(this, "المعرض غير متاح", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.filesButton).setOnClickListener {
            hidePlusMenu()
            try {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, 103)
            } catch (e: Exception) {
                Toast.makeText(this, "مدير الملفات غير متاح", Toast.LENGTH_SHORT).show()
            }
        }

        addMessage("KARRAR AI", "مرحباً بك! كيف أستطيع مساعدتك؟")
        loadHistory()
    }
        private fun normalizeBase(raw: String): String {
        var base = raw.trim()
        while (base.endsWith("/")) {
            base = base.dropLast(1)
        }
        if (base.endsWith("/android/command")) {
            base = base.removeSuffix("/android/command")
        }
        if (base.isBlank()) {
            return "https://karrar-ai-u3fx.onrender.com"
        }
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            base = "https://$base"
        }
        return base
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

    private fun addMessage(sender: String, message: String): TextView {
        val isUser = sender == "أنت"

        var clean = message
            .replace("**", "")
            .replace("`", "")

        if (clean.startsWith("* ")) {
            clean = "• " + clean.drop(2)
        }
        clean = clean.replace("\n* ", "\n• ")

        val bubble = TextView(this).apply {
            text = clean.trim()
            textSize = if (isUser) 15f else 16f
            setTextColor(Color.WHITE)
            setTextIsSelectable(true)
            gravity = Gravity.START
            setPadding(dp(14), dp(10), dp(14), dp(10))

            if (isUser) {
                background = roundedBg(Color.parseColor("#2F2F2F"), 20)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }
        }

        val bubbleParams = LinearLayout.LayoutParams(
            if (isUser) ViewGroup.LayoutParams.WRAP_CONTENT
            else ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(10)
            if (isUser) {
                gravity = Gravity.END
                leftMargin = dp(70)
                rightMargin = dp(2)
            } else {
                gravity = Gravity.START
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
        }

        bubble.layoutParams = bubbleParams
        chatContainer.addView(bubble)

        chatScroll.post {
            chatScroll.fullScroll(View.FOCUS_DOWN)
        }
        return bubble
    }

    private fun parseAttachment(text: String): Triple<String, String, String>? {
        val match = Regex(
            "\\[\\[ATTACHMENT\\]\\](.*?)\\[\\[/ATTACHMENT\\]\\]",
            RegexOption.DOT_MATCHES_ALL
        ).find(text) ?: return null
        val parts = match.groupValues[1].split("|", limit = 3)
        if (parts.size < 3) return null
        val kind = parts[0].trim()
        val url = parts[1].trim()
        val name = try {
            java.net.URLDecoder.decode(parts[2].trim(), "UTF-8")
        } catch (_: Exception) {
            parts[2].trim()
        }
        return Triple(kind, url, name)
    }

    private fun cleanAttachmentText(text: String): String {
        return text.replace(
            Regex(
                "\\[\\[ATTACHMENT\\]\\].*?\\[\\[/ATTACHMENT\\]\\]",
                RegexOption.DOT_MATCHES_ALL
            ),
            ""
        ).trim()
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRemoteImage(url: String, isUser: Boolean) {
        val imageView = ImageView(this).apply {
            adjustViewBounds = true
            setOnClickListener { openUrl(url) }
        }
        val params = LinearLayout.LayoutParams(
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
        imageView.layoutParams = params
        chatContainer.addView(imageView)
        executor.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 30000
                conn.readTimeout = 60000
                val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    handler.post {
                        imageView.setImageBitmap(bmp)
                        chatScroll.post {
                            chatScroll.fullScroll(View.FOCUS_DOWN)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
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
                handler.post {
                    status.text = "تعذر حذف المحادثة"
                }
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
                handler.post {
                    status.text = "تعذر تحميل السجل"
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun showHistoryDialog(items: JSONArray) {
        var dialog: AlertDialog? = null
        val records = mutableListOf<JSONObject>()
        val contentCache = mutableMapOf<String, String>()

        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            if (obj.optString("id").isNotBlank()) {
                records.add(obj)
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        val searchInput = EditText(this).apply {
            hint = "ابحث في المحادثات..."
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBg(Color.WHITE, 10)
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
        }

        val resultText = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(this).apply {
            addView(column)
        }

        root.addView(searchInput)
        root.addView(resultText)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(420)
            )
        )

        fun renderResults(query: String) {
            column.removeAllViews()
            val keyword = query.trim().lowercase()
            val filtered = records.filter { obj ->
                val id = obj.optString("id")
                val title = obj.optString("title", "محادثة")
                val content = contentCache[id] ?: ""
                keyword.isBlank() ||
                    title.lowercase().contains(keyword) ||
                    content.lowercase().contains(keyword)
            }
            resultText.text = if (keyword.isBlank()) {
                "جميع المحادثات: ${filtered.size}"
            } else {
                "نتائج البحث: ${filtered.size}"
            }
            if (filtered.isEmpty()) {
                val empty = TextView(this).apply {
                    text = "لم يتم العثور على محادثات مطابقة"
                    textSize = 15f
                    setTextColor(Color.LTGRAY)
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(30), dp(12), dp(30))
                }
                column.addView(empty)
                return
            }
            for (obj in filtered) {
                val id = obj.optString("id")
                val title = obj.optString("title", "محادثة")
                val date = obj.optString("created_at", "")
                    .take(16).replace("T", " ")
                val count = obj.optInt("message_count", 0)

                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedBg(Color.parseColor("#1E293B"), 12)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val titleView = TextView(this).apply {
                    text = title +
                        if (date.isNotBlank()) {
                            "\n$date | الرسائل: $count"
                        } else {
                            "\nالرسائل: $count"
                        }
                    textSize = 15f
                    setTextColor(Color.WHITE)
                    setPadding(dp(4), dp(8), dp(8), dp(8))
                    setOnClickListener {
                        dialog?.dismiss()
                        openConversation(id)
                    }
                }

                row.addView(
                    titleView,
                    LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                )
                val deleteButton = Button(this).apply {
                    text = "حذف"
                    textSize = 13f
                    setTextColor(Color.WHITE)
                    background = roundedBg(Color.parseColor("#DC2626"), 10)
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

                val params = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }

                column.addView(row, params)
            }
        }

        searchInput.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?, start: Int, count: Int, after: Int
                ) {}
                override fun onTextChanged(
                    s: CharSequence?, start: Int, before: Int, count: Int
                ) {
                    renderResults(s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            }
        )

        dialog = AlertDialog.Builder(this)
            .setTitle("السجل السحابي")
            .setView(root)
            .setNegativeButton("إغلاق", null)
            .create()

        dialog?.show()
        renderResults("")

        executor.execute {
            val loaded = mutableMapOf<String, String>()
            for (obj in records) {
                val id = obj.optString("id")
                try {
                    val url = "$serverBase/conversations/" +
                        URLEncoder.encode(id, "UTF-8") +
                        "/messages?user_id=" +
                        URLEncoder.encode(userId, "UTF-8")
                    val connection = URL(url).openConnection() as HttpURLConnection
                    try {
                        connection.requestMethod = "GET"
                        connection.connectTimeout = 30000
                        connection.readTimeout = 60000
                        if (connection.responseCode in 200..299) {
                            val response = connection.inputStream.bufferedReader().use { it.readText() }
                            val json = response.trim()
                            val messages = when {
                                json.startsWith("[") -> JSONArray(json)
                                json.startsWith("{") -> JSONObject(json).optJSONArray("messages") ?: JSONArray()
                                else -> JSONArray()
                            }
                            val builder = StringBuilder()
                            for (i in 0 until messages.length()) {
                                val message = messages.optJSONObject(i) ?: continue
                                builder.append(cleanAttachmentText(message.optString("content", "")))
                                builder.append(" ")
                            }
                            loaded[id] = builder.toString()
                        }
                    } finally {
                        connection.disconnect()
                    }
                } catch (_: Exception) {
                }
            }
            handler.post {
                contentCache.putAll(loaded)
                renderResults(searchInput.text.toString())
            }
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
                    val response = connection.inputStream.bufferedReader()
                        .use { it.readText() }
                    val trimmed = response.trim()
                    val items = when {
                        trimmed.startsWith("[") -> JSONArray(trimmed)
                        trimmed.startsWith("{") ->
                            JSONObject(trimmed).optJSONArray("messages") ?: JSONArray()
                        else -> JSONArray()
                    }
                    val lines = mutableListOf<Pair<String, String>>()
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val role = obj.optString("role", "")
                        val content = obj.optString("content", "")
                        if (content.isBlank()) continue
                        lines.add(
                            (if (role == "user") "أنت" else "KARRAR AI") to content
                        )
                    }
                    if (lines.isNotEmpty()) {
                        handler.post {
                            chatContainer.removeAllViews()
                            lines.forEach { (sender, msg) ->
                                val attachment = parseAttachment(msg)
                                val cleaned = cleanAttachmentText(msg)
                                val isUser = sender == "أنت"
                                var bubble: TextView? = null
                                if (cleaned.isNotBlank()) {
                                    bubble = addMessage(sender, cleaned)
                                }
                                if (attachment != null) {
                                    val kind = attachment.first
                                    val url = attachment.second
                                    when (kind) {
                                        "image", "video" -> showRemoteImage(url, isUser)
                                        "file" -> bubble?.setOnClickListener {
                                            openUrl(url)
                                        }
                                    }
                                }
                            }
                            status.text = "تم استرجاع المحادثة ✅"
                        }
                    }
                }
            } catch (e: Exception) {
                handler.post {
                    status.text = "تعذر استرجاع المحادثة"
                }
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
        clearPending()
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
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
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
        if (requestCode == 101 && resultCode == RESULT_OK) {
            val bitmap = data?.extras?.get("data") as? Bitmap
            if (bitmap != null) {
                showCameraBitmap(bitmap)
            } else {
                Toast.makeText(this, "ما وصلت صورة من الكاميرا", Toast.LENGTH_SHORT).show()
            }
        }
        if (requestCode == 102 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                showPickedImage(uri)
            }
        }
        if (requestCode == 103 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                val name = getDisplayName(uri)
                setPendingFile(uri, name)
            }
        }
    }

    private var pendingUri: Uri? = null
    private var pendingBitmap: Bitmap? = null
    private var pendingName: String? = null
    private var pendingKind: String = ""
    private var pendingMime: String? = null
    private lateinit var attachPreview: LinearLayout
    private lateinit var attachThumb: ImageView
    private lateinit var attachText: TextView

    private fun ensurePreview(): LinearLayout {
        if (::attachPreview.isInitialized) return attachPreview
        val inputBar = findViewById<View>(R.id.inputBar)
        val parent = inputBar.parent as ViewGroup
        attachThumb = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        attachText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(dp(10), 0, dp(6), 0)
        }
        val cancel = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { clearPending() }
        }
        attachPreview = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(Color.parseColor("#1F2937"), 12)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            visibility = View.GONE
        }
        attachPreview.addView(attachThumb, LinearLayout.LayoutParams(dp(48), dp(48)))
        attachPreview.addView(attachText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        attachPreview.addView(cancel)
        val idx = parent.indexOfChild(inputBar)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(dp(8), 0, dp(8), dp(8))
        parent.addView(attachPreview, idx, lp)
        return attachPreview
    }

    private fun showPickedImage(uri: Uri) {
        pendingUri = uri
        pendingBitmap = null
        pendingName = null
        pendingKind = "image"
        pendingMime = null
        val bar = ensurePreview()
        attachThumb.visibility = View.VISIBLE
        attachThumb.setImageURI(uri)
        attachText.text = "صورة جاهزة للإرسال"
        bar.visibility = View.VISIBLE
        status.text = "الصورة جاهزة، اكتب رسالتك واضغط السهم"
    }

    private fun showCameraBitmap(bitmap: Bitmap) {
        pendingBitmap = bitmap
        pendingUri = null
        pendingName = null
        pendingKind = "image"
        pendingMime = null
        val bar = ensurePreview()
        attachThumb.visibility = View.VISIBLE
        attachThumb.setImageBitmap(bitmap)
        attachText.text = "صورة من الكاميرا جاهزة للإرسال"
        bar.visibility = View.VISIBLE
        status.text = "الصورة جاهزة، اكتب رسالتك واضغط السهم"
    }

    private fun setPendingFile(uri: Uri, name: String) {
        pendingUri = uri
        pendingBitmap = null
        pendingName = name
        val ext = name.substringAfterLast('.', "").lowercase()
        var mime = ""
        try { mime = contentResolver.getType(uri) ?: "" } catch (_: Exception) { mime = "" }
        if (mime.isBlank()) {
            try { mime = MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext) ?: "" } catch (_: Exception) { mime = "" }
        }
        pendingMime = mime.ifBlank { null }
        pendingKind = if (mime.startsWith("video/") || ext in listOf("mp4", "mov", "mkv", "webm", "3gp", "avi")) "video" else "file"
        val bar = ensurePreview()
        attachThumb.visibility = View.GONE
        attachText.text = if (pendingKind == "video") "🎬 فيديو: $name" else "📎 $name"
        bar.visibility = View.VISIBLE
        status.text = "الملف جاهز، اكتب رسالتك واضغط السهم"
    }

    private fun clearPending() {
        pendingUri = null
        pendingBitmap = null
        pendingName = null
        pendingKind = ""
        pendingMime = null
        try {
            if (::attachPreview.isInitialized) attachPreview.visibility = View.GONE
        } catch (_: Exception) {
        }
    }

    private fun hasPending(): Boolean {
        return pendingUri != null || pendingBitmap != null
    }

    private fun flushPending() {
        val bmp = pendingBitmap
        val uri = pendingUri
        val name = pendingName
        val kind = pendingKind
        if (bmp != null) {
            showCameraBitmapInChat(bmp)
        } else if (uri != null && name != null) {
            if (kind == "video") addMessage("أنت", "🎬 فيديو: $name")
            else addMessage("أنت", "📎 ملف: $name")
        } else if (uri != null) {
            showPickedImageInChat(uri)
        }
        clearPending()
    }

    private fun showPickedImageInChat(uri: Uri) {
        val imageView = ImageView(this).apply {
            setImageURI(uri)
            adjustViewBounds = true
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(8)
            gravity = Gravity.END
            leftMargin = dp(56)
            rightMargin = dp(4)
        }
        imageView.layoutParams = params
        chatContainer.addView(imageView)
        chatScroll.post {
            chatScroll.fullScroll(View.FOCUS_DOWN)
        }
        status.text = "تم اختيار الصورة ✅"
    }

    private fun showCameraBitmapInChat(bitmap: Bitmap) {
        val imageView = ImageView(this).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(8)
            gravity = Gravity.END
            leftMargin = dp(56)
            rightMargin = dp(4)
        }
        imageView.layoutParams = params
        chatContainer.addView(imageView)
        chatScroll.post {
            chatScroll.fullScroll(View.FOCUS_DOWN)
        }
        status.text = "تم التقاط الصورة ✅"
    }

    private fun getDisplayName(uri: Uri): String {
        var name = "ملف"
        try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        name = cursor.getString(index) ?: name
                    }
                }
            }
        } catch (e: Exception) {
            name = uri.lastPathSegment ?: "ملف"
        }
        return name
    }
        private fun uriToBitmap(uri: Uri): Bitmap? {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Exception) {
            return null
        }
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0 || (w <= maxDim && h <= maxDim)) return src
        val scale = maxDim.toFloat() / maxOf(w, h)
        val nw = (w * scale).toInt().coerceAtLeast(1)
        val nh = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    private fun bitmapToBase64Jpeg(src: Bitmap, maxDim: Int, quality: Int): String {
        val scaled = scaleBitmap(src, maxDim)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== src) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun readUriBytes(uri: Uri, maxBytes: Int): ByteArray? {
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                var n = input.read(buf)
                while (n > 0) {
                    total += n
                    if (total > maxBytes) return null
                    out.write(buf, 0, n)
                    n = input.read(buf)
                }
                return out.toByteArray()
            }
        } catch (e: Exception) {
            return null
        }
        return null
    }

    private fun extractVideoFrames(uri: Uri): List<String> {
        val result = mutableListOf<String>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(this, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val timesUs: List<Long> = if (durMs > 0) {
                listOf(0.05, 0.30, 0.55, 0.80, 0.98).map { (durMs * it).toLong() * 1000L }
            } else {
                listOf(0L)
            }
            for (t in timesUs) {
                var frame: Bitmap? = null
                try {
                    frame = retriever.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Exception) {
                }
                if (frame != null) {
                    try { result.add(bitmapToBase64Jpeg(frame, 768, 70)) } catch (_: Exception) {
                    }
                    try { frame.recycle() } catch (_: Exception) {
                    }
                }
            }
        } catch (e: Exception) {
        } finally {
            try { retriever.release() } catch (_: Exception) {
            }
        }
        return result
    }

    private fun attachToBody(body: JSONObject, kind: String, uri: Uri?, bmp: Bitmap?, name: String?, mimeHint: String?) {
        try {
            if (kind == "image") {
                val bitmap = bmp ?: uri?.let { uriToBitmap(it) }
                if (bitmap != null) {
                    body.put("image_base64", bitmapToBase64Jpeg(bitmap, 1280, 75))
                    body.put("file_name", name ?: "photo.jpg")
                }
            } else if (kind == "file" && uri != null) {
                val ext = (name ?: "").substringAfterLast('.', "").lowercase()
                var mime = mimeHint ?: ""
                if (mime.isBlank()) {
                    try { mime = contentResolver.getType(uri) ?: "" } catch (_: Exception) { mime = "" }
                }
                if (mime.isBlank()) {
                    try { mime = MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext) ?: "" } catch (_: Exception) { mime = "" }
                }
                val bytes = readUriBytes(uri, 8 * 1024 * 1024)
                if (bytes != null) {
                    when {
                        mime == "application/pdf" || ext == "pdf" -> {
                            body.put("file_name", name ?: "file.pdf")
                            body.put("file_mime", "application/pdf")
                            body.put("file_base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                        }
                        mime.contains("wordprocessingml") || ext == "docx" -> {
                            body.put("file_name", name ?: "file.docx")
                            body.put("file_mime", if (mime.isBlank()) "application/vnd.openxmlformats-officedocument.wordprocessingml.document" else mime)
                            body.put("file_base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                        }
                        mime.startsWith("text/") || ext in listOf("txt", "md", "json", "csv", "log") -> {
                            body.put("file_name", name ?: "file.txt")
                            body.put("file_text", String(bytes, Charsets.UTF_8).take(30000))
                        }
                        else -> {
                            body.put("file_name", name ?: "file")
                            body.put("file_mime", mime)
                        }
                    }
                }
            } else if (kind == "video" && uri != null) {
                val frames = extractVideoFrames(uri)
                if (frames.isNotEmpty()) {
                    body.put("video_frames_base64", JSONArray(frames))
                    body.put("file_name", name ?: "video.mp4")
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
        private fun sendCommand() {
        val typed = commandInput.text.toString().trim()
        val apiKey = keyInput.text.toString().trim()
        val attachName = pendingName
        val kindSnapshot = pendingKind
        val mimeSnapshot = pendingMime
        val uriSnapshot = pendingUri
        val bmpSnapshot = pendingBitmap
        val hasAttach = hasPending()
        if (typed.isEmpty() && !hasAttach) {
            status.text = "اكتب رسالتك أولاً"
            return
        }
        if (!hasAttach && handleControlCommand(typed)) {
            commandInput.setText("")
            return
        }
        if (apiKey.isEmpty()) {
            drawerLayout.visibility = View.VISIBLE
            settingsViews.forEach {
                it.visibility = View.VISIBLE
            }
            status.text = "أدخل مفتاح الاتصال أولاً"
            return
        }
        getSharedPreferences("karrar_prefs", MODE_PRIVATE)
            .edit().putString("api_key", apiKey).apply()
        flushPending()
        commandInput.setText("")
        if (typed.isNotBlank()) {
            addMessage("أنت", typed)
        }
        val command = typed.ifBlank {
            when (kindSnapshot) {
                "video" -> if (attachName != null) "فيديو: $attachName" else "فيديو"
                "file" -> if (attachName != null) "ملف: $attachName" else "ملف"
                else -> "صورة"
            }
        }
        status.text = if (hasAttach) "جاري إرسال المرفق إلى KARRAR..." else "KARRAR يفكر الآن..."
        sendButton.isEnabled = false
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val bodyObj = JSONObject()
                    .put("command", command)
                    .put("user_id", userId)
                    .put("session_id", sessionId)
                try {
                    attachToBody(bodyObj, kindSnapshot, uriSnapshot, bmpSnapshot, attachName, mimeSnapshot)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                val body = bodyObj.toString()
                connection = URL(serverUrl).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 180000
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=UTF-8"
                )
                connection.setRequestProperty("X-API-Key", apiKey)
                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                val response =
                    stream?.bufferedReader()?.use { it.readText() } ?: ""
                handler.post {
                    try {
                        if (code in 200..299) {
                            val json = JSONObject(response)
                            val answer = json.optString(
                                "message",
                                "لم يصل رد من KARRAR."
                            )
                            val returnedSession =
                                json.optString("session_id", "")
                            if (
                                returnedSession.isNotBlank() &&
                                returnedSession != sessionId
                            ) {
                                sessionId = returnedSession
                                getSharedPreferences(
                                    "karrar_ids", MODE_PRIVATE
                                )
                                    .edit()
                                    .putString("session_id", sessionId)
                                    .apply()
                            }
                            addMessage("KARRAR AI", answer)
                            status.text = "متصل والذاكرة السحابية جاهزة ✅"
                        } else {
                            addMessage(
                                "النظام",
                                "حدث خطأ HTTP $code\n$response"
                            )
                            status.text = "تعذر إكمال الطلب"
                        }
                    } catch (e: Exception) {
                        addMessage(
                            "النظام",
                            "رد السيرفر غير مفهوم: ${e.message}"
                        )
                        status.text = "تعذر قراءة الرد"
                    }
                    sendButton.isEnabled = true
                }
            } catch (e: Exception) {
                handler.post {
                    addMessage(
                        "النظام",
                        "تعذر الاتصال: ${e.message}"
                    )
                    status.text = "فشل الاتصال"
                    sendButton.isEnabled = true
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun handleControlCommand(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty()) return false
        val lower = text.lowercase()

        val isOpen = text.contains("افتح") || lower.contains("open ")
        val isBack = text.contains("ارجع") || text.contains("رجوع")
        val isHome = text.contains("الرئيسية")
        val isTap = text.startsWith("اضغط")

        if (!isOpen && !isBack && !isHome && !isTap) return false

        addMessage("أنت", text)

        val service = KarrarAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, "فعّل خدمة التحكم من الإعدادات أول", Toast.LENGTH_LONG).show()
                        addMessage("KARRAR AI", "ما أقدر أنفذ، خدمة التحكم مو مفعلة. فعّلها من قائمة التطبيق ثم جرّب مرة ثانية.")
            return true
        }

        if (isBack) {
            val ok = service.goBack()
            addMessage("KARRAR AI", if (ok) "تم الرجوع" else "ما قدرت أرجع")
            return true
        }

        if (isHome) {
            service.goHome()
            addMessage("KARRAR AI", "تم الرجوع للشاشة الرئيسية")
            return true
        }

        if (isTap) {
            val target = text.removePrefix("اضغط على").trim().removePrefix("على ").trim()
            val ok = if (target.isBlank()) false else service.tapText(target)
            addMessage("KARRAR AI", if (ok) "ضغطت على: $target" else "ما لقيت على الشاشة: $target")
            return true
        }

        val apps = mapOf(
            "يوتيوب" to "com.google.android.youtube",
            "youtube" to "com.google.android.youtube",
            "واتساب" to "com.whatsapp",
            "whatsapp" to "com.whatsapp",
            "تلغرام" to "org.telegram.messenger",
            "telegram" to "org.telegram.messenger",
            "فيسبوك" to "com.facebook.katana",
            "facebook" to "com.facebook.katana",
            "انستقرام" to "com.instagram.android",
            "انستا" to "com.instagram.android",
            "instagram" to "com.instagram.android",
            "تيك توك" to "com.zhiliaoapp.musically",
            "tiktok" to "com.zhiliaoapp.musically",
            "المتجر" to "com.android.vending",
            "الإعدادات" to "com.android.settings"
        )

        for ((name, pkg) in apps) {
            if (text.contains(name) || lower.contains(name)) {
                val ok = service.openPackage(pkg)
                addMessage("KARRAR AI", if (ok) "فتحت لك: $name" else "ما قدرت أفتح $name، يمكن مو مثبت على جهازك")
                return true
            }
        }

        addMessage("KARRAR AI", "ما فهمت أي تطبيق تقصد. جرّب تكتب: افتح يوتيوب")
        return true
    }

    override fun onDestroy() {
        if (isFinishing) {
            executor.shutdown()
        }
        super.onDestroy()
    }
}
