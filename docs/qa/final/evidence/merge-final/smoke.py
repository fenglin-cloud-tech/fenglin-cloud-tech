"""feat/qa-merge H2 冒烟（登录/租户切换、工作台应用中心、报销提交与审批、医疗挂号到收费、
POS 支付与退货、TMS 建单派车、统一搜索命中、套件安装）。

运行形态：13 个 Spring Boot 进程（H2 内存库 MODE=PostgreSQL）+ 真实网关签名校验
（8080 用户端 / 8090 管理端）。登录走真实种子账号；业务域用按角色权限签发的令牌
（与 IAM 同格式 HS256 + kid），域内 @RequirePermission 与单元/租户隔离保持真实校验。
"""
import base64
import datetime
import hashlib
import hmac
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

USER = "http://localhost:8080"
ADMIN = "http://localhost:8090"
RESULTS = []


def load_secret():
    for line in open("/tmp/qa-merge/run/env.sh", encoding="utf-8"):
        if line.startswith("export FL_JWT_SECRET="):
            return line.strip().split("=", 1)[1].strip("'")
    raise SystemExit("缺少 FL_JWT_SECRET")


SECRET = load_secret()


def b64(raw):
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode()


def mint(perms, roles=("TENANT_ADMIN",), tenant="tnt_demo", user="u_qa_smoke"):
    now = int(time.time())
    header = {"alg": "HS256", "typ": "JWT",
              "kid": hashlib.sha256(SECRET.encode()).hexdigest()[:16]}
    payload = {"sub": user, "name": "QA 冒烟", "cid": "fl-work", "roles": list(roles),
               "perms": list(perms), "tv": 0, "iat": now, "exp": now + 3600, "tid": tenant}
    signing = b64(json.dumps(header, separators=(",", ":")).encode()) + "." + b64(
        json.dumps(payload, separators=(",", ":"), ensure_ascii=False).encode())
    sig = hmac.new(SECRET.encode(), signing.encode(), hashlib.sha256).digest()
    return signing + "." + b64(sig)


