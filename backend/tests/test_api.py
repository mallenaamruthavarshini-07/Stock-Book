import json
import uuid

from fastapi.testclient import TestClient

from app.main import app
from app.models.db_models import Base, engine

# CI does not run FastAPI lifespan hooks when TestClient is constructed without a context manager.
# Create the SQLite test schema explicitly before issuing API requests.
Base.metadata.create_all(bind=engine)
client = TestClient(app)


def _unique_name(prefix: str) -> str:
    return f"{prefix}_{uuid.uuid4().hex[:6]}"


def _register(full_name: str, pin: str, device_id: str):
    res = client.post(
        "/api/v1/auth/register",
        json={"full_name": full_name, "pin": pin, "device_id": device_id},
    )
    assert res.status_code == 201, res.text
    return res.json()


def _login(full_name: str, pin: str, device_id: str):
    res = client.post(
        "/api/v1/auth/login",
        json={"full_name": full_name, "pin": pin, "device_id": device_id},
    )
    assert res.status_code == 200, res.text
    return res.json()


def test_health():
    res = client.get("/api/v1/health")
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "ok"
    assert body["db"] == "ok"


def test_three_users_strict_isolation_and_multi_device_sync():
    # 1. Register three independent shop owners (Name + PIN only)
    amma_name = _unique_name("Amma")
    user2_name = _unique_name("Lakshmi")
    user3_name = _unique_name("Radha")

    amma_a = _register(amma_name, "1234", "phone-a")
    user2 = _register(user2_name, "5678", "phone-u2")
    user3 = _register(user3_name, "9012", "phone-u3")

    assert amma_a["user"]["id"] != user2["user"]["id"]
    assert user2["user"]["id"] != user3["user"]["id"]
    assert "pin_hash" not in amma_a["user"]

    h_amma_a = {"Authorization": f"Bearer {amma_a['access_token']}"}
    h_u2 = {"Authorization": f"Bearer {user2['access_token']}"}
    h_u3 = {"Authorization": f"Bearer {user3['access_token']}"}

    # 2. Amma logs into Phone B with the SAME account
    amma_b = _login(amma_name, "1234", "phone-b")
    assert amma_b["user"]["id"] == amma_a["user"]["id"]
    h_amma_b = {"Authorization": f"Bearer {amma_b['access_token']}"}

    prod_id = str(uuid.uuid4())
    sp_id = str(uuid.uuid4())
    mov_add_id = str(uuid.uuid4())
    sale_id = str(uuid.uuid4())
    sale_item_id = str(uuid.uuid4())
    mov_sale_id = str(uuid.uuid4())

    # 3. Phone A adds product, subproduct (Old 50 + New 30 = 80), and movement
    push_a = client.post("/api/v1/sync/push", headers=h_amma_a, json={
        "device_id": "phone-a",
        "operations": [
            {
                "client_op_id": f"op-p-{prod_id}",
                "entity_type": "product",
                "entity_id": prod_id,
                "operation": "CREATE",
                "base_version": 0,
                "payload_json": json.dumps({"name": "Santoor", "current_qty": 80}),
            },
            {
                "client_op_id": f"op-sp-{sp_id}",
                "entity_type": "sub_product",
                "entity_id": sp_id,
                "operation": "CREATE",
                "base_version": 0,
                "payload_json": json.dumps({
                    "product_id": prod_id, "name": "Santoor Soap",
                    "weight_value": 100, "weight_unit": "g",
                    "current_qty": 80, "old_stock_qty": 50, "new_stock_qty": 30,
                }),
            },
            {
                "client_op_id": f"op-m-{mov_add_id}",
                "entity_type": "movement",
                "entity_id": mov_add_id,
                "operation": "CREATE",
                "base_version": 0,
                "payload_json": json.dumps({
                    "product_id": prod_id, "product_name": "Santoor",
                    "sub_product_id": sp_id, "sub_product_name": "Santoor Soap",
                    "weight_label": "100 g", "movement_type": "OLD_STOCK",
                    "qty_delta": 50, "qty_before": 0, "qty_after": 50,
                    "client_op_id": f"op-m-{mov_add_id}",
                }),
            },
        ],
    })
    assert push_a.status_code == 200
    assert all(r["status"] == "APPLIED" for r in push_a.json()["results"])

    # 4. Duplicate push must be idempotently ignored
    dup = client.post("/api/v1/sync/push", headers=h_amma_a, json={
        "device_id": "phone-a",
        "operations": [{
            "client_op_id": f"op-p-{prod_id}",
            "entity_type": "product",
            "entity_id": prod_id,
            "operation": "CREATE",
            "base_version": 0,
            "payload_json": json.dumps({"name": "Santoor"}),
        }],
    })
    assert dup.json()["results"][0]["status"] == "DUPLICATE_IGNORED"

    # 5. Phone B pulls Amma's data and sees product + subproduct
    pull_b = client.get("/api/v1/sync/pull?cursor=0", headers=h_amma_b)
    assert pull_b.status_code == 200
    ids_b = {r["entity_id"] for r in pull_b.json()["records"]}
    assert prod_id in ids_b and sp_id in ids_b and mov_add_id in ids_b

    # 6. User 2 & User 3 MUST NOT see Amma's records
    for h_other in (h_u2, h_u3):
        pull_other = client.get("/api/v1/sync/pull?cursor=0", headers=h_other)
        assert pull_other.status_code == 200
        other_ids = {r["entity_id"] for r in pull_other.json()["records"]}
        assert prod_id not in other_ids
        assert sp_id not in other_ids
        assert mov_add_id not in other_ids

    # 7. Phone B records a sale (10 units) and pushes
    push_b = client.post("/api/v1/sync/push", headers=h_amma_b, json={
        "device_id": "phone-b",
        "operations": [
            {
                "client_op_id": f"op-sp-upd-{sp_id}",
                "entity_type": "sub_product",
                "entity_id": sp_id,
                "operation": "UPDATE",
                "base_version": 1,
                "payload_json": json.dumps({
                    "product_id": prod_id, "name": "Santoor Soap",
                    "weight_value": 100, "weight_unit": "g",
                    "current_qty": 70, "old_stock_qty": 40, "new_stock_qty": 30,
                }),
            },
            {
                "client_op_id": f"op-sale-{sale_id}",
                "entity_type": "sale",
                "entity_id": sale_id,
                "operation": "CREATE",
                "base_version": 0,
                "payload_json": json.dumps({"customer_name": "Santoor", "subtotal": 10, "total_amount": 10}),
            },
            {
                "client_op_id": f"op-si-{sale_item_id}",
                "entity_type": "sale_item",
                "entity_id": sale_item_id,
                "operation": "CREATE",
                "base_version": 0,
                "payload_json": json.dumps({
                    "sale_id": sale_id, "product_id": prod_id, "product_name": "Santoor",
                    "sub_product_id": sp_id, "sub_product_name": "Santoor Soap",
                    "weight_label": "100 g", "quantity": 10, "unit_price": 1, "line_total": 10,
                }),
            },
            {
                "client_op_id": f"op-ms-{mov_sale_id}",
                "entity_type": "movement",
                "entity_id": mov_sale_id,
                "operation": "CREATE",
                "base_version": 0,
                "payload_json": json.dumps({
                    "product_id": prod_id, "product_name": "Santoor",
                    "sub_product_id": sp_id, "sub_product_name": "Santoor Soap",
                    "weight_label": "100 g", "movement_type": "SALE",
                    "qty_delta": -10, "qty_before": 80, "qty_after": 70,
                    "reference_type": "sale", "reference_id": sale_id,
                    "client_op_id": f"op-ms-{mov_sale_id}",
                }),
            },
        ],
    })
    assert push_b.status_code == 200
    assert all(r["status"] == "APPLIED" for r in push_b.json()["results"])

    # 8. Phone A pulls Phone B's sale & updated subproduct
    pull_a = client.get("/api/v1/sync/pull?cursor=0", headers=h_amma_a)
    ids_a = {r["entity_id"] for r in pull_a.json()["records"]}
    assert sale_id in ids_a and sale_item_id in ids_a and mov_sale_id in ids_a

    # 9. Stale update with base_version=1 MUST trigger CONFLICT (never overwrite v2)
    stale = client.post("/api/v1/sync/push", headers=h_amma_a, json={
        "device_id": "phone-a",
        "operations": [{
            "client_op_id": f"op-stale-{uuid.uuid4().hex}",
            "entity_type": "sub_product",
            "entity_id": sp_id,
            "operation": "UPDATE",
            "base_version": 1,
            "payload_json": json.dumps({"product_id": prod_id, "name": "Stale", "current_qty": 999}),
        }],
    })
    assert stale.json()["results"][0]["status"] == "CONFLICT"

    # 10. Server-side reports strictly reflect Amma's data only
    rep_amma = client.get("/api/v1/reports/summary", headers=h_amma_a).json()
    assert rep_amma["total_products"] == 1
    assert rep_amma["total_sold"] == 10.0
    assert rep_amma["remaining_stock"] == 70.0
    rep_u2 = client.get("/api/v1/reports/summary", headers=h_u2).json()
    assert rep_u2["total_products"] == 0
    assert rep_u2["total_sold"] == 0.0


