
import os
import json
import secrets
import urllib.request
import urllib.error
from urllib.parse import quote

from fastapi import FastAPI, Header, HTTPException
from fastapi.responses import HTMLResponse
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from google import genai


app = FastAPI(title="KARRAR AI", version="3.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"]
)

API_KEY = os.getenv("KARRAR_API_KEY", "")
GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "")
MODEL = os.getenv("GEMINI_MODEL", "gemini-3.5-flash-lite")

SUPABASE_URL = os.getenv("SUPABASE_URL", "").rstrip("/")
SUPABASE_KEY = (
    os.getenv("SUPABASE_SECRET_KEY", "")
    or os.getenv("SUPABASE_KEY", "")
    or os.getenv("SUPABASE_SERVICE_ROLE_KEY", "")
)

TABLE = "karrar_conversations"


# =========================
# SUPABASE DATABASE
# =========================

def sb(method, path, data=None):

    if not SUPABASE_URL or not SUPABASE_KEY:
        print("Supabase configuration missing")
        return None

    try:
        url = SUPABASE_URL + "/rest/v1/" + path

        body = None

        if data is not None:
            body = json.dumps(data).encode("utf-8")

        req = urllib.request.Request(
            url,
            data=body,
            method=method,
            headers={
                "apikey": SUPABASE_KEY,
                "Authorization": "Bearer " + SUPABASE_KEY,
                "Content-Type": "application/json",
                "Prefer": "return=representation"
            }
        )

        with urllib.request.urlopen(req, timeout=20) as response:
            result = response.read().decode("utf-8")
            return json.loads(result) if result else []

    except Exception as error:
        print("Supabase error:", error)
        return None


# =========================
# REQUEST MODELS
# =========================

class ChatRequest(BaseModel):
    command: str = Field(min_length=1, max_length=4000)
    user_id: str = Field(min_length=1, max_length=100)
    session_id: str = Field(min_length=1, max_length=100)


class ChatResponse(BaseModel):
    status: str
    message: str
    session_id: str


class WebChat(BaseModel):
    message: str = Field(min_length=1, max_length=4000)
    session_id: str = Field(min_length=1, max_length=100)
    user_id: str = Field(min_length=1, max_length=100)


# =========================
# GEMINI AI
# =========================

def ask_gemini(prompt):

    if not GEMINI_API_KEY:
        raise HTTPException(
            status_code=503,
            detail="Gemini key missing"
        )

    client = genai.Client(api_key=GEMINI_API_KEY)

    response = client.models.generate_content(
        model=MODEL,
        contents=(
            "You are KARRAR AI, a helpful multilingual assistant. "
            "Reply in the user's language. "
            "Never claim to perform actions that you did not perform.\n\n"
            + prompt
        )
    )

    return response.text or "لم أتمكن من إنشاء إجابة."


# =========================
# SHARED CHAT STORAGE
# =========================

def save_message(user_id, session_id, role, content):

    row = {
        "user_id": user_id,
        "session_id": session_id,
        "role": role,
        "content": content
    }

    return sb("POST", TABLE, row)


def get_messages(user_id, session_id):

    return sb(
        "GET",
        TABLE
        + "?user_id=eq." + quote(user_id, safe="")
        + "&session_id=eq." + quote(session_id, safe="")
        + "&select=id,user_id,session_id,role,content,created_at"
        + "&order=created_at.asc&limit=1000"
    )


# =========================
# WEB CHAT PAGE
# =========================

