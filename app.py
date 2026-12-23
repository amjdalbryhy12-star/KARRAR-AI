import streamlit as st
from datetime import datetime, timezone

st.set_page_config(
    page_title="KARRAR AI",
    page_icon="🤖",
    layout="wide",
)

st.title("🤖 KARRAR AI")
st.caption("النسخة التجريبية الأولى — واجهة المشروع")

with st.sidebar:
    st.header("لوحة التحكم")
    st.info("وضع التداول: مراقبة فقط")
    st.metric("حالة الاتصال بمصدر السوق", "غير مربوط")
    st.metric("التنفيذ الحقيقي", "معطّل")
    st.caption("لن يتم فتح أي صفقة في هذه النسخة.")

tab_chat, tab_markets, tab_settings = st.tabs(
    ["💬 المساعد", "📈 مراقبة الأسواق", "⚙️ الإعدادات"]
)

with tab_chat:
    st.subheader("محادثة KARRAR AI")
    st.write(
        "هذه واجهة أولية. لم نربط نموذج ذكاء اصطناعي بعد، "
        "لذلك لن تعرض إجابات مولّدة أو تدّعي تنفيذ أوامر."
    )
    if "messages" not in st.session_state:
        st.session_state.messages = [
            {"role": "assistant", "content": "مرحباً! أنا واجهة KARRAR AI التجريبية."}
        ]

    for message in st.session_state.messages:
        with st.chat_message(message["role"]):
            st.markdown(message["content"])

    prompt = st.chat_input("اكتب رسالتك...")
    if prompt:
        st.session_state.messages.append({"role": "user", "content": prompt})
        st.session_state.messages.append({
            "role": "assistant",
            "content": (
                "تم استلام رسالتك في الواجهة التجريبية. "
                "لم يتم ربط محرك الذكاء الاصطناعي بعد."
            ),
        })
        st.rerun()

with tab_markets:
    st.subheader("مراقبة الأسواق")
    st.warning(
        "لا توجد بيانات سوق مباشرة متصلة حالياً. "
        "لن نعرض أسعاراً أو إشارات وهمية."
    )
    cols = st.columns(4)
    for col, market in zip(cols, ["Forex", "Crypto", "Stocks", "Gold"]):
        with col:
            st.metric(market, "بانتظار الربط", "—")
    st.subheader("نظام التنبيهات")
    st.write("سيتم لاحقاً ربط مزود بيانات، ثم إرسال الفرص للموافقة قبل أي تنفيذ.")

with tab_settings:
    st.subheader("إعدادات الأمان المبدئية")
    st.write("- التداول الحقيقي: معطّل.")
    st.write("- التداول التجريبي: غير مربوط.")
    st.write("- الموافقة اليدوية على كل فرصة: مطلوبة.")
    st.write("- حد الخسارة اليومي المستهدف: 2% (يحتاج تطبيقاً واختباراً قبل الاعتماد).")
    st.caption(f"وقت تشغيل الواجهة: {datetime.now(timezone.utc).astimezone().strftime('%Y-%m-%d %H:%M:%S %Z')}")
