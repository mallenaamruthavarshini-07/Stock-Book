from __future__ import annotations

import uuid
from datetime import datetime, timezone

from sqlalchemy import (
    BigInteger,
    Boolean,
    Column,
    DateTime,
    Float,
    ForeignKey,
    Index,
    Integer,
    Numeric,
    String,
    Text,
    UniqueConstraint,
    create_engine,
)
from sqlalchemy.orm import declarative_base, sessionmaker

from app.core.security import settings

_db_url = settings.resolved_database_url()
connect_args = {"check_same_thread": False} if _db_url.startswith("sqlite") else {}
engine = create_engine(_db_url, pool_pre_ping=True, connect_args=connect_args)
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False)
Base = declarative_base()


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def now_ms() -> int:
    return int(utc_now().timestamp() * 1000)


def new_id() -> str:
    return str(uuid.uuid4())


class User(Base):
    """Independent shop owner identified by UUID and normalized Name + Argon2id PIN hash."""
    __tablename__ = "users"

    id = Column(String(36), primary_key=True, default=new_id)
    username_key = Column(String(160), unique=True, nullable=False, index=True)
    full_name = Column(String(160), nullable=False)
    business_name = Column(String(160), nullable=False, default="")
    pin_hash = Column(String(255), nullable=False)
    is_active = Column(Boolean, nullable=False, default=True)
    created_at = Column(DateTime(timezone=True), default=utc_now, nullable=False)
    updated_at = Column(DateTime(timezone=True), default=utc_now, onupdate=utc_now, nullable=False)


class AuthRateLimit(Base):
    """Tracks repeated failed PIN attempts per normalized shop name to prevent brute-force."""
    __tablename__ = "auth_rate_limits"

    username_key = Column(String(160), primary_key=True)
    failed_attempts = Column(Integer, nullable=False, default=0)
    locked_until = Column(DateTime(timezone=True), nullable=True)
    updated_at = Column(DateTime(timezone=True), default=utc_now, onupdate=utc_now, nullable=False)


class RefreshToken(Base):
    __tablename__ = "refresh_tokens"
    __table_args__ = (
        Index("ix_refresh_user_device", "user_id", "device_id"),
    )

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    token_hash = Column(String(64), unique=True, nullable=False, index=True)
    device_id = Column(String(128), nullable=False)
    expires_at = Column(DateTime(timezone=True), nullable=False)
    revoked_at = Column(DateTime(timezone=True), nullable=True)
    replaced_by_id = Column(String(36), nullable=True)
    created_at = Column(DateTime(timezone=True), default=utc_now, nullable=False)


class Category(Base):
    __tablename__ = "categories"
    __table_args__ = (Index("ix_categories_user_updated", "user_id", "updated_at"),)

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    name = Column(String(120), nullable=False)
    color_hex = Column(String(16), nullable=False, default="#E17A35")
    description = Column(Text, nullable=False, default="")
    version = Column(Integer, nullable=False, default=1)
    updated_at = Column(BigInteger, nullable=False, default=now_ms)
    deleted_at = Column(BigInteger, nullable=True)


class Supplier(Base):
    __tablename__ = "suppliers"
    __table_args__ = (Index("ix_suppliers_user_updated", "user_id", "updated_at"),)

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    name = Column(String(160), nullable=False)
    contact_person = Column(String(160), nullable=False, default="")
    phone = Column(String(40), nullable=False, default="")
    address = Column(Text, nullable=False, default="")
    notes = Column(Text, nullable=False, default="")
    version = Column(Integer, nullable=False, default=1)
    updated_at = Column(BigInteger, nullable=False, default=now_ms)
    deleted_at = Column(BigInteger, nullable=True)


class Product(Base):
    __tablename__ = "products"
    __table_args__ = (Index("ix_products_user_updated", "user_id", "updated_at"),)

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    category_id = Column(String(36), nullable=True)
    supplier_id = Column(String(36), nullable=True)
    name = Column(String(200), nullable=False)
    unit = Column(String(32), nullable=False, default="pcs")
    cost_price = Column(Numeric(14, 2), nullable=False, default=0)
    selling_price = Column(Numeric(14, 2), nullable=False, default=0)
    current_qty = Column(Numeric(14, 3), nullable=False, default=0)
    reorder_level = Column(Numeric(14, 3), nullable=False, default=5)
    notes = Column(Text, nullable=False, default="")
    version = Column(Integer, nullable=False, default=1)
    updated_at = Column(BigInteger, nullable=False, default=now_ms)
    deleted_at = Column(BigInteger, nullable=True)