@app.get("/", response_class=HTMLResponse)
def home():

    return """<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>KARRAR AI</title>

<style>
body{
font-family:sans-serif;
background:#0f172a;
color:#fff;
margin:0;
padding:16px
}

#box{
max-width:850px;
margin:auto
}

#msgs{
height:55vh;
overflow:auto;
background:#1e293b;
border-radius:12px;
padding:12px
}

.m{
margin:8px 0;
padding:12px;
border-radius:10px;
background:#334155;
white-space:pre-wrap
}

.me{
background:#2563eb;
text-align:left
}

input,button{
padding:12px;
border-radius:10px;
border:0;
margin:3px
}

input{
width:60%
}

button{
background:#22c55e;
color:#fff;
cursor:pointer
}

#list{
display:none;
background:#1e293b;
border-radius:12px;
padding:10px;
margin:10px 0;
max-height:300px;
overflow:auto
}

.item{
padding:10px;
border-bottom:1px solid #475569
}

.item button{
margin-top:5px
}

.del{
background:#dc2626
}

.small{
font-size:12px;
color:#cbd5e1
}
</style>
</head>

<body>

<div id="box">

<h2>🤖 KARRAR AI</h2>

<button onclick="newChat()">محادثة جديدة</button>
<button onclick="toggleList()">السجل السحابي</button>

<div id="list"></div>

<div id="msgs"></div>

<br>

<input id="inp" placeholder="اكتب رسالتك...">

<button onclick="send()">إرسال</button>
<button onclick="startMic()">🎤 صوت</button>

</div>

<script>

function makeId(){

if(window.crypto && crypto.randomUUID){
return crypto.randomUUID();
}

return 'id-' + Date.now() + '-' +
Math.random().toString(36).slice(2);

}

let uid=localStorage.getItem('karrar_uid');

if(!uid){
uid=makeId();
localStorage.setItem('karrar_uid',uid);
}

let cid=localStorage.getItem('karrar_cid');

function add(t,c){

let d=document.createElement('div');
d.className='m '+c;
d.innerText=t;

document.getElementById('msgs').appendChild(d);

document.getElementById('msgs').scrollTop=
document.getElementById('msgs').scrollHeight;

}

async function send(){

let input=document.getElementById('inp');
let t=input.value.trim();

if(!t)return;

if(!cid){
newChat();
}

add(t,'me');
input.value='';

try{

let r=await fetch('/chat',{
method:'POST',
headers:{
'Content-Type':'application/json'
},
body:JSON.stringify({
message:t,
session_id:cid,
user_id:uid
})
});

let d=await r.json();

if(!r.ok){
add(d.detail||'حدث خطأ','ai');
return;
}

cid=d.session_id;
localStorage.setItem('karrar_cid',cid);

add(d.reply||'لم يصل رد من KARRAR','ai');

}catch(e){

add('تعذر الاتصال بالخادم','ai');

}

}

function newChat(){

cid=makeId();

localStorage.setItem('karrar_cid',cid);

document.getElementById('msgs').innerHTML='';

document.getElementById('list').style.display='none';

}

function toggleList(){

let el=document.getElementById('list');

if(el.style.display==='block'){
el.style.display='none';
}else{
el.style.display='block';
loadList();
}

}

async function loadList(){

let el=document.getElementById('list');

el.innerHTML='جاري تحميل المحادثات...';

try{

let r=await fetch(
'/conversations?user_id='+encodeURIComponent(uid)
);

let d=await r.json();

if(!r.ok){
el.innerHTML='تعذر تحميل السجل';
return;
}

if(!d.length){
el.innerHTML='لا توجد محادثات محفوظة';
return;
}

el.innerHTML='';

let search=document.createElement('input');

search.placeholder='ابحث في المحادثات...';

search.oninput=()=>{

let q=search.value.toLowerCase();

el.querySelectorAll('.item').forEach(row=>{

row.style.display=
row.dataset.title.toLowerCase().includes(q)
?'block':'none';

});

};

el.appendChild(search);

d.forEach(c=>{

let row=document.createElement('div');

row.className='item';

row.dataset.title=c.title||'';

let title=document.createElement('div');

title.innerText=c.title||'محادثة';

title.style.cursor='pointer';

title.onclick=()=>openConv(c.id);

let date=document.createElement('div');

date.className='small';

date.innerText=
'التاريخ: '+(c.created_at||'غير معروف')+
' | الرسائل: '+(c.message_count||0);

let open=document.createElement('button');

open.innerText='فتح المحادثة';

open.onclick=()=>openConv(c.id);

let del=document.createElement('button');

del.className='del';

del.innerText='حذف';

del.onclick=async()=>{

if(!confirm('هل تريد حذف هذه المحادثة نهائياً؟'))return;

let response=await fetch(
'/conversations/'+encodeURIComponent(c.id)+
'?user_id='+encodeURIComponent(uid),
{method:'DELETE'}
);

if(!response.ok){
alert('تعذر حذف المحادثة');
return;
}

if(cid===c.id){
newChat();
}

loadList();

};

row.appendChild(title);
row.appendChild(date);
row.appendChild(open);
row.appendChild(del);

el.appendChild(row);

});

}catch(e){

el.innerHTML='تعذر الاتصال بالسجل السحابي';

}

}

async function openConv(id){

cid=id;

localStorage.setItem('karrar_cid',cid);

document.getElementById('msgs').innerHTML='';

try{

let r=await fetch(
'/conversations/'+encodeURIComponent(id)+
'/messages?user_id='+encodeURIComponent(uid)
);

let d=await r.json();

if(!r.ok){
add('تعذر استرجاع المحادثة','ai');
return;
}

d.forEach(m=>{

add(
m.content,
m.role==='user'?'me':'ai'
);

});

document.getElementById('list').style.display='none';

}catch(e){

add('تعذر استرجاع المحادثة','ai');

}

}

function startMic(){

let SR=window.SpeechRecognition||
window.webkitSpeechRecognition;

if(!SR){
alert('المتصفح لا يدعم التعرف على الصوت');
return;
}

let rec=new SR();

rec.lang='ar-SA';

rec.onresult=function(e){

document.getElementById('inp').value=
e.results[0][0].transcript;

send();

};

rec.start();

}

function speak(t){

try{

let u=new SpeechSynthesisUtterance(t);

u.lang='ar-SA';

speechSynthesis.speak(u);

}catch(e){}

}

document.getElementById('inp').addEventListener(
'keydown',e=>{
if(e.key==='Enter')send();
}
);

if(cid){
openConv(cid);
}

</script>

</body>
</html>"""


