
import os
import secrets
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

app = FastAPI(
    title="KARRAR AI API",
    version="0.1.0"
)

API_KEY = os.getenv("KARRAR_API_KEY", "")


class CommandRequest(BaseModel):
    command: str = Field(min_length=1, max_length=2000)


class CommandResponse(BaseModel):
    status: str
    message: str


@app.get("/health")
def health():
    return {
        "status": "online",
        "service": "KARRAR AI API"
    }


@app.post("/android/command", response_model=CommandResponse)
def android_command(
    request: CommandRequest,
    x_api_key: str = Header(default="")
):
    if not API_KEY:
        raise HTTPException(
            status_code=503,
            detail="API key is not configured"
        )

    if not secrets.compare_digest(x_api_key, API_KEY):
        raise HTTPException(
            status_code=401,
            detail="Unauthorized"
        )

    command = request.command.strip()

    return CommandResponse(
        status="received",
        message=f"تم استلام الأمر للمراجعة: {command}"
    )
    
