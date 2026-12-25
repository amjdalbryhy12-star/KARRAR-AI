
import os
import secrets
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
from google import genai

app = FastAPI(title="KARRAR AI", version="1.0")

API_KEY = os.getenv("KARRAR_API_KEY", "")
GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "")
MODEL = os.getenv("GEMINI_MODEL", "gemini-2.5-flash")

class ChatRequest(BaseModel):
    command: str = Field(min_length=1, max_length=4000)

class ChatResponse(BaseModel):
    status: str
    message: str

@app.get("/health")
def health():
    return {"status": "online", "service": "KARRAR AI"}

@app.post("/android/command", response_model=ChatResponse)
def android_command(
    request: ChatRequest,
    x_api_key: str = Header(default="")
):
    if not API_KEY or not secrets.compare_digest(x_api_key, API_KEY):
        raise HTTPException(status_code=401, detail="Unauthorized")

    if not GEMINI_API_KEY:
        raise HTTPException(status_code=503, detail="Gemini key missing")

    try:
        client = genai.Client(api_key=GEMINI_API_KEY)

        response = client.models.generate_content(
            model=MODEL,
            contents=(
                "You are KARRAR AI, a helpful multilingual assistant. "
                "Understand the user's language and reply in the same language. "
                "Support programming, technology, cybersecurity education "
                "and market analysis. Never claim to execute phone actions "
                "or financial transactions. Ask for explicit approval "
                "before any sensitive action.\n\n"
                + request.command
            )
        )

        answer = response.text or "لم أتمكن من إنشاء إجابة."

        return ChatResponse(
            status="success",
            message=answer
        )

    except Exception:
        raise HTTPException(
            status_code=502,
            detail="AI service temporarily unavailable"
        )