# =========================
# HEALTH CHECK
# =========================

@app.get("/health")
def health():

    return {
        "status": "online",
        "service": "KARRAR AI",
        "supabase_configured": bool(
            SUPABASE_URL and SUPABASE_KEY
        ),
        "gemini_configured": bool(GEMINI_API_KEY)
    }


# =========================
# WEB CHAT API
# =========================

@app.post("/chat")
def web_chat(req: WebChat):

    if not SUPABASE_URL or not SUPABASE_KEY:
        raise HTTPException(
            status_code=503,
            detail="Supabase is not configured"
        )

    try:
        answer = ask_gemini(req.message)

    except HTTPException:
        raise

    except Exception as error:
        print("Gemini error:", error)

        raise HTTPException(
            status_code=502,
            detail="AI service error"
        )

    saved_user = save_message(
        req.user_id,
        req.session_id,
        "user",
        req.message
    )

    if saved_user is None:
        raise HTTPException(
            status_code=503,
            detail="Could not save user message"
        )

    saved_answer = save_message(
        req.user_id,
        req.session_id,
        "assistant",
        answer
    )

    if saved_answer is None:
        raise HTTPException(
            status_code=503,
            detail="Could not save assistant message"
        )

    return {
        "reply": answer,
        "session_id": req.session_id
    }


# =========================
# ANDROID CHAT API
# =========================

@app.post("/android/command", response_model=ChatResponse)
def android_command(
    request: ChatRequest,
    x_api_key: str = Header(default="")
):

    if not API_KEY or not secrets.compare_digest(
        x_api_key,
        API_KEY
    ):
        raise HTTPException(
            status_code=401,
            detail="Unauthorized"
        )

    if not SUPABASE_URL or not SUPABASE_KEY:
        raise HTTPException(
            status_code=503,
            detail="Supabase unavailable"
        )

    try:
        answer = ask_gemini(request.command)

        saved_user = save_message(
            request.user_id,
            request.session_id,
            "user",
            request.command
        )

        if saved_user is None:
            raise HTTPException(
                status_code=503,
                detail="Cloud memory save failed"
            )

        saved_answer = save_message(
            request.user_id,
            request.session_id,
            "assistant",
            answer
        )

        if saved_answer is None:
            raise HTTPException(
                status_code=503,
                detail="Cloud memory save failed"
            )

        return ChatResponse(
            status="success",
            message=answer,
            session_id=request.session_id
        )

    except HTTPException:
        raise

    except Exception as error:
        print("Android command error:", error)

        raise HTTPException(
            status_code=502,
            detail="AI service error"
        )


# =========================
# CLOUD CONVERSATION HISTORY
# =========================

@app.get("/conversations")
def list_convs(user_id: str):

    rows = sb(
        "GET",
        TABLE
        + "?user_id=eq." + quote(user_id, safe="")
        + "&select=session_id,role,content,created_at"
        + "&order=created_at.desc&limit=1000"
    )

    if rows is None:
        raise HTTPException(
            status_code=503,
            detail="Database error"
        )

    grouped = {}

    for row in rows:

        sid = row["session_id"]

        if sid not in grouped:

            grouped[sid] = {
                "id": sid,
                "title": "محادثة جديدة",
                "created_at": row["created_at"],
                "message_count": 0
            }

        grouped[sid]["message_count"] += 1

        if (
            row["role"] == "user"
            and grouped[sid]["title"] == "محادثة جديدة"
        ):

            grouped[sid]["title"] = row["content"][:60]

    return list(grouped.values())


# =========================
# READ CONVERSATION
# =========================

@app.get("/conversations/{cid}/messages")
def conv_msgs(cid: str, user_id: str):

    rows = get_messages(user_id, cid)

    if rows is None:
        raise HTTPException(
            status_code=503,
            detail="Database error"
        )

    return rows


# =========================
# DELETE CONVERSATION
# =========================

@app.delete("/conversations/{cid}")
def delete_conv(cid: str, user_id: str):

    result = sb(
        "DELETE",
        TABLE
        + "?session_id=eq." + quote(cid, safe="")
        + "&user_id=eq." + quote(user_id, safe="")
    )

    if result is None:
        raise HTTPException(
            status_code=503,
            detail="Delete failed"
        )

    return {
        "status": "deleted",
        "id": cid
    }