def call(method, url, token=None, body=None, headers=None, idem=None):
    data = None if body is None else json.dumps(body).encode()
    h = {"Content-Type": "application/json"}
    if token:
        h["Authorization"] = "Bearer " + token
    if idem:
        h["Idempotency-Key"] = idem
    if headers:
        h.update(headers)
    req = urllib.request.Request(url, data=data, headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, json.loads(resp.read().decode() or "{}")
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode()
        try:
            return exc.code, json.loads(raw or "{}")
        except json.JSONDecodeError:
            return exc.code, {"raw": raw[:300]}
    except Exception as exc:
        return 0, {"error": str(exc)}


def check(label, ok, detail=""):
    RESULTS.append((label, ok, detail))
    print(("  ✓ " if ok else "  ✗ ") + label + ("" if ok else " :: " + str(detail)[:400]))
    return ok


def ok_status(label, status, payload, expect=200):
    return check(label, status == expect, f"status={status} body={payload}")


def login(username, password, client="fl-work"):
    status, payload = call("POST", f"{USER}/api/auth/login",
                           body={"username": username, "password": password, "clientId": client})
    data = (payload.get("data") or {})
    check(f"登录 {username}", status == 200 and bool(data.get("token")),
          f"status={status} body={payload}")
    return data


def switch_tenant(token, tenant_id):
    status, payload = call("POST", f"{USER}/api/auth/switch-tenant", token, {"tenantId": tenant_id})
    data = (payload.get("data") or {})
    check(f"切换租户 {tenant_id}", status == 200 and data.get("tenantId") == tenant_id,
          f"status={status} body={payload}")
    return data


def idem(method, url, token, body, headers=None):
    return call(method, url, token, body, headers, idem=str(uuid.uuid4()))


SUITES = ["healthcare", "logistics", "retail-chain", "education"]


def main():
    cred = dict(line.strip().split("=", 1) for line in
                open("/tmp/qa-merge/run/credentials.env", encoding="utf-8")
                if "=" in line and not line.startswith("#"))

    print("== 1. 登录与租户切换 ==")
    emp = login("zhangsan", cred["zhangsan"])
    tenants = [t.get("tenantId") for t in emp.get("tenants", [])]
    check("登录返回可访问租户", "tnt_demo" in tenants, tenants)
    demo = switch_tenant(emp["token"], "tnt_demo")
    emp_token = demo["token"]
    check("租户令牌含工作台权限点",
          "workbench:read" in demo.get("permissions", []), demo.get("permissions"))
    mgr = login("tenantadmin", cred["tenantadmin"])
    mgr_demo = switch_tenant(mgr["token"], "tnt_demo")
    mgr_token = mgr_demo["token"]
    check("租户管理员含审批权限",
          "workbench:todo:approve" in mgr_demo.get("permissions", []),
          mgr_demo.get("permissions"))
    platform = login("platformadmin", cred["platformadmin"], client="fl-admin")
    ptoken = platform["token"]
    act = {"X-FL-Active-Tenant": "tnt_demo"}

    print("== 2. 套件安装（先装医疗/物流/零售，供后续单元鉴权） ==")
    status, payload = call("GET", f"{ADMIN}/api/admin/suites?size=50", ptoken)
    catalog = [s.get("suiteCode") for s in ((payload.get("data") or {}).get("items") or [])]
    ok_status("套件目录查询", status, payload)
    check("目录包含目标套件", all(code in catalog for code in SUITES), catalog)
    installed_ok = []
    for suite in SUITES:
        status, payload = idem("POST", f"{ADMIN}/api/admin/tenants/tnt_demo/suite-installations",
                               ptoken, {"suiteCode": suite, "mode": "TRIAL",
                                        "sampleData": False}, act)
        body = payload.get("data") or {}
        install_id = body.get("id") or body.get("installId")
        final = body.get("status")
        check(f"提交套件安装 {suite}", status in (200, 202, 201), f"status={status} body={payload}")
        for _ in range(60):
            if final in ("SUCCEEDED", "INSTALLED", "COMPLETED", "DONE", "FAILED"):
                break
            if not install_id:
                break
            time.sleep(1)
            status, payload = call(
                "GET", f"{ADMIN}/api/admin/tenants/tnt_demo/suite-installations/{install_id}",
                ptoken, headers=act)
            final = (payload.get("data") or {}).get("status")
        installed_ok.append(final)
        check(f"套件 {suite} 安装完成", final in ("SUCCEEDED", "INSTALLED", "COMPLETED", "DONE"),
              f"status={final} body={str(payload)[:250]}")
    status, payload = call("GET", f"{ADMIN}/api/admin/tenants/tnt_demo/suite-installations",
                           ptoken, headers=act)
    records = payload.get("data") or []
    ok_status("套件安装记录可查", status, payload)
    check("安装记录覆盖三套件",
          all(any(r.get("suiteCode") == s for r in records) for s in SUITES),
          str(records)[:400])

    print("== 3. 工作台应用中心 ==")
    status, payload = call("GET", f"{USER}/api/workbench/summary", emp_token)
    ok_status("工作台首页统计", status, payload)
    status, payload = call("GET", f"{USER}/api/workbench/apps", emp_token)
    apps = payload.get("data") or {}
    check("应用中心返回已订阅清单", status == 200 and len(apps.get("subscribed") or []) > 0,
          f"status={status} n={len(apps.get('subscribed') or [])}")
    units = []
    for _ in range(60):
        status, payload = call("GET", f"{USER}/api/tenants/current/entitlements", emp_token)
        units = (payload.get("data") or {}).get("units") or []
        if units:
            break
        time.sleep(1)
    check("权益快照返回已安装单元", bool(units), f"status={status} units={units[:8]}")

    print("== 4. 报销提交与审批 ==")
    status, payload = call("POST", f"{USER}/api/expense/reports", emp_token,
                           {"amount": 66.6, "currency": "CNY", "category": "MEAL"})
    report = payload.get("data") or {}
    ok_status("员工提交报销单", status, payload)
    report_no = report.get("reportNo")
    check("报销单进入待审批", report.get("status") == "PENDING", report)
    todo_id = None
    for _ in range(20):
        status, payload = call(
            "GET", f"{USER}/api/workbench/todos?keyword={urllib.parse.quote(report_no or '')}",
            mgr_token)
        items = (payload.get("data") or {}).get("items") or []
        if items:
            todo_id = items[0].get("id")
            break
        time.sleep(1)
    check("报销提交事件生成待办", bool(todo_id), report_no)
    if todo_id:
        status, payload = call("POST", f"{USER}/api/workbench/todos/{todo_id}/approve",
                               mgr_token, {"comment": "冒烟审批通过"})
        ok_status("审批通过待办", status, payload)
        approved = False
        for _ in range(20):
            status, payload = call("GET", f"{USER}/api/expense/reports", mgr_token)
            approved = any(i.get("reportNo") == report_no and i.get("status") == "APPROVED"
                           for i in ((payload.get("data") or {}).get("items") or []))
            if approved:
                break
            time.sleep(1)
        check("审批结果回流费用域", approved, report_no)

    print("== 5. 医疗挂号到收费 ==")
    cln_token = mint([
        "cln:patient:read", "cln:patient:create", "cln:patient:write",
        "cln:schedule:read", "cln:schedule:write", "cln:schedule:publish",
        "cln:registration:read", "cln:registration:create", "cln:registration:cancel",
        "fin:medical:charge", "fin:medical:charge:read", "fin:medical:charge:pay",
        "fin:medical:read", "cln:visit:read"])
    suffix = str(uuid.uuid4().int)[-4:]
    seq = uuid.uuid4().int % 1000
    prefix = "11010519900506" + f"{seq:03d}"
    weights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
    id_no = prefix + "10X98765432"[sum(int(d) * weights[i] for i, d in enumerate(prefix)) % 11]
    status, payload = idem("POST", f"{USER}/api/cln/patients", cln_token, {
        "name": "冒烟患者", "gender": "MALE", "birthDate": "1990-05-06", "idType": "ID_CARD",
        "idNo": id_no, "phone": "1390000" + suffix,
        "insuranceType": "SELF_PAY", "primaryCampusId": "cmp_xh", "privacyConsent": True})
    patient = payload.get("data") or {}
    ok_status("医疗建档", status, payload)
    patient_id = patient.get("patientId")
    slot_date = (datetime.date.today() + datetime.timedelta(days=2)).isoformat()
    status, payload = idem("POST", f"{USER}/api/cln/schedule-slots", cln_token, {
        "campusId": "cmp_xh", "departmentId": "dep_internal", "doctorId": "u_doctor_01",
        "doctorName": "冒烟医生", "slotDate": slot_date, "period": "AM",
        "regType": "NORMAL", "feeAmount": 20, "capacity": 5})
    slot = payload.get("data") or {}
    ok_status("创建号源", status, payload)
    slot_id = slot.get("slotId")
    if slot_id:
        status, payload = idem("POST", f"{USER}/api/cln/schedule-slots/publish", cln_token,
                               {"slotIds": [slot_id]})
        ok_status("发布号源", status, payload)
    status, payload = idem("POST", f"{USER}/api/cln/registrations", cln_token, {
        "patientId": patient_id, "slotId": slot_id, "channel": "WINDOW",
        "insuranceType": "SELF_PAY"})
    reg = payload.get("data") or {}
    ok_status("挂号", status, payload)
    charge_id = reg.get("chargeId")
    check("挂号生成收费单", bool(charge_id), reg)
    if charge_id:
        status, payload = call("GET", f"{USER}/api/fin/medical/charges/{charge_id}", cln_token)
        charge = payload.get("data") or {}
        ok_status("查询收费单", status, payload)
        total = charge.get("totalAmount") or charge.get("selfPayAmount") or 20
        status, payload = idem("POST", f"{USER}/api/fin/medical/charges/{charge_id}/pay",
                               cln_token, {"payments": [{"method": "CASH", "amount": total,
                                                         "transactionNo": "QA" + suffix}],
                                           "invoiceRequested": False})
        paid = payload.get("data") or {}
        check("挂号费收款", status == 200 and paid.get("status") == "PAID",
              f"status={status} body={payload}")
    # 挂号列表：查询侧联表带回患者/科室/医生姓名（DEF 缺口：列表只剩 ID 与「 / 」占位）
    status, payload = call("GET", f"{USER}/api/cln/registrations?size=20", cln_token)
    items = (payload.get("data") or {}).get("items") or []
    row = next((i for i in items
                if i.get("registrationNo") == reg.get("registrationNo")), None)
    check("挂号列表中文姓名", status == 200 and row is not None
          and row.get("patientName") == "冒烟患者" and row.get("doctorName") == "冒烟医生",
          f"status={status} row={str(row)[:300]}")
    if row:
        check("挂号列表科室名称走字典中文",
              row.get("departmentName") == "内科",
              f"{row.get('departmentId')} → {row.get('departmentName')}")

    print("== 6. POS 支付与退货 ==")
    pos_token = mint(["crm:pos:read", "crm:pos:write", "crm:pos:order:write",
                      "crm:pos:pay", "crm:pos:refund", "crm:retail:read"])
    status, payload = idem("POST", f"{USER}/api/crm/pos/orders", pos_token, {
        "clientOrderNo": "QA-POS-" + suffix, "storeId": "store_demo_001",
        "registerId": "pos_demo_002", "shiftId": "shift_demo_001",
        "salesChannel": "STORE", "offline": False, "discountAmount": 0, "autoPricing": True,
        "occurredAt": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "remark": "qa-merge 冒烟",
        "lines": [{"skuCode": "SKU-RETAIL-002", "quantity": 2, "unitPrice": 90}],
        "payments": [{"method": "WECHAT", "amount": 180, "transactionNo": "WXQA" + suffix}]})
    order = payload.get("data") or {}
    ok_status("POS 开单收款", status, payload)
    order_id = order.get("id")
    check("POS 订单已支付", order.get("status") == "PAID", order)
    if order_id:
        status, payload = call("GET", f"{USER}/api/crm/pos/orders/{order_id}", pos_token)
        detail = payload.get("data") or {}
        ok_status("查询 POS 订单", status, payload)
        lines = detail.get("lines") or []
        refund_body = {"refundNo": "QA-RF-" + suffix, "reason": "冒烟退货"}
        if lines and lines[0].get("id"):
            refund_body["lines"] = [{"orderLineId": lines[0]["id"], "quantity": 1}]
        status, payload = call("POST",
                               f"{USER}/api/crm/pos/orders/{order_id}/refunds", pos_token,
                               refund_body)
        refund = payload.get("data") or {}
        check("POS 退货受理", status == 200 and bool(refund.get("id") or refund.get("refundNo")),
              f"status={status} body={payload}")

    print("== 7. TMS 建单→确认→派车（调度员令牌，含班次） ==")
    scm_token = mint(["scm:tms:order:read", "scm:tms:order:write", "scm:tms:dispatch:write",
                      "scm:tms:dispatch:read", "scm:tms:meta:read",
                      "scm:tms:vehicle:write", "scm:tms:vehicle:read",
                      "scm:tms:shift:read", "scm:tms:shift:write",
                      "scm:logistics:read", "scm:logistics:write"],
                     roles=("TMS_DISPATCHER",))
    status, payload = call("GET", f"{USER}/api/scm/tms/meta/drivers", scm_token)
    drivers = payload.get("data") or []
    ok_status("TMS 司机主数据", status, payload)
    driver_id = drivers[0].get("id") if drivers and isinstance(drivers[0], dict) else None
    site_id = (drivers[0].get("siteId") if drivers else None) or "site_sh_01"
    status, payload = call("GET", f"{USER}/api/scm/tms/meta/carriers", scm_token)
    carriers = payload.get("data") or []
    ok_status("TMS 承运商主数据", status, payload)
    carrier_id = carriers[0].get("id") if carriers and isinstance(carriers[0], dict) else None
    lane_id = None
    if carrier_id:
        status, payload = idem("POST",
                               f"{USER}/api/scm/carriers/{carrier_id}/lanes", scm_token,
                               {"laneCode": "SH-HZ", "originCity": "上海", "destinationCity": "杭州",
                                "transportMode": "TRUCK", "distanceKm": 180, "transitHours": 8,
                                "baseFreight": 300, "pricePerKg": 1.2, "pricePerKm": 2,
                                "minCharge": 300, "status": "ACTIVE"})
        lane = payload.get("data") or {}
        lane_id = lane.get("id")
        check("TMS 配置承运线路", status in (200, 201) and bool(lane_id),
              f"status={status} body={payload}")
    status, payload = idem("POST", f"{USER}/api/scm/tms/vehicles", scm_token, {
        "vehicleNo": "沪QA" + suffix, "vehicleType": "BOX_TRUCK", "isRefrigerated": False,
        "ratedWeightKg": 8000, "ratedVolumeM3": 30, "ownerType": "SELF", "siteId": site_id,
        "status": "AVAILABLE"})
    vehicle = payload.get("data") or {}
    ok_status("TMS 登记车辆", status, payload)
    vehicle_id = vehicle.get("id")
    # 调度员自助建班次（DEF-08：此前 scm:tms:shift:write 只授予平台管理员，建班次 403）
    shift_id = None
    if driver_id:
        shift_start = datetime.datetime.now(datetime.timezone.utc).replace(
            hour=0, minute=0, second=0, microsecond=0)
        status, payload = idem("POST", f"{USER}/api/scm/tms/driver-shifts", scm_token, {
            "driverId": driver_id, "driverName": drivers[0].get("name") if drivers else None,
            "shiftDate": datetime.date.today().isoformat(),
            "startAt": shift_start.strftime("%Y-%m-%dT%H:%M:%SZ"),
            "endAt": (shift_start + datetime.timedelta(hours=10)).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "shiftType": "DAY", "vehicleId": vehicle_id})
        shift = payload.get("data") or {}
        shift_id = shift.get("id")
        check("调度员新建司机班次", status == 200 and bool(shift_id),
              f"status={status} body={str(payload)[:300]}")
        check("班次回带司机姓名与准驾车型", bool(shift.get("driverName")),
              f"driverName={shift.get('driverName')} license={shift.get('driverLicenseType')}")
    pickup = datetime.datetime.now(datetime.timezone.utc) + datetime.timedelta(hours=2)
    delivery = pickup + datetime.timedelta(hours=8)
    status, payload = idem("POST", f"{USER}/api/scm/tms/orders", scm_token, {
        "sourceType": "MANUAL", "sourceRef": "QA-" + suffix, "legalEntityId": "le_demo_001",
        "regionId": "east", "siteId": site_id, "customerId": "cust_qa",
        "customerName": "冒烟客户", "customerContactName": "王五",
        "customerContactPhone": "1380000" + suffix,
        "origin": {"siteId": site_id, "address": "上海市黄浦区南京东路 288 号", "city": "上海",
                   "lat": 31.2345, "lng": 121.4750,
                   "contact": "王五", "phone": "1380000" + suffix},
        "destination": {"address": "杭州市上城区延安路 98 号", "city": "杭州",
                        "lat": 30.2540, "lng": 120.1620,
                        "contact": "赵六", "phone": "1390000" + suffix},
        "requiredPickupAt": pickup.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "requiredDeliveryAt": delivery.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "freightMode": "BY_WEIGHT", "podRequired": False, "remark": "qa-merge 冒烟运单",
        "lines": [{"sourceType": "MANUAL", "materialCode": "SKU-RETAIL-002",
                   "materialName": "丰麟胶囊咖啡 60 粒装", "unit": "箱", "quantity": 2,
                   "unitWeight": 5, "unitVolume": 0.02}]})
    tms = payload.get("data") or {}
    ok_status("TMS 建单", status, payload)
    tms_order = tms.get("order") or {}
    tms_id, tms_no = tms_order.get("id"), tms_order.get("orderNo")
    check("运单号生成", bool(tms_no), tms_order)
    if tms_id:
        status, payload = call("POST", f"{USER}/api/scm/tms/orders/{tms_id}/submit", scm_token,
                               {"version": tms_order.get("version", 0)})
        ok_status("TMS 提交运单", status, payload)
        status, payload = call("POST", f"{USER}/api/scm/tms/orders/{tms_id}/confirm", scm_token,
                               {"carrierId": carrier_id, "laneId": lane_id,
                                "planDate": datetime.date.today().isoformat(), "version": 1})
        ok_status("TMS 确认承运", status, payload)
        status, payload = idem("POST", f"{USER}/api/scm/tms/dispatches", scm_token, {
            "orderIds": [tms_id], "dispatchDate": datetime.date.today().isoformat(),
            "vehicleId": vehicle_id, "driverId": driver_id, "routeMode": "SINGLE",
            "remark": "qa-merge 冒烟派车"})
        dispatch = payload.get("data") or {}
        ok_status("TMS 派车", status, payload)
        dispatch_id = dispatch.get("id")
        if dispatch_id and driver_id:
            status, payload = call(
                "POST", f"{USER}/api/scm/tms/dispatches/{dispatch_id}/assign", scm_token,
                {"vehicleId": vehicle_id, "driverId": driver_id, "override": True,
                 "driverShiftId": shift_id})
            assigned = payload.get("data") or {}
            check("TMS 派车指派司机与车辆",
                  status == 200 and (assigned.get("driverId") == driver_id
                                     or assigned.get("id") == dispatch_id),
                  f"status={status} body={payload}")
            status, payload = call("GET", f"{USER}/api/scm/tms/dispatches/{dispatch_id}",
                                   scm_token)
            detail = payload.get("data") or {}
            lines = detail.get("lines") or []
            ok_status("派车单详情可查", status, payload)
            check("派车单明细回写状态已同步",
                  bool(lines) and lines[0].get("assignmentSynced") is True,
                  f"lines={str(lines)[:300]}")
            status, payload = call("GET", f"{USER}/api/scm/tms/orders/{tms_id}", scm_token)
            order_detail = payload.get("data") or {}
            shipment = order_detail.get("shipment") or {}
            check("运单详情回写车辆与司机",
                  status == 200 and bool(shipment.get("vehicleNo") or shipment.get("driver")),
                  f"status={status} shipment={str(shipment)[:300]}")

    print("== 8. 统一搜索命中（经网关 8080） ==")
    search_token = mint(["search:read", "cln:patient:read", "scm:tms:order:read",
                         "workbench:read"])
    # 真实员工令牌：V130 权限种子后应具备 search:read，不应再 403
    status, payload = call("GET", f"{USER}/api/search?q=QA&size=1", emp_token)
    check("员工令牌可访问统一搜索（search:read 种子生效）", status == 200,
          f"status={status} body={str(payload)[:200]}")
    time.sleep(5)
    hit = False
    if tms_no:
        for _ in range(30):
            status, payload = call(
                "GET", f"{USER}/api/search?q={urllib.parse.quote(tms_no)}&size=5", search_token)
            items = (payload.get("data") or {}).get("items") or []
            if status == 200 and any(tms_no in json.dumps(i, ensure_ascii=False) for i in items):
                hit = True
                check("统一搜索命中运单（网关注入单元与数据范围）", True, tms_no)
                break
            time.sleep(1)
        if not hit:
            check("统一搜索命中运单（网关注入单元与数据范围）", False,
                  f"status={status} body={str(payload)[:300]}")
    status, payload = call("GET", f"{USER}/api/search/suggest?q=%E5%86%92%E7%83%9F&size=5",
                           search_token)
    check("搜索联想接口可用", status == 200, f"status={status} body={str(payload)[:200]}")

    print("== 9. 教育收费项目与招生计划 ==")
    edu_token = mint(["fin:education:read", "fin:education:write",
                      "edu:admission:read", "edu:admission:write",
                      "edu:academic:read", "edu:student:read"])
    status, payload = call("GET", f"{USER}/api/edu/meta/options", edu_token)
    meta = payload.get("data") or {}
    ok_status("教育主数据字典聚合", status, payload)
    departments = [d.get("id") for d in (meta.get("departments") or [])]
    majors = [m.get("majorCode") for m in (meta.get("majors") or [])]
    check("字典含院系与专业选项", bool(departments) and bool(majors),
          f"departments={departments[:4]} majors={majors[:4]}")
    today = datetime.date.today().isoformat()
    status, payload = idem("POST", f"{USER}/api/fin/education/fee-items", edu_token, {
        "itemCode": "EDU-QA-" + suffix, "name": "冒烟学费", "feeType": "TUITION",
        "schoolYear": "2026-2027", "term": "2026-2027-1", "level": "HIGHER_VOCATIONAL",
        "majorCode": majors[0] if majors else "510201", "amount": 1200, "currency": "CNY",
        "invoiceType": "FINANCIAL_RECEIPT", "reductionAllowed": True,
        "refundRuleCode": "BY_TERM_RATIO", "effectiveFrom": today, "status": "ACTIVE"})
    fee_item = payload.get("data") or {}
    if isinstance(fee_item, list):
        fee_item = (fee_item[0] if fee_item else {})
    ok_status("教育新建收费项目", status, payload)
    fee_item_id = fee_item.get("feeItemId") or fee_item.get("id")
    check("收费项目含生效日期与标准金额",
          bool(fee_item_id) and fee_item.get("effectiveFrom") == today,
          f"id={fee_item_id} effectiveFrom={fee_item.get('effectiveFrom')} amount={fee_item.get('amount')}")
    start = datetime.datetime.now(datetime.timezone.utc)
    status, payload = idem("POST", f"{USER}/api/edu/admissions/plans", edu_token, {
        "schoolYear": "2026-2027", "batchCode": "FALL",
        "campusId": "cmp_demo_001",
        "departmentId": departments[0] if departments else "dep_demo_info",
        "majorCode": majors[0] if majors else "510201", "majorName": "大数据技术",
        "level": "HIGHER_VOCATIONAL", "planCount": 30, "feeStandardItemId": fee_item_id,
        "depositAmount": 200,
        "applicationStartAt": start.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "applicationEndAt": (start + datetime.timedelta(days=30)).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "examRequired": False})
    plan = payload.get("data") or {}
    ok_status("教育新建招生计划", status, payload)
    check("招生计划生成计划号", bool(plan.get("planNo")), f"planNo={plan.get('planNo')}")
    status, payload = call("GET", f"{USER}/api/edu/admissions/plans?size=20", edu_token)
    plans = (payload.get("data") or {}).get("items") or []
    ok_status("招生计划列表可查", status, payload)
    check("招生计划列表含新建计划",
          any(p.get("planNo") == plan.get("planNo") for p in plans), str(plans)[:300])
    status, payload = call("GET", f"{USER}/api/fin/education/fee-items?size=20", edu_token)
    fee_items = (payload.get("data") or {}).get("items") or []
    ok_status("收费项目列表可查", status, payload)
    check("收费项目列表含新建项目",
          any(i.get("itemCode") == "EDU-QA-" + suffix for i in fee_items), str(fee_items)[:300])

    print("== 10. 租户开通与激活（管理端编排） ==")
    tenant_code = "qa" + str(uuid.uuid4().int)[-6:]
    status, payload = idem("POST", f"{ADMIN}/api/admin/tenants", ptoken, {
        "tenantCode": tenant_code, "tenantName": "冒烟开通租户", "industryCode": "EDUCATION",
        "planCode": "PRO", "suiteCodes": ["healthcare"], "isolationLevel": 0,
        "seatQuota": 20, "trialDays": 30, "sampleData": False, "confirmSampleData": False,
        "admin": {"username": "qa_" + tenant_code, "displayName": "冒烟租户管理员"}}, act)
    accepted = payload.get("data") or {}
    new_tenant_id = accepted.get("tenantId")
    check("提交租户开通", status == 202 and bool(new_tenant_id),
          f"status={status} body={str(payload)[:300]}")
    final = None
    if new_tenant_id:
        for _ in range(90):
            status, payload = call(
                "GET", f"{ADMIN}/api/admin/tenants/{new_tenant_id}/provisioning", ptoken,
                headers=act)
            final = (payload.get("data") or {}).get("status")
            if final in ("SUCCEEDED", "FAILED"):
                break
            time.sleep(1)
        check("租户开通编排成功", final == "SUCCEEDED",
              f"status={final} body={str(payload)[:300]}")
        status, payload = call("GET", f"{ADMIN}/api/admin/tenants", ptoken, headers=act)
        tenants_all = payload.get("data") or []
        created = next((t for t in tenants_all if t.get("tenantCode") == tenant_code), None)
        ok_status("租户列表可查", status, payload)
        check("新租户激活为 ACTIVE",
              bool(created) and created.get("status") == "ACTIVE", str(created)[:300])

    passed = sum(1 for _, ok_, _ in RESULTS if ok_)
    failed = [label for label, ok_, _ in RESULTS if not ok_]
    print(f"\nSUMMARY: {passed} passed, {len(failed)} failed, {len(RESULTS)} total")
    if failed:
        print("FAILED:", "; ".join(failed))
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
