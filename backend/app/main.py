from fastapi import Depends, FastAPI
from fastapi.responses import JSONResponse
from pydantic import BaseModel
from app.database import check_database

app = FastAPI(title="Veyra API", version="0.1.0",
              description="Academic simulation using virtual money only.")

class HealthResponse(BaseModel):
    status: str
    database: str

@app.get("/health", response_model=HealthResponse,
         responses={503: {"model": HealthResponse, "description": "Database unavailable"}})
def health(connected: bool = Depends(check_database)):
    if not connected:
        return JSONResponse(status_code=503, content={"status": "degraded", "database": "unavailable"})
    return HealthResponse(status="ok", database="connected")
