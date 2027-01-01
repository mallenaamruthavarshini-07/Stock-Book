from __future__ import annotations

import json
import re
import time
from datetime import timedelta, timezone
from typing import List, Optional

from fastapi import Depends, FastAPI, Header, HTTPException, Query, Request, Response, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from sqlalchemy import select, text
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.core.security import (
    create_access_token,
    create_refresh_token,
    decode_access_token,
    hash_pin,
    hash_token,
    normalize_username,
    settings,
    verify_pin,
)
from app.models.db_models import (
    AuthRateLimit,
    Base,
    Category,
    IdempotencyKey,
    Product,
    RefreshToken,
    Sale,
    SaleItem,
    StockMovement,
    SubProduct,
    Supplier,
    SyncConflict,
    User,
    engine,
    get_db,
    now_ms,
    utc_now,
)

app = FastAPI(title="MY STOCK BOOK API", version="2.0.0")

# Strict CORS allowlist (never wildcard with credentials)
if settings.allowed_origins.strip():
    origins = [o.strip() for o in settings.allowed_origins.split(",") if o.strip() and o.strip() != "*"]
    if origins:
        app.add_middleware(
            CORSMiddleware,
            allow_origins=origins,
            allow_credentials=True,
            allow_methods=["GET", "POST", "OPTIONS"],
            allow_headers=["Authorization", "Content-Type", "X-Device-Id"],
        )


@app.middleware("http")
async def add_security_headers(request: Request, call_next) -> Response:
    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    if request.url.scheme == "https" or request.headers.get("x-forwarded-proto") == "https":
        response.headers["Strict-Transport-Security"] = "max-age=31536000; includeSubDomains"
    return response


@app.on_event("startup")
def on_startup() -> None:
    # Validate JWT secret immediately on production boot
    settings.resolved_jwt_secret()
    # Keep SQLite dev/test startup effortless; production runs Alembic migrations via start.sh
    if settings.resolved_database_url().startswith("sqlite"):
        Base.metadata.create_all(bind=engine)


# ─── Schemas (Name + Personal PIN ONLY — no email, phone, OTP, or password) ───

_PIN_RE = re.compile(r"^[0-9]{4,8}$")


class PinAuthRequest(BaseModel):
    full_name: str = Field(..., min_length=2, max_length=160)
    pin: str = Field(..., min_length=4, max_length=8)
    business_name: str = Field(default="", max_length=160)
    device_id: str = Field(default="android-device", max_length=128)


class ChangePinRequest(BaseModel):
    current_pin: str = Field(..., min_length=4, max_length=8)
    new_pin: str = Field(..., min_length=4, max_length=8)


class RefreshRequest(BaseModel):
    refresh_token: str = Field(..., min_length=16, max_length=512)
    device_id: str = Field(default="android-device", max_length=128)


class SyncOpIn(BaseModel):
    client_op_id: str = Field(..., min_length=1, max_length=128)
    entity_type: str = Field(..., min_length=1, max_length=32)
    entity_id: str = Field(..., min_length=1, max_length=64)
    operation: str = Field(..., min_length=1, max_length=16)
    base_version: int = 0
    payload_json: str = Field(..., max_length=65536)


class SyncPushIn(BaseModel):
    device_id: str = Field(default="android-device", max_length=128)
    operations: List[SyncOpIn] = Field(..., max_length=100)


class ResolveConflictIn(BaseModel):
    resolution: str = Field(..., min_length=1, max_length=32)
    merged_payload_json: Optional[str] = None


# ─── Helpers ───

def _validate_pin_format(pin: str) -> str:
    clean = pin.strip()
    if not _PIN_RE.match(clean):
        raise HTTPException(status_code=400, detail="Personal PIN must be 4 to 8 digits.")
    return clean


def _ensure_utc(dt: datetime) -> datetime:
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def _check_rate_limit(username_key: str, db: Session) -> None:
    row = db.execute(select(AuthRateLimit).where(AuthRateLimit.username_key == username_key)).scalar_one_or_none()
    if row and row.locked_until and _ensure_utc(row.locked_until) > utc_now():
        retry_s = int((_ensure_utc(row.locked_until) - utc_now()).total_seconds()) + 1
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS,
            detail=f"Too many incorrect PIN attempts. Try again in {retry_s}s.",
        )


