# KARRAR AI — Starter

واجهة تجريبية أولية باستخدام Streamlit.

## التشغيل محلياً

```bash
python -m pip install -r requirements.txt
streamlit run app.py
```

## النشر على Streamlit Community Cloud

1. ارفع ملفات هذا المشروع إلى مستودع GitHub.
2. افتح https://share.streamlit.io/
3. اختر المستودع والفرع `main` والملف `app.py`.
4. اضغط Deploy.

## ملاحظات مهمة

- هذه نسخة واجهة أولية فقط.
- لا يوجد اتصال فعلي بنموذج ذكاء اصطناعي أو بمصادر أسعار السوق.
- لا تنفذ صفقات ولا تتصل بحساب وسيط.
- لا تضع كلمات المرور أو مفاتيح API داخل GitHub. استخدم إعدادات Secrets في Streamlit عند إضافة الخدمات لاحقاً.