class SubProduct(Base):
    __tablename__ = "sub_products"
    __table_args__ = (
        Index("ix_sub_products_user_updated", "user_id", "updated_at"),
        Index("ix_sub_products_product", "user_id", "product_id"),
    )

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    product_id = Column(String(36), nullable=False)
    name = Column(String(200), nullable=False)
    weight_value = Column(Float, nullable=False, default=0)
    weight_unit = Column(String(16), nullable=False, default="g")
    current_qty = Column(Numeric(14, 3), nullable=False, default=0)
    old_stock_qty = Column(Numeric(14, 3), nullable=False, default=0)
    new_stock_qty = Column(Numeric(14, 3), nullable=False, default=0)
    version = Column(Integer, nullable=False, default=1)
    updated_at = Column(BigInteger, nullable=False, default=now_ms)
    deleted_at = Column(BigInteger, nullable=True)


class StockMovement(Base):
    __tablename__ = "stock_movements"
    __table_args__ = (
        UniqueConstraint("user_id", "client_op_id", name="uq_movement_user_op"),
        Index("ix_movements_user_created", "user_id", "created_at"),
        Index("ix_movements_user_sub", "user_id", "sub_product_id"),
    )

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    product_id = Column(String(36), nullable=False)
    product_name = Column(String(200), nullable=False, default="")
    sub_product_id = Column(String(36), nullable=True)
    sub_product_name = Column(String(200), nullable=False, default="")
    weight_label = Column(String(48), nullable=False, default="")
    movement_type = Column(String(24), nullable=False)
    qty_delta = Column(Float, nullable=False)
    qty_before = Column(Float, nullable=False)
    qty_after = Column(Float, nullable=False)
    unit_cost = Column(Float, nullable=False, default=0)
    reference_type = Column(String(32), nullable=True)
    reference_id = Column(String(36), nullable=True)
    note = Column(Text, nullable=False, default="")
    client_op_id = Column(String(64), nullable=False)
    created_at = Column(BigInteger, nullable=False, default=now_ms)


class Sale(Base):
    __tablename__ = "sales"
    __table_args__ = (
        Index("ix_sales_user_updated", "user_id", "updated_at"),
        Index("ix_sales_user_date", "user_id", "sale_date"),
    )

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    customer_name = Column(String(160), nullable=False, default="")
    invoice_number = Column(String(64), nullable=False, default="")
    sale_date = Column(BigInteger, nullable=False, default=now_ms)
    subtotal = Column(Numeric(14, 3), nullable=False, default=0)
    tax_amount = Column(Numeric(14, 2), nullable=False, default=0)
    discount_amount = Column(Numeric(14, 2), nullable=False, default=0)
    total_amount = Column(Numeric(14, 3), nullable=False, default=0)
    payment_method = Column(String(32), nullable=False, default="CASH")
    payment_status = Column(String(32), nullable=False, default="PAID")
    notes = Column(Text, nullable=False, default="")
    version = Column(Integer, nullable=False, default=1)
    created_at = Column(BigInteger, nullable=False, default=now_ms)
    updated_at = Column(BigInteger, nullable=False, default=now_ms)
    deleted_at = Column(BigInteger, nullable=True)


class SaleItem(Base):
    __tablename__ = "sale_items"
    __table_args__ = (
        Index("ix_sale_items_user_sale", "user_id", "sale_id"),
        Index("ix_sale_items_user_updated", "user_id", "updated_at"),
    )

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    sale_id = Column(String(36), nullable=False)
    product_id = Column(String(36), nullable=False)
    product_name = Column(String(200), nullable=False, default="")
    sub_product_id = Column(String(36), nullable=True)
    sub_product_name = Column(String(200), nullable=False, default="")
    weight_label = Column(String(48), nullable=False, default="")
    quantity = Column(Numeric(14, 3), nullable=False, default=0)
    unit_price = Column(Numeric(14, 2), nullable=False, default=0)
    unit_cost = Column(Numeric(14, 2), nullable=False, default=0)
    line_total = Column(Numeric(14, 3), nullable=False, default=0)
    version = Column(Integer, nullable=False, default=1)
    updated_at = Column(BigInteger, nullable=False, default=now_ms)
    deleted_at = Column(BigInteger, nullable=True)


class SyncConflict(Base):
    __tablename__ = "sync_conflicts"
    __table_args__ = (Index("ix_conflicts_user_status", "user_id", "status"),)

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    entity_type = Column(String(32), nullable=False)
    entity_id = Column(String(36), nullable=False)
    base_version = Column(Integer, nullable=False)
    server_version = Column(Integer, nullable=False)
    client_payload_json = Column(Text, nullable=False)
    server_payload_json = Column(Text, nullable=False)
    status = Column(String(20), nullable=False, default="OPEN")
    resolution_choice = Column(String(32), nullable=True)
    created_at = Column(BigInteger, nullable=False, default=now_ms)


class IdempotencyKey(Base):
    __tablename__ = "idempotency_keys"
    __table_args__ = (UniqueConstraint("user_id", "key", name="uq_idem_user_key"),)

    id = Column(String(36), primary_key=True, default=new_id)
    user_id = Column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    key = Column(String(128), nullable=False)
    response_json = Column(Text, nullable=False)
    created_at = Column(DateTime(timezone=True), default=utc_now, nullable=False)


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