def _record_failed_pin(username_key: str, db: Session) -> None:
    row = db.execute(select(AuthRateLimit).where(AuthRateLimit.username_key == username_key)).scalar_one_or_none()
    if not row:
        row = AuthRateLimit(username_key=username_key, failed_attempts=1)
        db.add(row)
    else:
        row.failed_attempts += 1
    if row.failed_attempts >= settings.max_pin_attempts:
        row.locked_until = utc_now() + timedelta(seconds=settings.pin_lockout_seconds)
        row.failed_attempts = 0
    db.commit()


def _clear_rate_limit(username_key: str, db: Session) -> None:
    row = db.execute(select(AuthRateLimit).where(AuthRateLimit.username_key == username_key)).scalar_one_or_none()
    if row:
        db.delete(row)
        db.commit()


def _issue_tokens(user: User, device_id: str, db: Session, replacing_row: Optional[RefreshToken] = None) -> dict:
    access = create_access_token(user.id, user.full_name)
    raw_ref, ref_hash, exp = create_refresh_token()
    new_row = RefreshToken(
        user_id=user.id,
        token_hash=ref_hash,
        device_id=device_id[:128],
        expires_at=exp,
    )
    db.add(new_row)
    db.flush()
    if replacing_row is not None:
        replacing_row.revoked_at = utc_now()
        replacing_row.replaced_by_id = new_row.id
    db.commit()
    return {
        "access_token": access,
        "refresh_token": raw_ref,
        "token_type": "bearer",
        "user": {
            "id": user.id,
            "full_name": user.full_name,
            "business_name": user.business_name,
        },
    }


def _safe_float(val, default: float = 0.0) -> float:
    try:
        return float(val)
    except (TypeError, ValueError):
        return default


def _safe_int(val, default: int = 0) -> int:
    try:
        return int(val)
    except (TypeError, ValueError):
        return default


# ─── Auth dependency (ALWAYS derives user identity from verified JWT) ───

def get_current_user(
    authorization: Optional[str] = Header(default=None),
    db: Session = Depends(get_db),
) -> User:
    if not authorization or not authorization.lower().startswith("bearer "):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Missing bearer token")
    token = authorization.split(" ", 1)[1].strip()
    payload = decode_access_token(token)
    if not payload or "sub" not in payload:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid or expired token")
    user = db.execute(select(User).where(User.id == payload["sub"], User.is_active == True)).scalar_one_or_none()
    if not user:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="User not found")
    return user


# ─── Health Check ───

@app.get("/api/v1/health")
def health(db: Session = Depends(get_db)):
    try:
        db.execute(text("SELECT 1"))
        db_status = "ok"
    except Exception:
        raise HTTPException(status_code=503, detail="Database unavailable")
    return {"status": "ok", "db": db_status, "version": "2.0.0"}


# ─── Authentication Routes (Name + Personal PIN ONLY) ───

@app.post("/api/v1/auth/register", status_code=201)
def register(body: PinAuthRequest, db: Session = Depends(get_db)):
    full_name = body.full_name.strip()
    if len(full_name) < 2:
        raise HTTPException(status_code=400, detail="Name must be at least 2 characters.")
    pin = _validate_pin_format(body.pin)
    key = normalize_username(full_name)

    existing = db.execute(select(User).where(User.username_key == key)).scalar_one_or_none()
    if existing:
        raise HTTPException(status_code=409, detail="An account with this name already exists. Please log in with your PIN.")

    user = User(
        username_key=key,
        full_name=full_name,
        business_name=body.business_name.strip() or full_name,
        pin_hash=hash_pin(pin),
    )
    db.add(user)
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(status_code=409, detail="An account with this name already exists.")
    db.refresh(user)
    return _issue_tokens(user, body.device_id, db)


@app.post("/api/v1/auth/login")
def login(body: PinAuthRequest, db: Session = Depends(get_db)):
    full_name = body.full_name.strip()
    pin = _validate_pin_format(body.pin)
    key = normalize_username(full_name)
    _check_rate_limit(key, db)

    user = db.execute(select(User).where(User.username_key == key, User.is_active == True)).scalar_one_or_none()
    if not user or not verify_pin(pin, user.pin_hash):
        _record_failed_pin(key, db)
        raise HTTPException(status_code=401, detail="Invalid name or personal PIN.")

    _clear_rate_limit(key, db)
    return _issue_tokens(user, body.device_id, db)


