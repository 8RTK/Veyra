import pytest
from fastapi.testclient import TestClient

from app.database import check_database
from app.main import app


@pytest.mark.parametrize(
    "connected, expected_code, expected_body",
    [
        (True, 200, {"status": "ok", "database": "connected"}),
        (False, 503, {"status": "degraded", "database": "unavailable"}),
    ],
)
def test_health(monkeypatch, connected, expected_code, expected_body):
    monkeypatch.setitem(app.dependency_overrides, check_database, lambda: connected)
    with TestClient(app) as client:
        response = client.get("/health")

    assert response.status_code == expected_code
    assert response.json() == expected_body
