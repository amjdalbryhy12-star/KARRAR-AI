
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


app = FastAPI(title="KARRAR AI", version="2.0")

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


@app.get("/", response_class=HTMLResponse)
def home():
    return """<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>KARRAR AI</title>
<style>
body{font-family:sans-serif;background:#0f172a;color:#fff;margin:0;padding:16px}
#box{max-width:800px;margin:auto}
#msgs{height:60vh;overflow:auto;background:#1e293b;border-radius:12px;padding:12px}
.m{margin:8px 0;padding:10px;border-radius:10px;background:#334155;white-space:pre-wrap}
.me{background:#2563eb;text-align:left}
input,button{padding:12px;border-radius:10px;border:0;margin:3px}
input{width:60%}
button{background:#22c55e;color:#fff;cursor:pointer}
#list{display:none;background:#1e293b;border-radius:12px;padding:10px;margin:10px 0}
.item{display:flex;justify-content:space-between;padding:8px;border-bottom:1px solid #334155}
.del{background:#dc2626;padding:6px 10px}
</style>
</head>
<body>
<div id="box">
<h2>KARRAR AI</h2>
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
    return 'id-' + Date.now() + '-' + Math.random().toString(36).slice(2);
}

let uid = localStorage.getItem('karrar_uid');
if(!uid){
    uid = makeId();
    localStorage.setItem('karrar_uid', uid);
}

let cid = localStorage.getItem('karrar_cid');


function add(t,c){
    let d=document.createElement('div');
    d.className='m '+c;

    if(typeof t !== 'string'){
        t = JSON.stringify(t, null, 2) || String(t);
    }

    d.innerText=t;

    document.getElementById('msgs').appendChild(d);
    document.getElementById('msgs').scrollTop =
        document.getElementById('msgs').scrollHeight;
}



async function send(){
    let input=document.getElementById('inp');
    let t=input.value.trim();

    if(!t)return;

    if(!cid){
        cid=makeId();
        localStorage.setItem('karrar_cid',cid);
    }

    add(t,'me');
    input.value='';

    try{
        let r=await fetch('/chat',{
            method:'POST',
            headers:{'Content-Type':'application/json'},
            body:JSON.stringify({
                message:t,
                session_id:cid,
                user_id:uid
            })
        });let d=await r.json();
if(!r.ok){
add(d.detail||'حدث خطأ','ai');
return;
}

        

        cid=d.session_id;
        localStorage.setItem('karrar_cid',cid);

        add(d.reply||'لم يصل رد من KARRAR','ai');
        

    }catch(e){
        add('تعذر الاتصال بالخادم. حاول مرة أخرى.','ai');
    }
}


        
        

function speak(t){
    try{
        let u=new SpeechSynthesisUtterance(t);
        u.lang='ar-SA';
        speechSynthesis.speak(u);
    }catch(e){}
}

function startMic(){
    let SR=window.SpeechRecognition||window.webkitSpeechRecognition;
    if(!SR){
        alert('المتصفح لا يدعم التعرف على الصوت');
        return;
    }
    let rec=new SR();
    rec.lang='ar-SA';
    rec.onresult=function(e){
        document.getElementById('inp').value=e.results[0][0].transcript;
        send();
    };
    rec.start();
}

function newChat(){
    cid=makeId();
    localStorage.setItem('karrar_cid',cid);
    document.getElementById('msgs').innerHTML='';
    document.getElementById('list').style.display='none';
}

async function toggleList(){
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
    el.innerHTML='جاري تحميل المحادثات السحابية...';

    try{
        let r=await fetch('/conversations?user_id='+encodeURIComponent(uid));
        let d=await r.json();

        if(!r.ok || !d.length){
            el.innerHTML='لا توجد محادثات محفوظة';
            return;
        }

        el.innerHTML='';

        d.forEach(c=>{
            let row=document.createElement('div');
            row.className='item';

            let s=document.createElement('span');
            s.innerText=c.title||'محادثة';
            s.onclick=()=>openConv(c.id);

            let b=document.createElement('button');
            b.className='del';
            b.innerText='مسح';

            b.onclick=async()=>{
                if(!confirm('هل تريد حذف المحادثة؟'))return;

                await fetch(
                    '/conversations/'+encodeURIComponent(c.id)+'?user_id='+encodeURIComponent(uid),
                    {method:'DELETE'}
                );

                if(cid===c.id)newChat();
                loadList();
            };

            row.appendChild(s);
            row.appendChild(b);
            el.appendChild(row);
        });

    }catch(e){
        el.innerHTML='تعذر تحميل السجل';
    }
}

async function openConv(id){
    cid=id;
    localStorage.setItem('karrar_cid',cid);
    document.getElementById('msgs').innerHTML='';

    try{
        let r=await fetch(
            '/conversations/'+encodeURIComponent(id)+'/messages?user_id='+encodeURIComponent(uid)
        );
        let d=await r.json();

        if(!r.ok)return;

        d.forEach(m=>{
            add(m.content,m.role==='user'?'me':'ai');
        });

        document.getElementById('list').style.display='none';

    }catch(e){
        add('تعذر استرجاع المحادثة','ai');
    }
}

document.getElementById('inp').addEventListener('keydown',e=>{
    if(e.key==='Enter')send();
});

if(cid){
    openConv(cid);
}
</script>
</body>
</html>"""


