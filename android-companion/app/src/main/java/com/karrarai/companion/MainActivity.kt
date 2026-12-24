
package com.karrarai.companion

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var commandInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var status: TextView

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private val serverUrl =
        "https://karrar-ai-u3fx.onrender.com/android/command"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
        }

        root.addView(TextView(this).apply {
            text = "🤖 KARRAR AI\nAndroid Companion"
            textSize = 24f
            gravity = Gravity.CENTER
        })

        status = TextView(this).apply {
            text = "الحالة: جاهز للاتصال"
            textSize = 16f
            setPadding(0, 25, 0, 20)
        }
        root.addView(status)

        keyInput = EditText(this).apply {
            hint = "أدخل مفتاح الاتصال السري"
            inputType = 129
        }
        root.addView(keyInput, params())

        commandInput = EditText(this).apply {
            hint = "اكتب أمرك إلى KARRAR AI"
            textSize = 16f
        }
        root.addView(commandInput, params())

        root.addView(Button(this).apply {
            text = "🎙 تحدث إلى KARRAR"
            setOnClickListener { startVoiceInput() }
        })

        root.addView(Button(this).apply {
            text = "مراجعة الأمر"
            setOnClickListener { reviewCommand() }
        })

        root.addView(Button(this).apply {
            text = "إرسال الأمر إلى الخادم"
            setOnClickListener { sendCommand() }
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
            text = "الحماية: الخادم يستقبل الأوامر للمراجعة فقط. لا يتم التحكم بالهاتف أو تنفيذ عمليات حساسة تلقائياً."
            textSize = 14f
            setPadding(0, 24, 0, 0)
        })

        setContentView(
            ScrollView(this).apply {
                addView(root)
            }
        )
    }

    private fun params() =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 14
        }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث بأمرك")
        }

        try {
            startActivityForResult(intent, 100)
        } catch (_: Exception) {
            status.text = "التعرف على الصوت غير متاح"
        }
    }

    @Deprecated("Deprecated by platform")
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
            }
        }
    }

    private fun reviewCommand() {
        val command = commandInput.text.toString().trim()

        status.text = if (command.isEmpty()) {
            "اكتب أمراً أولاً"
        } else {
            "الأمر جاهز للمراجعة:\n$command"
        }
    }

    private fun sendCommand() {
        val command = commandInput.text.toString().trim()
        val apiKey = keyInput.text.toString().trim()

        if (command.isEmpty() || apiKey.isEmpty()) {
            status.text = "أدخل الأمر ومفتاح الاتصال أولاً"
            return
        }

        status.text = "جارٍ الاتصال بخادم KARRAR AI..."

        executor.execute {
            var connection: HttpURLConnection? = null

            try {
                connection = URL(serverUrl).openConnection()
                    as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.doOutput = true

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=UTF-8"
                )

                connection.setRequestProperty(
                    "X-API-Key",
                    apiKey
                )

                val body = JSONObject()
                    .put("command", command)
                    .toString()

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }

                val code = connection.responseCode

                val stream = if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val response = stream?.bufferedReader()?.use {
                    it.readText()
                } ?: ""

                handler.post {
                    if (code in 200..299) {
                        val json = JSONObject(response)
                        status.text =
                            "تم الاتصال بالخادم بنجاح ✅\n" +
                            json.optString("message")
                    } else {
                        status.text =
                            "خطأ في الاتصال: HTTP $code\n$response"
                    }
                }

            } catch (e: Exception) {
                handler.post {
                    status.text =
                        "تعذر الاتصال: ${e.message}"
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
