from fastapi import Depends, FastAPI, Response, status
from pydantic import BaseModel

from app.database import check_database

app = FastAPI(
    title="Veyra API",
    version="0.1.0",
    description="Academic simulation using virtual money only.",
)


class HealthResponse(BaseModel):
    status: str
    database: str


@app.get(
    "/health",
    responses={
        status.HTTP_503_SERVICE_UNAVAILABLE: {
            "model": HealthResponse,
            "description": "Database unavailable",
        }
    },
)
def health(response: Response, connected: bool = Depends(check_database)) -> HealthResponse:
    if not connected:
        response.status_code = status.HTTP_503_SERVICE_UNAVAILABLE
        return HealthResponse(status="degraded", database="unavailable")
    return HealthResponse(status="ok", database="connected")
