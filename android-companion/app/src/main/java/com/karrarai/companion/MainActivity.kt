package com.karrarai.companion

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.provider.Settings
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var commandInput: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(TextView(this).apply {
            text = "KARRAR AI — Android Companion\nنسخة أولية آمنة"
            textSize = 22f
            gravity = Gravity.CENTER
        }, match(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        status = TextView(this).apply {
            text = "الحالة: التطبيق مثبت. لا توجد أوامر تنفذ تلقائياً."
            textSize = 16f
            setPadding(0, 28, 0, 20)
        }
        root.addView(status)
        commandInput = EditText(this).apply {
            hint = "اكتب أمراً، مثال: افتح الإعدادات"
            textSize = 16f
        }
        root.addView(commandInput, match(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(Button(this).apply {
            text = "🎙 تحدث إلى KARRAR"
            setOnClickListener { startVoiceInput() }
        })
        root.addView(Button(this).apply {
            text = "مراجعة الأمر"
            setOnClickListener { reviewCommand() }
        })
        root.addView(Button(this).apply {
            text = "إعدادات صلاحية إمكانية الوصول"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        root.addView(TextView(this).apply {
            text = "الحماية: هذه النسخة لا ترسل رسائل، ولا تحذف ملفات، ولا تجري مكالمات أو معاملات مالية. كل تكامل بعيد أو تنفيذ فعلي سيضاف لاحقاً بموافقة واضحة منك."
            textSize = 14f
            setPadding(0, 24, 0, 0)
        })
        setContentView(root)
    }

    private fun match(w: Int, h: Int) = LinearLayout.LayoutParams(w, h).apply { bottomMargin = 16 }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث بأمرك")
        }
        try { startActivityForResult(intent, 100) }
        catch (_: Exception) { Toast.makeText(this, "ميزة التعرف على الصوت غير متاحة حالياً", Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Deprecated by platform; kept for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) commandInput.setText(spoken)
        }
    }

    private fun reviewCommand() {
        val command = commandInput.text.toString().trim()
        if (command.isEmpty()) {
            status.text = "اكتب أمراً أو استخدم زر الصوت أولاً."
            return
        }
        status.text = "تم استلام الأمر للمراجعة فقط:\n«$command»\nلم يتم تنفيذ أي إجراء. ستضاف قائمة تنفيذ وموافقة صريحة في المرحلة التالية."
    }
}
