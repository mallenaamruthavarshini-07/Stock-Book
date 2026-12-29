from __future__ import annotations

import hashlib
import logging
import re
import secrets
from datetime import datetime, timedelta, timezone
from typing import Optional

import jwt
from argon2 import PasswordHasher
from argon2.exceptions import VerifyMismatchError
from pydantic_settings import BaseSettings, SettingsConfigDict

logger = logging.getLogger("mystockbook.security")


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    environment: str = "development"  # "development" | "production"
    database_url: str = "sqlite:///./mystockbook_dev.db"
    jwt_secret_key: str = ""
    jwt_algorithm: str = "HS256"
    access_token_expire_minutes: int = 15
    refresh_token_expire_days: int = 30
    allowed_origins: str = ""
    max_pin_attempts: int = 5
    pin_lockout_seconds: int = 300

    def resolved_database_url(self) -> str:
        url = (self.database_url or "").strip()
        if url.startswith("postgres://"):
            return "postgresql+psycopg://" + url[len("postgres://"):]
        if url.startswith("postgresql://") and "+psycopg" not in url:
            return "postgresql+psycopg://" + url[len("postgresql://"):]
        return url or "sqlite:///./mystockbook_dev.db"

    def resolved_jwt_secret(self) -> str:
        secret = (self.jwt_secret_key or "").strip()
        if secret:
            if self.environment.lower() == "production" and len(secret) < 32:
                raise RuntimeError("JWT_SECRET_KEY must be at least 32 characters in production.")
            return secret
        if self.environment.lower() == "production":
            raise RuntimeError("JWT_SECRET_KEY environment variable is required in production.")
        if not _ephemeral_secret:
            _ephemeral_secret.append(secrets.token_urlsafe(48))
            logger.warning("JWT_SECRET_KEY not set; using ephemeral in-memory secret for development.")
        return _ephemeral_secret[0]


_ephemeral_secret: list[str] = []
settings = Settings()
_ph = PasswordHasher()

# Keep English alphanumeric and Telugu Unicode block (\u0C00-\u0C7F)
_SLUG_RE = re.compile(r"[^a-z0-9\u0C00-\u0C7F]+")


def normalize_username(name: str) -> str:
    clean = _SLUG_RE.sub(".", name.strip().lower()).strip(".")
    return clean or "user"


def hash_pin(pin: str) -> str:
    """Hash a user PIN using Argon2id (salted memory-hard hash)."""
    return _ph.hash(pin)


def verify_pin(pin: str, pin_hash: str) -> bool:
    try:
        return _ph.verify(pin_hash, pin)
    except (VerifyMismatchError, Exception):
        return False


def hash_token(raw_token: str) -> str:
    return hashlib.sha256(raw_token.encode("utf-8")).hexdigest()


def create_access_token(user_id: str, full_name: str) -> str:
    now = datetime.now(timezone.utc)
    payload = {
        "sub": user_id,
        "name": full_name,
        "type": "access",
        "jti": secrets.token_urlsafe(12),
        "iat": int(now.timestamp()),
        "exp": int((now + timedelta(minutes=settings.access_token_expire_minutes)).timestamp()),
    }
    return jwt.encode(payload, settings.resolved_jwt_secret(), algorithm=settings.jwt_algorithm)


def create_refresh_token() -> tuple[str, str, datetime]:
    raw = secrets.token_urlsafe(48)
    expires = datetime.now(timezone.utc) + timedelta(days=settings.refresh_token_expire_days)
    return raw, hash_token(raw), expires


def decode_access_token(token: str) -> Optional[dict]:
    try:
        payload = jwt.decode(
            token,
            settings.resolved_jwt_secret(),
            algorithms=[settings.jwt_algorithm],
            options={"require": ["sub", "exp", "type"]},
        )
        if payload.get("type") != "access":
            return None
        return payload
    except jwt.PyJWTError:
        return None