@app.post("/api/v1/auth/continue")
def continue_with_name_and_pin(body: PinAuthRequest, db: Session = Depends(get_db)):
    """Single-button auth matching the Android Welcome screen: creates new account or signs into existing one."""
    full_name = body.full_name.strip()
    if len(full_name) < 2:
        raise HTTPException(status_code=400, detail="Name must be at least 2 characters.")
    pin = _validate_pin_format(body.pin)
    key = normalize_username(full_name)
    _check_rate_limit(key, db)

    user = db.execute(select(User).where(User.username_key == key, User.is_active == True)).scalar_one_or_none()
    if user:
        if not verify_pin(pin, user.pin_hash):
            _record_failed_pin(key, db)
            raise HTTPException(status_code=401, detail="Incorrect personal PIN for this name.")
        _clear_rate_limit(key, db)
        return _issue_tokens(user, body.device_id, db)

    created = User(
        username_key=key,
        full_name=full_name,
        business_name=body.business_name.strip() or full_name,
        pin_hash=hash_pin(pin),
    )
    db.add(created)
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(status_code=409, detail="Account created concurrently. Please retry login.")
    db.refresh(created)
    return _issue_tokens(created, body.device_id, db)


@app.post("/api/v1/auth/refresh")
def refresh(body: RefreshRequest, db: Session = Depends(get_db)):
    tok_hash = hash_token(body.refresh_token)
    row = db.execute(select(RefreshToken).where(RefreshToken.token_hash == tok_hash)).scalar_one_or_none()
    if not row:
        raise HTTPException(status_code=401, detail="Invalid refresh token.")

    # Reuse detection: if an already-rotated token is replayed, revoke all tokens for this user + device
    if row.revoked_at is not None:
        db.execute(
            RefreshToken.__table__.update()
            .where(RefreshToken.user_id == row.user_id, RefreshToken.device_id == row.device_id, RefreshToken.revoked_at == None)
            .values(revoked_at=utc_now())
        )
        db.commit()
        raise HTTPException(status_code=401, detail="Refresh token was already rotated. Please sign in again.")

    if _ensure_utc(row.expires_at) <= utc_now():
        row.revoked_at = utc_now()
        db.commit()
        raise HTTPException(status_code=401, detail="Refresh token expired.")

    user = db.execute(select(User).where(User.id == row.user_id, User.is_active == True)).scalar_one_or_none()
    if not user:
        raise HTTPException(status_code=401, detail="User not found.")
    return _issue_tokens(user, body.device_id or row.device_id, db, replacing_row=row)


@app.post("/api/v1/auth/logout")
def logout(body: RefreshRequest, db: Session = Depends(get_db)):
    tok_hash = hash_token(body.refresh_token)
    row = db.execute(select(RefreshToken).where(RefreshToken.token_hash == tok_hash)).scalar_one_or_none()
    if row and row.revoked_at is None:
        row.revoked_at = utc_now()
        db.commit()
    return {"status": "logged_out"}