def test_refresh_rotation_reuse_detection_and_logout():
    name = _unique_name("RotateUser")
    session = _register(name, "4321", "dev-rot")
    old_ref = session["refresh_token"]

    # Rotate once
    rot = client.post("/api/v1/auth/refresh", json={"refresh_token": old_ref, "device_id": "dev-rot"})
    assert rot.status_code == 200
    new_ref = rot.json()["refresh_token"]
    assert new_ref != old_ref

    # Replaying old token must be rejected AND revoke the device's active refresh token
    replay = client.post("/api/v1/auth/refresh", json={"refresh_token": old_ref, "device_id": "dev-rot"})
    assert replay.status_code == 401
    after_replay = client.post("/api/v1/auth/refresh", json={"refresh_token": new_ref, "device_id": "dev-rot"})
    assert after_replay.status_code == 401

    # Fresh login + logout revokes refresh token
    fresh = _login(name, "4321", "dev-rot")
    out = client.post("/api/v1/auth/logout", json={"refresh_token": fresh["refresh_token"], "device_id": "dev-rot"})
    assert out.status_code == 200
    after_out = client.post("/api/v1/auth/refresh", json={"refresh_token": fresh["refresh_token"], "device_id": "dev-rot"})
    assert after_out.status_code == 401


def test_wrong_pin_rejected_and_rate_limited():
    name = _unique_name("PinLock")
    _register(name, "2468", "dev-1")
    for _ in range(5):
        r = client.post("/api/v1/auth/login", json={"full_name": name, "pin": "0000", "device_id": "dev-1"})
        assert r.status_code == 401
    locked = client.post("/api/v1/auth/login", json={"full_name": name, "pin": "2468", "device_id": "dev-1"})
    assert locked.status_code == 429



def test_delete_account_requires_auth_and_removes_cloud_user():
    name = _unique_name("DeleteUser")
    session = _register(name, "2468", "delete-device")
    headers = {"Authorization": f"Bearer {session['access_token']}"}

    # Anonymous deletion must never be allowed.
    anonymous = client.delete("/api/v1/auth/account")
    assert anonymous.status_code == 401

    # The authenticated owner can permanently delete their own account.
    deleted = client.delete("/api/v1/auth/account", headers=headers)
    assert deleted.status_code == 204

    # The deleted account can no longer authenticate or use its access token.
    me = client.get("/api/v1/me", headers=headers)
    assert me.status_code == 401
    login = client.post(
        "/api/v1/auth/login",
        json={"full_name": name, "pin": "2468", "device_id": "delete-device"},
    )
    assert login.status_code == 401
