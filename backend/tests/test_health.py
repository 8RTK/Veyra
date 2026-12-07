from fastapi.testclient import TestClient
from app.main import app
from app.database import check_database

client = TestClient(app)

def test_health_connected():
    app.dependency_overrides[check_database] = lambda: True
    try:
        response = client.get("/health")
        assert response.status_code == 200
        assert response.json() == {"status": "ok", "database": "connected"}
    finally:
        app.dependency_overrides.clear()

def test_health_database_unavailable():
    app.dependency_overrides[check_database] = lambda: False
    try:
        response = client.get("/health")
        assert response.status_code == 503
        assert response.json() == {"status": "degraded", "database": "unavailable"}
    finally:
        app.dependency_overrides.clear()
