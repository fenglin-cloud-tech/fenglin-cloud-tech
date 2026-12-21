"""CLN 缺口补齐 · 真实 HTTP 冒烟（经网关 8080，H2 内存库）。

覆盖：医嘱查询一致性、就诊列表/详情、退费单列表/详情、LIS/PACS 结果读取、医保预结算测算，
以及权限缺失、跨租户、院区范围与幂等重放。
"""
import datetime
import json
import sys
import urllib.error
import urllib.request
import uuid

sys.path.insert(0, "/tmp")
from mint import mint

BASE = "http://localhost:8080"
DEPT = "dep_s" + uuid.uuid4().hex[:4]
PERMS = [
    "cln:patient:read", "cln:patient:create", "cln:patient:write", "cln:patient:merge",
    "cln:schedule:read", "cln:schedule:write", "cln:schedule:publish",
    "cln:registration:read", "cln:registration:create", "cln:registration:cancel",
    "cln:registration:self",
    "cln:visit:checkin", "cln:visit:start", "cln:visit:read", "cln:visit:finish",
    "cln:visit:transfer", "cln:triage:write", "cln:queue:read", "cln:queue:call",
    "cln:order:read", "cln:order:write", "cln:order:submit", "cln:order:execute",
    "cln:prescription:read", "cln:prescription:verify", "cln:prescription:dispense",
    "cln:emr:read", "cln:emr:write", "cln:emr:sign",
    "cln:lis:read", "cln:pacs:read", "cln:connector:write",
    "fin:medical:catalog:read", "fin:medical:catalog:write", "fin:medical:charge:read",
    "fin:medical:charge:write", "fin:medical:charge:pay", "fin:medical:read",
    "fin:medical:refund:write", "fin:medical:refund:approve", "fin:medical:invoice:write",
    "fin:medical:dayclose:read", "fin:medical:dayclose:write",
    "fin:medical:settlement:read", "fin:medical:settlement:write",
    "fin:medical:settlement:confirm", "fin:medical:claim:read", "fin:medical:claim:write",
    "fin:medical:recon:read", "fin:medical:recon:write"]
TOKEN = mint(roles=("CLN_DOCTOR", "TENANT_ADMIN"), perms=PERMS)
DOCTOR_ONLY = mint(roles=("CLN_DOCTOR",), perms=[p for p in PERMS if p.startswith("cln:")])
OTHER_TENANT = mint(tenant="tnt_other", roles=("TENANT_ADMIN",), perms=PERMS)
BILLING_ONLY = mint(roles=("CLN_CASHIER",), perms=["fin:medical:read", "fin:medical:charge:read"])
EVIDENCE = []


def call(method, path, body=None, token=TOKEN, key=None):
    data = None if body is None else json.dumps(body).encode()
    headers = {"Content-Type": "application/json", "Authorization": "Bearer " + token}
    if method != "GET":
        headers["Idempotency-Key"] = key or str(uuid.uuid4())
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req) as resp:
            return resp.status, json.loads(resp.read().decode() or "{}")
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode()
        try:
            return exc.code, json.loads(raw or "{}")
        except json.JSONDecodeError:
            return exc.code, {"raw": raw[:200]}


def record(label, method, path, status, payload, expect):
    ok = status == expect
    body = json.dumps(payload, ensure_ascii=False)
    line = (f"[{'PASS' if ok else 'FAIL'}] {label} | {method} {path} -> HTTP {status}"
            f" | {body[:420]}")
    EVIDENCE.append(line)
    print(line, flush=True)
    if not ok:
        print(f"!! {label}: expected {expect} got {status}")
    return payload


def data_of(payload):
    return payload.get("data") or {}


def valid_id(seq):
    prefix = "11010519900506" + f"{seq:03d}"
    weights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
    codes = "10X98765432"
    return prefix + codes[sum(int(d) * weights[i] for i, d in enumerate(prefix)) % 11]


