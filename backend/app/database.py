from functools import lru_cache
from sqlalchemy import create_engine, text
from sqlalchemy.orm import DeclarativeBase, sessionmaker
from app.config import get_settings

class Base(DeclarativeBase):
    pass

@lru_cache
def get_engine():
    url = get_settings().database_url
    if url is None:
        raise RuntimeError("DATABASE_URL is not configured")
    return create_engine(url.get_secret_value(), pool_pre_ping=True,
                         connect_args={"connect_timeout": 3}, hide_parameters=True)

def get_session():
    with sessionmaker(bind=get_engine())() as session:
        yield session

def check_database() -> bool:
    try:
        with get_engine().connect() as connection:
            connection.execute(text("SELECT 1"))
        return True
    except Exception:
        return False
