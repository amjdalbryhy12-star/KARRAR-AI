import os, json, secrets, urllib.request, urllib.error
from fastapi import FastAPI, Header, HTTPException, Request
from fastapi.responses import HTMLResponse, JSONResponse
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from typing import Optional
from google import genai

app = FastAPI(title="KARRAR AI", version="1.1")
app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_methods=["*"], allow_headers=["*"])

API_KEY = os.getenv("KARRAR_API_KEY", "")
GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "")
MODEL = os.getenv("GEMINI_MODEL", "gemini-3.5-flash-lite")
SUPABASE_URL = os.getenv("SUPABASE_URL", "").rstrip("/")
SUPABASE_KEY = os.getenv("SUPABASE_KEY", "") or os.getenv("SUPABASE_SERVICE_ROLE_KEY", "")

def sb(method, path, data=None):
    if not SUPABASE_URL or not SUPABASE_KEY:
        return None
    try:
        url = SUPABASE_URL + "/rest/v1/" + path
        body = json.dumps(data).encode() if data is not None else None
        req = urllib.request.Request(url, data=body, method=method, headers={
            "apikey": SUPABASE_KEY,
            "Authorization": "Bearer " + SUPABASE_KEY,
            "Content-Type": "application/json",
            "Prefer": "return=representation"
        })
        with urllib.request.urlopen(req, timeout=15) as r:
            txt = r.read().decode()
            return json.loads(txt) if txt else []
    except Exception as e:
        print("Supabase error:", e)
        return None

class ChatRequest(BaseModel):
    command: str = Field(min_length=1, max_length=4000)

class ChatResponse(BaseModel):
    status: str
    message: str

class WebChat(BaseModel):
    message: str
    conversation_id: Optional[str] = None
    user_id: Optional[str] = "guest"

@app.get("/", response_class=HTMLResponse)
def home():
    return """<!DOCTYPE html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>KARRAR AI</title>
    <style>body{font-family:sans-serif;background:#0f172a;color:#fff;margin:0;padding:16px}#box{max-width:800px;margin:auto}#msgs{height:65vh;overflow:auto;background:#1e293b;border-radius:12px;padding:12px}.m{margin:8px 0;padding:10px;border-radius:10px;background:#334155}.me{background:#2563eb;text-align:left}input,button{padding:12px;border-radius:10px;border:0}input{width:75%}button{background:#22c55e;color:#fff}</style></head>
    <body><div id="box"><h2>KARRAR AI</h2><div id="msgs"></div><br><input id="inp" placeholder="اكتب رسالتك..."><button onclick="send()">إرسال</button></div>
    <script>
    let cid=localStorage.getItem('cid');
    async function send(){let t=document.getElementById('inp').value;if(!t)return;add(t,'me');document.getElementById('inp').value='';
    let r=await fetch('/chat',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({message:t,conversation_id:cid})});
    let d=await r.json();cid=d.conversation_id;localStorage.setItem('cid',cid);add(d.reply||d.detail||'خطأ','ai');}
    function add(t,c){let d=document.createElement('div');d.className='m '+c;d.innerText=t;document.getElementById('msgs').appendChild(d);}
    document.getElementById('inp').addEventListener('keydown',e=>{if(e.key=='Enter')send()});
    </script></body></html>"""

@app.get("/health")
def health():
    return {"status": "online", "service": "KARRAR AI", "supabase": bool(SUPABASE_URL and SUPABASE_KEY)}

def ask_gemini(prompt):
    if not GEMINI_API_KEY:
        raise HTTPException(status_code=503, detail="Gemini key missing")
    client = genai.Client(api_key=GEMINI_API_KEY)
    response = client.models.generate_content(model=MODEL, contents="You are KARRAR AI, helpful multilingual assistant. Reply in user's language.\n\n"+prompt)
    return response.text or "لم أتمكن من إنشاء إجابة."

@app.post("/chat")
def web_chat(req: WebChat):
    try:
        answer = ask_gemini(req.message)
    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=502, detail=f"AI error: {e}")
    cid = req.conversation_id
    # حفظ في Supabase، اذا فشل ما نوقف المحادثة
    try:
        if not cid:
            rows = sb("POST", "conversations", {"user_id": req.user_id, "title": req.message[:50]})
            if rows: cid = rows[0]["id"]
        if cid:
            sb("POST", "messages", {"conversation_id": cid, "role": "user", "content": req.message})
            sb("POST", "messages", {"conversation_id": cid, "role": "assistant", "content": answer})
    except Exception as e:
        print("save error", e)
    return {"reply": answer, "conversation_id": cid}

@app.get("/conversations")
def list_convs(user_id: str = "guest"):
    rows = sb("GET", f"conversations?user_id=eq.{user_id}&order=created_at.desc&limit=50")
    return rows or []

@app.get("/conversations/{cid}/messages")
def conv_msgs(cid: str):
    rows = sb("GET", f"messages?conversation_id=eq.{cid}&order=created_at.asc")
    return rows or []

@app.post("/android/command", response_model=ChatResponse)
def android_command(request: ChatRequest, x_api_key: str = Header(default="")):
    if not API_KEY or not secrets.compare_digest(x_api_key, API_KEY):
        raise HTTPException(status_code=401, detail="Unauthorized")
    try:
        answer = ask_gemini(request.command)
        return ChatResponse(status="success", message=answer)
    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=502, detail=f"AI error: {e}")