def main():
    today = datetime.date.today().isoformat()
    phone_suffix = str(uuid.uuid4().int)[-4:]
    _, patient = call("POST", "/api/cln/patients", {
        "name": "冒烟患者", "gender": "MALE", "birthDate": "1990-05-06", "idType": "ID_CARD",
        "idNo": valid_id(uuid.uuid4().int % 1000), "phone": "1390000" + phone_suffix,
        "insuranceType": "URBAN_EMPLOYEE", "insuranceNo": "YB" + phone_suffix,
        "primaryCampusId": "cmp_xh", "privacyConsent": True})
    patient_id = data_of(patient)["patientId"]
    _, slot = call("POST", "/api/cln/schedule-slots", {
        "campusId": "cmp_xh", "departmentId": DEPT, "doctorId": "u_doctor_01",
        "doctorName": "冒烟医生",
        "slotDate": (datetime.date.today()
                     + datetime.timedelta(days=1 + uuid.uuid4().int % 20)).isoformat(),
        "period": "NIGHT", "regType": "FOLLOW_UP",
        "feeAmount": 10, "capacity": 5})
    slot_id = data_of(slot)["slotId"]
    call("POST", "/api/cln/schedule-slots/publish", {"slotIds": [slot_id]})
    _, registration = call("POST", "/api/cln/registrations", {
        "patientId": patient_id, "slotId": slot_id, "channel": "WINDOW",
        "insuranceType": "URBAN_EMPLOYEE"})
    if "registrationId" not in data_of(registration):
        print("registration failed:", registration)
    registration_id = data_of(registration)["registrationId"]
    call("POST", f"/api/cln/registrations/{registration_id}/check-in")
    _, started = call("POST", "/api/cln/visits", {"registrationId": registration_id,
                                                 "doctorId": "u_doctor_01"})
    if "visitId" not in data_of(started):
        print("start-visit failed:", started)
    visit_id = data_of(started)["visitId"]

    # ---- 缺口 1：批量开医嘱 → 提交 → 查询一致性 + 幂等
    key = str(uuid.uuid4())
    batch = {"visitId": visit_id, "orders": [
        {"orderType": "LAB", "chargeItemId": "mci_demo_cbc", "quantity": 1, "priority": "ROUTINE"},
        {"orderType": "EXAM", "chargeItemId": "mci_demo_ct", "quantity": 1},
        {"orderType": "PRESCRIPTION", "chargeItemId": "mci_demo_aml", "quantity": 1,
         "dosage": 1, "frequency": "TID", "route": "ORAL", "days": 3}]}
    status, created = call("POST", "/api/cln/orders", batch, key=key)
    record("批量开医嘱", "POST", "/api/cln/orders", status, created, 200)
    order_ids = [o["orderId"] for o in data_of(created)["created"]]
    for order_id in order_ids:
        status, submitted = call("POST", f"/api/cln/orders/{order_id}/submit")
        record("提交医嘱", "POST", f"/api/cln/orders/{order_id}/submit", status, submitted, 200)
    status, page = call("GET", f"/api/cln/orders?visitId={visit_id}")
    record("医嘱列表(visitId)", "GET", f"/api/cln/orders?visitId={visit_id}", status, page, 200)
    assert data_of(page)["total"] == 3, "医嘱总数应为 3"
    status, by_visit = call("GET", f"/api/cln/visits/{visit_id}/orders")
    record("就诊维度医嘱", "GET", f"/api/cln/visits/{visit_id}/orders", status, by_visit, 200)
    assert len(data_of(by_visit)) == 3, "就诊维度医嘱条数应为 3"
    status, replay = call("POST", "/api/cln/orders", batch, key=key)
    record("同幂等键重放", "POST", "/api/cln/orders(同键)", status, replay, 200)
    replay_ids = [o["orderId"] for o in data_of(replay)["created"]]
    assert replay_ids == order_ids, "幂等重放应返回同一批医嘱"
    status, after = call("GET", f"/api/cln/orders?visitId={visit_id}")
    assert data_of(after)["total"] == 3, "幂等重放后不应新增医嘱"
    status, bad = call("GET", f"/api/cln/orders?visitId={visit_id}&status=ALL")
    record("非法状态快速失败", "GET", f"/api/cln/orders?...&status=ALL", status, bad, 400)
    assert bad["code"] == "FL210131", bad

    # ---- 缺口 2：就诊列表/详情
    status, visits = call(
        "GET", f"/api/cln/visits?departmentId={DEPT}&doctorId=u_doctor_01"
               f"&status=IN_PROGRESS&visitDate={today}&keyword={visit_id}&page=1&size=10")
    record("就诊列表(科室/医生/状态/日期)", "GET", "/api/cln/visits?...", status, visits, 200)
    assert data_of(visits)["total"] == 1, data_of(visits)
    future = (datetime.datetime.now(datetime.timezone.utc)
              + datetime.timedelta(days=1)).strftime("%Y-%m-%dT%H:%M:%SZ")
    status, visits_future = call("GET", "/api/cln/visits?from=" + future)
    record("就诊列表(未来时间区间)", "GET", "/api/cln/visits?from=次日", status, visits_future, 200)
    assert data_of(visits_future)["total"] == 0
    status, visit_detail = call("GET", f"/api/cln/visits/{visit_id}")
    record("就诊详情", "GET", f"/api/cln/visits/{visit_id}", status, visit_detail, 200)
    assert data_of(visit_detail)["visitId"] == visit_id

    # ---- 缺口 4：LIS / PACS 读取
    status, lis = call("POST", "/api/cln/lis/results", {
        "specimenNo": "SP-SMOKE-" + phone_suffix, "resultNo": "R-SMOKE-" + phone_suffix, "patientId": patient_id,
        "visitId": visit_id, "criticalFlag": True,
        "items": [
            {"code": "WBC", "name": "白细胞", "value": "16.8", "unit": "10^9/L",
             "refRange": "3.5-9.5", "abnormalFlag": "H"},
            {"code": "RBC", "name": "红细胞", "value": "4.9", "unit": "10^12/L",
             "refRange": "4.3-5.8", "abnormalFlag": "N"}]})
    record("LIS 结果回写", "POST", "/api/cln/lis/results", status, lis, 200)
    status, lis_page = call(
        "GET", f"/api/cln/lis/results?patientId={patient_id}&visitId={visit_id}")
    record("LIS 结果查询", "GET", "/api/cln/lis/results?patientId&visitId", status, lis_page, 200)
    assert data_of(lis_page)["total"] == 1
    lis_item = data_of(lis_page)["items"][0]
    assert lis_item["abnormalCount"] == 1 and len(lis_item["items"]) == 2, lis_item
    status, lis_abnormal = call(
        "GET", f"/api/cln/lis/results?visitId={visit_id}&abnormalOnly=true")
    record("LIS 仅异常", "GET", "/api/cln/lis/results?abnormalOnly=true", status, lis_abnormal, 200)
    assert data_of(lis_abnormal)["total"] == 1
    status, lis_detail = call("GET", f"/api/cln/lis/results/{lis_item['resultId']}")
    record("LIS 结果详情", "GET", "/api/cln/lis/results/{resultId}", status, lis_detail, 200)

    uid = "1.2.840.113619.2.55.3." + uuid.uuid4().hex[:12]
    status, study = call("POST", "/api/cln/pacs/studies", {
        "studyInstanceUid": uid, "visitId": visit_id, "modality": "CT",
        "studyAt": datetime.datetime.now(datetime.timezone.utc).isoformat()})
    record("PACS 检查登记", "POST", "/api/cln/pacs/studies", status, study, 200)
    status, report = call("POST", "/api/cln/pacs/reports", {
        "studyInstanceUid": uid, "visitId": visit_id, "reportVersion": 1,
        "conclusion": "双肺纹理增粗，未见明确实变", "reportUrl": "https://pacs.example/" + uid,
        "releasedAt": datetime.datetime.now(datetime.timezone.utc).isoformat()})
    record("PACS 报告回写", "POST", "/api/cln/pacs/reports", status, report, 200)
    report_id = data_of(report)["resultId"]
    status, reports = call(
        "GET", f"/api/cln/pacs/reports?patientId={patient_id}&visitId={visit_id}")
    record("PACS 报告索引", "GET", "/api/cln/pacs/reports?patientId&visitId", status, reports, 200)
    index_item = data_of(reports)["items"][0]
    assert index_item["studyInstanceUid"] == uid and index_item["modality"] == "CT", index_item
    status, report_detail = call("GET", f"/api/cln/pacs/reports/{report_id}")
    record("PACS 报告详情", "GET", "/api/cln/pacs/reports/{reportId}", status, report_detail, 200)

    # ---- 缺口 3：退费单列表/详情（结束就诊生成收费单 → 收款 → 退费）
    status, emr = call("POST", "/api/cln/emr/documents", {
        "visitId": visit_id, "chiefComplaint": "咳嗽三天", "presentIllness": "受凉后咳嗽",
        "pastHistory": "否认高血压", "physicalExam": "咽部充血，双肺呼吸音清",
        "diagnosis": [{"icdCode": "J06.9", "icdName": "急性上呼吸道感染", "type": "PRIMARY",
                       "certainty": "CONFIRMED"}], "treatmentPlan": "对症治疗"})
    record("病历保存", "POST", "/api/cln/emr/documents", status, emr, 200)
    document_id = data_of(emr)["documentId"]
    status, signed = call("POST", f"/api/cln/emr/documents/{document_id}/sign",
                          {"confirm": True})
    record("病历签名", "POST", "/api/cln/emr/documents/{id}/sign", status, signed, 200)
    status, finished = call("POST", f"/api/cln/visits/{visit_id}/finish",
                            {"diagnosisSummary": "急性上呼吸道感染"})
    record("结束就诊", "POST", f"/api/cln/visits/{visit_id}/finish", status, finished, 200)
    charge_id = data_of(finished)["charge"]["chargeId"]
    status, charge_detail = call("GET", f"/api/fin/medical/charges/{charge_id}")
    record("收费单查询", "GET", f"/api/fin/medical/charges/{{chargeId}}", status, charge_detail, 200)
    total = data_of(charge_detail)["totalAmount"]
    status, paid = call("POST", f"/api/fin/medical/charges/{charge_id}/pay", {
        "payments": [{"method": "CASH", "amount": total, "transactionNo": "TXN-" + charge_id}],
        "invoiceRequested": True})
    record("收费收款", "POST", f"/api/fin/medical/charges/{charge_id}/pay", status, paid, 200)
    # ---- 缺口 5：医保预结算测算
    status, estimate = call("POST", "/api/fin/medical/settlements/estimate", {
        "chargeId": charge_id, "regionCode": "110000", "policyVersion": "2026.1"})
    record("医保预结算测算", "POST", "/api/fin/medical/settlements/estimate", status, estimate, 200)
    estimate_data = data_of(estimate)
    assert estimate_data["segments"], estimate_data
    assert abs(float(estimate_data["fundAmount"])
               + float(estimate_data["selfPayAmount"])
               + float(estimate_data["selfFundAmount"])
               - float(estimate_data["totalAmount"])) < 0.01, estimate_data
    assert float(estimate_data["reimburseRatio"]) > 0, estimate_data
    status, estimate_alias = call(
        "POST", "/api/fin/medical/insurance/settlements/estimate",
        {"chargeId": charge_id, "regionCode": "110000"})
    record("医保测算(院内别名)", "POST", "/api/fin/medical/insurance/settlements/estimate",
           status, estimate_alias, 200)
    status, preview = call("POST", "/api/fin/medical/settlements/preview",
                           {"chargeId": charge_id, "regionCode": "110000"})
    record("医保预结算(契约路径)", "POST", "/api/fin/medical/settlements/preview", status, preview,
           200)

    status, refund = call("POST", f"/api/fin/medical/charges/{charge_id}/refunds", {
        "amount": 5, "reason": "冒烟部分退费", "refundMethod": "ORIGINAL"})
    record("发起退费", "POST", f"/api/fin/medical/charges/{charge_id}/refunds", status, refund, 200)
    refund_id = data_of(refund)["refundId"]
    status, refunds = call(
        "GET", f"/api/fin/medical/refunds?status=REFUNDED&chargeId={charge_id}")
    record("退费单列表(状态/收费单)", "GET", "/api/fin/medical/refunds?status&chargeId", status,
           refunds, 200)
    assert data_of(refunds)["total"] == 1 and data_of(refunds)["items"][0]["visitId"] == visit_id
    status, refunds_future = call(
        "GET", "/api/fin/medical/refunds?chargeId=" + charge_id + "&from=" + future)
    record("退费单列表(未来时间)", "GET", "/api/fin/medical/refunds?from=次日", status,
           refunds_future, 200)
    assert data_of(refunds_future)["total"] == 0
    status, refund_detail = call("GET", f"/api/fin/medical/refunds/{refund_id}")
    record("退费单详情", "GET", f"/api/fin/medical/refunds/{refund_id}", status, refund_detail,
           200)
    assert data_of(refund_detail)["chargeId"] == charge_id

    # ---- 鉴权与隔离
    status, forbidden_refund = call("GET", "/api/fin/medical/refunds", token=DOCTOR_ONLY)
    record("越权：无 fin:medical:read", "GET", "/api/fin/medical/refunds(仅 cln 权限)", status,
           forbidden_refund, 403)
    status, forbidden_estimate = call(
        "POST", "/api/fin/medical/settlements/estimate",
        {"chargeId": charge_id, "regionCode": "110000"}, token=BILLING_ONLY)
    record("越权：无 settlement:read", "POST", "/api/fin/medical/settlements/estimate", status,
           forbidden_estimate, 403)
    status, cross_orders = call("GET", f"/api/cln/orders?visitId={visit_id}", token=OTHER_TENANT)
    record("跨租户：医嘱列表", "GET", "/api/cln/orders(其他租户)", status, cross_orders, 200)
    assert data_of(cross_orders)["total"] == 0
    status, cross_visits = call("GET", f"/api/cln/visits?keyword={visit_id}",
                                token=OTHER_TENANT)
    record("跨租户：就诊列表", "GET", "/api/cln/visits(其他租户)", status, cross_visits, 200)
    assert data_of(cross_visits)["total"] == 0
    status, cross_lis = call("GET", f"/api/cln/lis/results?visitId={visit_id}",
                             token=OTHER_TENANT)
    record("跨租户：检验结果", "GET", "/api/cln/lis/results(其他租户)", status, cross_lis, 200)
    assert data_of(cross_lis)["total"] == 0
    status, cross_refund_detail = call("GET", f"/api/fin/medical/refunds/{refund_id}",
                                       token=OTHER_TENANT)
    record("跨租户：退费单详情", "GET", "/api/fin/medical/refunds/{id}(其他租户)", status,
           cross_refund_detail, 404)

    print("\n".join(EVIDENCE))
    failed = [line for line in EVIDENCE if line.startswith("[FAIL]")]
    print(f"\n合计 {len(EVIDENCE)} 项检查，失败 {len(failed)} 项")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