@app.post("/api/v1/auth/change-pin")
def change_pin(
    body: ChangePinRequest,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    cur_pin = _validate_pin_format(body.current_pin)
    new_pin = _validate_pin_format(body.new_pin)
    if not verify_pin(cur_pin, user.pin_hash):
        raise HTTPException(status_code=401, detail="Current PIN is incorrect.")
    user.pin_hash = hash_pin(new_pin)
    db.commit()
    return {"status": "pin_updated"}


@app.delete("/api/v1/auth/account", status_code=204)
def delete_account(
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """Permanently delete the authenticated account and all user-owned cloud records."""
    db.execute(
        AuthRateLimit.__table__.delete().where(
            AuthRateLimit.username_key == user.username_key
        )
    )
    db.delete(user)
    db.commit()
    return Response(status_code=204)


@app.get("/api/v1/me")
def me(user: User = Depends(get_current_user)):
    return {
        "id": user.id,
        "full_name": user.full_name,
        "business_name": user.business_name,
    }


# ─── Synchronization APIs (Strict user_id derived from JWT) ───

def _product_snapshot(rec: Product) -> str:
    return json.dumps({
        "category_id": rec.category_id,
        "supplier_id": rec.supplier_id,
        "name": rec.name,
        "unit": rec.unit,
        "cost_price": float(rec.cost_price),
        "selling_price": float(rec.selling_price),
        "current_qty": float(rec.current_qty),
        "reorder_level": float(rec.reorder_level),
        "notes": rec.notes,
    })


def _sub_product_snapshot(rec: SubProduct) -> str:
    return json.dumps({
        "product_id": rec.product_id,
        "name": rec.name,
        "weight_value": float(rec.weight_value),
        "weight_unit": rec.weight_unit,
        "current_qty": float(rec.current_qty),
        "old_stock_qty": float(rec.old_stock_qty),
        "new_stock_qty": float(rec.new_stock_qty),
    })


def _sale_snapshot(rec: Sale) -> str:
    return json.dumps({
        "customer_name": rec.customer_name,
        "invoice_number": rec.invoice_number,
        "sale_date": int(rec.sale_date),
        "subtotal": float(rec.subtotal),
        "tax_amount": float(rec.tax_amount),
        "discount_amount": float(rec.discount_amount),
        "total_amount": float(rec.total_amount),
        "payment_method": rec.payment_method,
        "payment_status": rec.payment_status,
        "notes": rec.notes,
        "created_at": int(rec.created_at),
    })


def _sale_item_snapshot(rec: SaleItem) -> str:
    return json.dumps({
        "sale_id": rec.sale_id,
        "product_id": rec.product_id,
        "product_name": rec.product_name,
        "sub_product_id": rec.sub_product_id,
        "sub_product_name": rec.sub_product_name,
        "weight_label": rec.weight_label,
        "quantity": float(rec.quantity),
        "unit_price": float(rec.unit_price),
        "unit_cost": float(rec.unit_cost),
        "line_total": float(rec.line_total),
    })


def _record_conflict(user_id: str, entity_type: str, entity_id: str, base_version: int, server_version: int, client_json: str, server_json: str, client_op_id: str, db: Session) -> dict:
    db.add(SyncConflict(
        user_id=user_id,
        entity_type=entity_type,
        entity_id=entity_id,
        base_version=base_version,
        server_version=server_version,
        client_payload_json=client_json,
        server_payload_json=server_json,
    ))
    db.commit()
    return {
        "client_op_id": client_op_id,
        "status": "CONFLICT",
        "server_version": server_version,
        "server_payload_json": server_json,
        "message": "Record modified on another device",
    }


def _monotonic_ts(current_ts: Optional[int]) -> int:
    ts = now_ms()
    if current_ts is not None and ts <= current_ts:
        return current_ts + 1
    return ts


@app.post("/api/v1/sync/push")
def sync_push(body: SyncPushIn, user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    results = []
    for op in body.operations:
        dup = db.execute(
            select(IdempotencyKey).where(IdempotencyKey.user_id == user.id, IdempotencyKey.key == op.client_op_id)
        ).scalar_one_or_none()
        if dup:
            results.append({"client_op_id": op.client_op_id, "status": "DUPLICATE_IGNORED"})
            continue

        try:
            payload = json.loads(op.payload_json)
            if not isinstance(payload, dict):
                raise ValueError("Payload must be a JSON object")
        except (json.JSONDecodeError, ValueError):
            results.append({"client_op_id": op.client_op_id, "status": "VALIDATION_ERROR", "message": "Invalid JSON object"})
            continue

        op_type = op.operation.upper()
        if op_type not in ("CREATE", "UPDATE", "DELETE"):
            results.append({"client_op_id": op.client_op_id, "status": "VALIDATION_ERROR", "message": "Invalid operation"})
            continue

        if op.entity_type == "product":
            rec = db.execute(select(Product).where(Product.user_id == user.id, Product.id == op.entity_id)).scalar_one_or_none()
            if rec and op_type == "UPDATE" and op.base_version < rec.version:
                results.append(_record_conflict(user.id, "product", rec.id, op.base_version, rec.version, op.payload_json, _product_snapshot(rec), op.client_op_id, db))
                continue
            ts = _monotonic_ts(rec.updated_at if rec else None)
            if not rec:
                rec = Product(id=op.entity_id, user_id=user.id, name=str(payload.get("name", ""))[:200], version=0)
                db.add(rec)
            if op_type == "DELETE":
                rec.deleted_at = _safe_int(payload.get("deleted_at"), ts)
            else:
                rec.name = str(payload.get("name", rec.name))[:200]
                rec.category_id = payload.get("category_id")
                rec.supplier_id = payload.get("supplier_id")
                rec.unit = str(payload.get("unit", rec.unit))[:32]
                rec.cost_price = _safe_float(payload.get("cost_price"), float(rec.cost_price or 0))
                rec.selling_price = _safe_float(payload.get("selling_price"), float(rec.selling_price or 0))
                rec.current_qty = max(0.0, _safe_float(payload.get("current_qty"), float(rec.current_qty or 0)))
                rec.reorder_level = max(0.0, _safe_float(payload.get("reorder_level"), float(rec.reorder_level or 0)))
                rec.notes = str(payload.get("notes", rec.notes))
            rec.version = (rec.version or 0) + 1
            rec.updated_at = ts
            res_obj = {"client_op_id": op.client_op_id, "status": "APPLIED", "server_version": rec.version}

        elif op.entity_type == "sub_product":
            rec = db.execute(select(SubProduct).where(SubProduct.user_id == user.id, SubProduct.id == op.entity_id)).scalar_one_or_none()
            if rec and op_type == "UPDATE" and op.base_version < rec.version:
                results.append(_record_conflict(user.id, "sub_product", rec.id, op.base_version, rec.version, op.payload_json, _sub_product_snapshot(rec), op.client_op_id, db))
                continue
            ts = _monotonic_ts(rec.updated_at if rec else None)
            if not rec:
                rec = SubProduct(
                    id=op.entity_id,
                    user_id=user.id,
                    product_id=str(payload.get("product_id", ""))[:36],
                    name=str(payload.get("name", ""))[:200],
                    version=0,
                )
                db.add(rec)
            if op_type == "DELETE":
                rec.deleted_at = _safe_int(payload.get("deleted_at"), ts)
            else:
                rec.product_id = str(payload.get("product_id", rec.product_id))[:36]
                rec.name = str(payload.get("name", rec.name))[:200]
                rec.weight_value = max(0.0, _safe_float(payload.get("weight_value"), float(rec.weight_value or 0)))
                rec.weight_unit = "kg" if str(payload.get("weight_unit", rec.weight_unit or "g")).lower() == "kg" else "g"
                rec.current_qty = max(0.0, _safe_float(payload.get("current_qty"), float(rec.current_qty or 0)))
                rec.old_stock_qty = max(0.0, _safe_float(payload.get("old_stock_qty"), float(rec.old_stock_qty or 0)))
                rec.new_stock_qty = max(0.0, _safe_float(payload.get("new_stock_qty"), float(rec.new_stock_qty or 0)))
            rec.version = (rec.version or 0) + 1
            rec.updated_at = ts
            res_obj = {"client_op_id": op.client_op_id, "status": "APPLIED", "server_version": rec.version}

        elif op.entity_type == "sale":
            rec = db.execute(select(Sale).where(Sale.user_id == user.id, Sale.id == op.entity_id)).scalar_one_or_none()
            if rec and op_type == "UPDATE" and op.base_version < rec.version:
                results.append(_record_conflict(user.id, "sale", rec.id, op.base_version, rec.version, op.payload_json, _sale_snapshot(rec), op.client_op_id, db))
                continue
            ts = _monotonic_ts(rec.updated_at if rec else None)
            if not rec:
                rec = Sale(id=op.entity_id, user_id=user.id, version=0, created_at=_safe_int(payload.get("created_at"), ts))
                db.add(rec)
            if op_type == "DELETE":
                rec.deleted_at = _safe_int(payload.get("deleted_at"), ts)
            else:
                rec.customer_name = str(payload.get("customer_name", rec.customer_name))[:160]
                rec.invoice_number = str(payload.get("invoice_number", rec.invoice_number))[:64]
                rec.sale_date = _safe_int(payload.get("sale_date"), int(rec.sale_date or ts))
                rec.subtotal = _safe_float(payload.get("subtotal"), float(rec.subtotal or 0))
                rec.tax_amount = _safe_float(payload.get("tax_amount"), float(rec.tax_amount or 0))
                rec.discount_amount = _safe_float(payload.get("discount_amount"), float(rec.discount_amount or 0))
                rec.total_amount = _safe_float(payload.get("total_amount"), float(rec.total_amount or 0))
                rec.payment_method = str(payload.get("payment_method", rec.payment_method))[:32]
                rec.payment_status = str(payload.get("payment_status", rec.payment_status))[:32]
                rec.notes = str(payload.get("notes", rec.notes))
                if payload.get("deleted_at") is not None:
                    rec.deleted_at = _safe_int(payload.get("deleted_at"), ts)
            rec.version = (rec.version or 0) + 1
            rec.updated_at = ts
            res_obj = {"client_op_id": op.client_op_id, "status": "APPLIED", "server_version": rec.version}

        elif op.entity_type == "sale_item":
            rec = db.execute(select(SaleItem).where(SaleItem.user_id == user.id, SaleItem.id == op.entity_id)).scalar_one_or_none()
            if rec and op_type == "UPDATE" and op.base_version < rec.version:
                results.append(_record_conflict(user.id, "sale_item", rec.id, op.base_version, rec.version, op.payload_json, _sale_item_snapshot(rec), op.client_op_id, db))
                continue
            ts = _monotonic_ts(rec.updated_at if rec else None)
            if not rec:
                rec = SaleItem(
                    id=op.entity_id,
                    user_id=user.id,
                    sale_id=str(payload.get("sale_id", ""))[:36],
                    product_id=str(payload.get("product_id", ""))[:36],
                    version=0,
                )
                db.add(rec)
            if op_type == "DELETE":
                rec.deleted_at = _safe_int(payload.get("deleted_at"), ts)
            else:
                rec.sale_id = str(payload.get("sale_id", rec.sale_id))[:36]
                rec.product_id = str(payload.get("product_id", rec.product_id))[:36]
                rec.product_name = str(payload.get("product_name", rec.product_name))[:200]
                rec.sub_product_id = payload.get("sub_product_id")
                rec.sub_product_name = str(payload.get("sub_product_name", rec.sub_product_name))[:200]
                rec.weight_label = str(payload.get("weight_label", rec.weight_label))[:48]
                rec.quantity = max(0.0, _safe_float(payload.get("quantity"), float(rec.quantity or 0)))
                rec.unit_price = _safe_float(payload.get("unit_price"), float(rec.unit_price or 0))
                rec.unit_cost = _safe_float(payload.get("unit_cost"), float(rec.unit_cost or 0))
                rec.line_total = _safe_float(payload.get("line_total"), float(rec.line_total or 0))
            rec.version = (rec.version or 0) + 1
            rec.updated_at = ts
            res_obj = {"client_op_id": op.client_op_id, "status": "APPLIED", "server_version": rec.version}

        elif op.entity_type == "category":
            rec = db.execute(select(Category).where(Category.user_id == user.id, Category.id == op.entity_id)).scalar_one_or_none()
            ts = _monotonic_ts(rec.updated_at if rec else None)
            if rec and op_type == "UPDATE" and op.base_version < rec.version:
                server_json = json.dumps({"name": rec.name, "color_hex": rec.color_hex, "description": rec.description})
                results.append(_record_conflict(user.id, "category", rec.id, op.base_version, rec.version, op.payload_json, server_json, op.client_op_id, db))
                continue
            if not rec:
                rec = Category(id=op.entity_id, user_id=user.id, name=str(payload.get("name", ""))[:120], version=0)
                db.add(rec)
            if op_type == "DELETE":
                rec.deleted_at = _safe_int(payload.get("deleted_at"), ts)
            else:
                rec.name = str(payload.get("name", rec.name))[:120]
                rec.color_hex = str(payload.get("color_hex", rec.color_hex))[:16]
                rec.description = str(payload.get("description", rec.description))
            rec.version = (rec.version or 0) + 1
            rec.updated_at = ts
            res_obj = {"client_op_id": op.client_op_id, "status": "APPLIED", "server_version": rec.version}

        elif op.entity_type == "supplier":
            rec = db.execute(select(Supplier).where(Supplier.user_id == user.id, Supplier.id == op.entity_id)).scalar_one_or_none()
            ts = _monotonic_ts(rec.updated_at if rec else None)
            if rec and op_type == "UPDATE" and op.base_version < rec.version:
                server_json = json.dumps({
                    "name": rec.name, "contact_person": rec.contact_person,
                    "phone": rec.phone, "address": rec.address, "notes": rec.notes,
                })
                results.append(_record_conflict(user.id, "supplier", rec.id, op.base_version, rec.version, op.payload_json, server_json, op.client_op_id, db))
                continue
            if not rec:
                rec = Supplier(id=op.entity_id, user_id=user.id, name=str(payload.get("name", ""))[:160], version=0)
                db.add(rec)
            if op_type == "DELETE":
                rec.deleted_at = _safe_int(payload.get("deleted_at"), ts)
            else:
                rec.name = str(payload.get("name", rec.name))[:160]
                rec.contact_person = str(payload.get("contact_person", rec.contact_person))[:160]
                rec.phone = str(payload.get("phone", rec.phone))[:40]
                rec.address = str(payload.get("address", rec.address))
                rec.notes = str(payload.get("notes", rec.notes))
            rec.version = (rec.version or 0) + 1
            rec.updated_at = ts
            res_obj = {"client_op_id": op.client_op_id, "status": "APPLIED", "server_version": rec.version}

        elif op.entity_type == "movement":
            mov_client_op = str(payload.get("client_op_id", op.client_op_id))[:64]
            existing_mov = db.execute(
                select(StockMovement).where(StockMovement.user_id == user.id, StockMovement.client_op_id == mov_client_op)
            ).scalar_one_or_none()
            if existing_mov:
                res_obj = {"client_op_id": op.client_op_id, "status": "DUPLICATE_IGNORED", "server_version": 1}
            else:
                db.add(StockMovement(
                    id=op.entity_id,
                    user_id=user.id,
                    product_id=str(payload.get("product_id", ""))[:36],
                    product_name=str(payload.get("product_name", ""))[:200],
                    sub_product_id=payload.get("sub_product_id"),
                    sub_product_name=str(payload.get("sub_product_name", ""))[:200],
                    weight_label=str(payload.get("weight_label", ""))[:48],
                    movement_type=str(payload.get("movement_type", "IN"))[:24],
                    qty_delta=_safe_float(payload.get("qty_delta", 0)),
                    qty_before=_safe_float(payload.get("qty_before", 0)),
                    qty_after=_safe_float(payload.get("qty_after", 0)),
                    unit_cost=_safe_float(payload.get("unit_cost", 0)),
                    reference_type=payload.get("reference_type"),
                    reference_id=payload.get("reference_id"),
                    note=str(payload.get("note", "")),
                    client_op_id=mov_client_op,
                    created_at=_safe_int(payload.get("created_at"), now_ms()),
                ))
                res_obj = {"client_op_id": op.client_op_id, "status": "APPLIED", "server_version": 1}
        else:
            res_obj = {"client_op_id": op.client_op_id, "status": "VALIDATION_ERROR", "message": "Unsupported entity type"}

        db.add(IdempotencyKey(user_id=user.id, key=op.client_op_id, response_json=json.dumps(res_obj)))
        try:
            db.commit()
        except IntegrityError:
            db.rollback()
            res_obj = {"client_op_id": op.client_op_id, "status": "DUPLICATE_IGNORED"}
        results.append(res_obj)
    return {"results": results}


@app.get("/api/v1/sync/pull")
def sync_pull(
    cursor: str = Query(default="0"),
    limit: int = Query(default=200, ge=1, le=500),
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """Delta pull with timestamp cursor & strict per-user isolation across ALL entities."""
    since_ms = int(cursor) if cursor.isdigit() else 0
    combined: list[tuple[int, dict]] = []

    for cat in db.execute(select(Category).where(Category.user_id == user.id, Category.updated_at > since_ms).order_by(Category.updated_at.asc()).limit(limit)).scalars():
        combined.append((cat.updated_at, {
            "entity_type": "category", "entity_id": cat.id, "version": cat.version,
            "deleted_at": cat.deleted_at,
            "payload_json": json.dumps({"name": cat.name, "color_hex": cat.color_hex, "description": cat.description}),
        }))

    for sup in db.execute(select(Supplier).where(Supplier.user_id == user.id, Supplier.updated_at > since_ms).order_by(Supplier.updated_at.asc()).limit(limit)).scalars():
        combined.append((sup.updated_at, {
            "entity_type": "supplier", "entity_id": sup.id, "version": sup.version,
            "deleted_at": sup.deleted_at,
            "payload_json": json.dumps({
                "name": sup.name, "contact_person": sup.contact_person,
                "phone": sup.phone, "address": sup.address, "notes": sup.notes,
            }),
        }))

    for prod in db.execute(select(Product).where(Product.user_id == user.id, Product.updated_at > since_ms).order_by(Product.updated_at.asc()).limit(limit)).scalars():
        combined.append((prod.updated_at, {
            "entity_type": "product", "entity_id": prod.id, "version": prod.version,
            "deleted_at": prod.deleted_at,
            "payload_json": _product_snapshot(prod),
        }))

    for sp in db.execute(select(SubProduct).where(SubProduct.user_id == user.id, SubProduct.updated_at > since_ms).order_by(SubProduct.updated_at.asc()).limit(limit)).scalars():
        combined.append((sp.updated_at, {
            "entity_type": "sub_product", "entity_id": sp.id, "version": sp.version,
            "deleted_at": sp.deleted_at,
            "payload_json": _sub_product_snapshot(sp),
        }))

    for s in db.execute(select(Sale).where(Sale.user_id == user.id, Sale.updated_at > since_ms).order_by(Sale.updated_at.asc()).limit(limit)).scalars():
        combined.append((s.updated_at, {
            "entity_type": "sale", "entity_id": s.id, "version": s.version,
            "deleted_at": s.deleted_at,
            "payload_json": _sale_snapshot(s),
        }))

    for si in db.execute(select(SaleItem).where(SaleItem.user_id == user.id, SaleItem.updated_at > since_ms).order_by(SaleItem.updated_at.asc()).limit(limit)).scalars():
        combined.append((si.updated_at, {
            "entity_type": "sale_item", "entity_id": si.id, "version": si.version,
            "deleted_at": si.deleted_at,
            "payload_json": _sale_item_snapshot(si),
        }))

    for mov in db.execute(select(StockMovement).where(StockMovement.user_id == user.id, StockMovement.created_at > since_ms).order_by(StockMovement.created_at.asc()).limit(limit)).scalars():
        combined.append((mov.created_at, {
            "entity_type": "movement", "entity_id": mov.id, "version": 1, "deleted_at": None,
            "payload_json": json.dumps({
                "product_id": mov.product_id, "product_name": mov.product_name,
                "sub_product_id": mov.sub_product_id, "sub_product_name": mov.sub_product_name,
                "weight_label": mov.weight_label,
                "movement_type": mov.movement_type, "qty_delta": mov.qty_delta,
                "qty_before": mov.qty_before, "qty_after": mov.qty_after,
                "unit_cost": mov.unit_cost,
                "reference_type": mov.reference_type, "reference_id": mov.reference_id,
                "note": mov.note,
                "client_op_id": mov.client_op_id, "created_at": mov.created_at,
            }),
        }))

    combined.sort(key=lambda pair: pair[0])
    has_more = len(combined) > limit
    page = combined[:limit]
    next_cursor = str(page[-1][0]) if page else str(since_ms)
    return {"next_cursor": next_cursor, "has_more": has_more, "records": [r for _, r in page]}


@app.get("/api/v1/reports/summary")
def reports_summary(
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """Server-side inventory & sales analytics strictly isolated to the authenticated user."""
    products = db.execute(select(Product).where(Product.user_id == user.id, Product.deleted_at == None)).scalars().all()
    subs = db.execute(select(SubProduct).where(SubProduct.user_id == user.id, SubProduct.deleted_at == None)).scalars().all()
    active_sales = db.execute(select(Sale).where(Sale.user_id == user.id, Sale.deleted_at == None)).scalars().all()
    active_sale_ids = {s.id for s in active_sales}
    sale_items = [
        si for si in db.execute(select(SaleItem).where(SaleItem.user_id == user.id, SaleItem.deleted_at == None)).scalars().all()
        if si.sale_id in active_sale_ids
    ]
    movements = db.execute(select(StockMovement).where(StockMovement.user_id == user.id)).scalars().all()

    total_sold = sum(float(si.quantity) for si in sale_items)
    old_added = sum(m.qty_delta for m in movements if m.movement_type == "OLD_STOCK" and m.qty_delta > 0)
    new_added = sum(m.qty_delta for m in movements if m.movement_type in ("NEW_STOCK", "IN") and m.qty_delta > 0)
    remaining_stock = sum(float(sp.current_qty) for sp in subs)

    return {
        "user_id": user.id,
        "total_products": len(products),
        "total_sub_products": len(subs),
        "old_stock_added": old_added,
        "new_stock_added": new_added,
        "total_old_plus_new": old_added + new_added,
        "total_sold": total_sold,
        "remaining_stock": remaining_stock,
        "active_sales_count": len(active_sales),
    }


@app.post("/api/v1/sync/conflicts/{conflict_id}/resolve")
def resolve_conflict(
    conflict_id: str,
    body: ResolveConflictIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    c = db.execute(select(SyncConflict).where(SyncConflict.id == conflict_id, SyncConflict.user_id == user.id)).scalar_one_or_none()
    if not c:
        raise HTTPException(status_code=404, detail="Conflict not found")
    if body.resolution not in ("KEEP_LOCAL", "USE_SERVER", "MERGED"):
        raise HTTPException(status_code=400, detail="Unsupported resolution choice")
    c.status = "RESOLVED"
    c.resolution_choice = body.resolution
    db.commit()
    return {"status": "resolved"}
