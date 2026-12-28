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
    <style>body{font-family:sans-serif;background:#0f172a;color:#fff;margin:0;padding:16px}#box{max-width:800px;margin:auto}#msgs{height:60vh;overflow:auto;background:#1e293b;border-radius:12px;padding:12px}.m{margin:8px 0;padding:10px;border-radius:10px;background:#334155}.me{background:#2563eb;text-align:left}input,button{padding:12px;border-radius:10px;border:0}input{width:65%}button{background:#22c55e;color:#fff;cursor:pointer}#list{display:none;background:#1e293b;border-radius:12px;padding:10px;margin:10px 0}.item{display:flex;justify-content:space-between;padding:8px;border-bottom:1px solid #334155;cursor:pointer}.del{background:#dc2626;padding:6px 10px}</style></head>
    <body><div id="box"><h2>KARRAR AI</h2><button onclick="newChat()">محادثة جديدة</button> <button onclick="toggleList()">السجل</button><div id="list"></div><div id="msgs"></div><br><input id="inp" placeholder="اكتب رسالتك..."><button onclick="send()">إرسال</button> <button onclick="startMic()">🎤 صوت</button></div>
    <script>
    let cid=localStorage.getItem('cid');
    async function send(){let t=document.getElementById('inp').value;if(!t)return;add(t,'me');document.getElementById('inp').value='';
    let r=await fetch('/chat',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({message:t,conversation_id:cid})});
    let d=await r.json();cid=d.conversation_id;localStorage.setItem('cid',cid);add(d.reply||d.detail||'خطأ','ai');speak(d.reply||'');}
    function add(t,c){let d=document.createElement('div');d.className='m '+c;d.innerText=t;document.getElementById('msgs').appendChild(d);}
    function speak(t){try{let u=new SpeechSynthesisUtterance(t);u.lang='ar-SA';speechSynthesis.speak(u)}catch(e){}}
    function startMic(){let SR=window.SpeechRecognition||window.webkitSpeechRecognition;if(!SR){alert('المتصفح ما يدعم الصوت');return}let rec=new SR();rec.lang='ar-SA';rec.onresult=function(e){document.getElementById('inp').value=e.results[0][0].transcript;send()};rec.start();}
    function newChat(){cid=null;localStorage.removeItem('cid');document.getElementById('msgs').innerHTML='';document.getElementById('list').style.display='none';}
    async function toggleList(){let el=document.getElementById('list');if(el.style.display=='block'){el.style.display='none'}else{el.style.display='block';loadList()}}
    async function loadList(){let el=document.getElementById('list');el.innerHTML='جاري التحميل...';let r=await fetch('/conversations');let d=await r.json();if(!d.length){el.innerHTML='لا توجد محادثات';return}el.innerHTML='';d.forEach(c=>{let row=document.createElement('div');row.className='item';let s=document.createElement('span');s.innerText=c.title||'محادثة';s.onclick=()=>openConv(c.id);let b=document.createElement('button');b.className='del';b.innerText='مسح';b.onclick=async(ev)=>{ev.stopPropagation();if(!confirm('تمسح هذه المحادثة؟'))return;await fetch('/conversations/'+c.id,{method:'DELETE'});if(cid==c.id)newChat();loadList()};row.appendChild(s);row.appendChild(b);el.appendChild(row);});}
    async function openConv(id){cid=id;localStorage.setItem('cid',cid);document.getElementById('msgs').innerHTML='';let r=await fetch('/conversations/'+id+'/messages');let d=await r.json();d.forEach(m=>add(m.content,m.role=='user'?'me':'ai'));document.getElementById('list').style.display='none';}
    document.getElementById('inp').addEventListener('keydown',e=>{if(e.key=='Enter')send()});
    if(cid){openConv(cid)}else{fetch('/conversations').then(r=>r.json()).then(d=>{if(d.length)openConv(d[0].id)})}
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

@app.delete("/conversations/{cid}")
def delete_conv(cid: str):
    sb("DELETE", f"messages?conversation_id=eq.{cid}")
    sb("DELETE", f"conversations?id=eq.{cid}")
    return {"status": "deleted", "id": cid}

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