@app.get("/health")
def health():
    return {
        "status": "online",
        "service": "KARRAR AI",
        "supabase_configured": bool(SUPABASE_URL and SUPABASE_KEY)
    }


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
        raise HTTPException(status_code=502, detail="AI service error")

    session = quote(req.session_id, safe="")
    user = quote(req.user_id, safe="")

    user_row = {
        "user_id": req.user_id,
        "session_id": req.session_id,
        "role": "user",
        "content": req.message
    }

    assistant_row = {
        "user_id": req.user_id,
        "session_id": req.session_id,
        "role": "assistant",
        "content": answer
    }

    saved_user = sb("POST", TABLE, user_row)
    saved_answer = sb("POST", TABLE, assistant_row)

    if saved_user is None or saved_answer is None:
        raise HTTPException(
            status_code=503,
            detail="Could not save conversation to cloud"
        )

    return {
        "reply": answer,
        "session_id": req.session_id
    }


@app.get("/conversations")
def list_convs(user_id: str):
    user = quote(user_id, safe="")

    rows = sb(
        "GET",
        TABLE + "?user_id=eq." + user
        + "&order=created_at.asc&limit=1000"
    )

    if rows is None:
        raise HTTPException(status_code=503, detail="Database error")

    grouped = {}

    for row in rows:
        sid = row["session_id"]

        if sid not in grouped:
            grouped[sid] = {
                "id": sid,
                "title": "محادثة جديدة",
                "created_at": row["created_at"]
            }

        if row["role"] == "user" and grouped[sid]["title"] == "محادثة جديدة":
            grouped[sid]["title"] = row["content"][:50]

    return sorted(
        grouped.values(),
        key=lambda item: item["created_at"],
        reverse=True
    )


@app.get("/conversations/{cid}/messages")
def conv_msgs(cid: str, user_id: str):
    session = quote(cid, safe="")
    user = quote(user_id, safe="")

    rows = sb(
        "GET",
        TABLE + "?session_id=eq." + session
        + "&user_id=eq." + user
        + "&order=created_at.asc&limit=1000"
    )

    if rows is None:
        raise HTTPException(status_code=503, detail="Database error")

    return rows


@app.delete("/conversations/{cid}")
def delete_conv(cid: str, user_id: str):
    session = quote(cid, safe="")
    user = quote(user_id, safe="")

    result = sb(
        "DELETE",
        TABLE + "?session_id=eq." + session
        + "&user_id=eq." + user
    )

    if result is None:
        raise HTTPException(status_code=503, detail="Delete failed")

    return {
        "status": "deleted",
        "id": cid
    }



@app.post("/android/command", response_model=ChatResponse)
def android_command(
    request: ChatRequest,
    x_api_key: str = Header(default="")
):
    if not API_KEY or not secrets.compare_digest(x_api_key, API_KEY):
        raise HTTPException(status_code=401, detail="Unauthorized")

    if not SUPABASE_URL or not SUPABASE_KEY:
        raise HTTPException(status_code=503, detail="Supabase unavailable")

    try:
        answer = ask_gemini(request.command)

        table = "karrar_conversations"

        user_row = {
            "user_id": request.user_id,
            "session_id": request.session_id,
            "role": "user",
            "content": request.command
        }

        assistant_row = {
            "user_id": request.user_id,
            "session_id": request.session_id,
            "role": "assistant",
            "content": answer
        }

        saved_user = sb("POST", table, user_row)
        saved_assistant = sb("POST", table, assistant_row)

        if saved_user is None or saved_assistant is None:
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
        raise HTTPException(status_code=502, detail="AI service error")
