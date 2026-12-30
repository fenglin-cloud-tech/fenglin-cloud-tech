#!/usr/bin/env python3
"""丰麟云枢冒烟测试：登录 → 选租户 → 工作台 → 待办审批 → 费用域 → 财务会计（报销→凭证→报表）→ 固定资产 → 合同 → 薪酬与个税（算薪→审批→工资条→工资凭证）→ 协同办公（公告→文档→会议→任务）→ 供应链（供应商→请购→询价→订单→收货→退货→库存→盘点→预警）→ P0 应用中心八单元 → 审计 → 管理端隔离。"""
import base64
import hashlib
import hmac
import json
import os
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

USER = 'http://localhost:8080'
ADMIN = 'http://localhost:8090'
WORKBENCH = 'http://localhost:8086'
HCM_HEALTH = os.environ.get('FL_HCM_HEALTH_URL', 'http://localhost:8087')
FIN_HEALTH = os.environ.get('FL_FIN_HEALTH_URL', 'http://localhost:8088')
EAM_HEALTH = os.environ.get('FL_EAM_HEALTH_URL', 'http://localhost:8089')
GRC_HEALTH = os.environ.get('FL_GRC_HEALTH_URL', 'http://localhost:8091')
PAY_HEALTH = os.environ.get('FL_PAY_HEALTH_URL', 'http://localhost:8092')
OAC_HEALTH = os.environ.get('FL_OAC_HEALTH_URL', 'http://localhost:8093')
SCM_HEALTH = os.environ.get('FL_SCM_HEALTH_URL', 'http://localhost:8094')
PM_HEALTH = os.environ.get('FL_PM_HEALTH_URL', 'http://localhost:8096')
BI_HEALTH = os.environ.get('FL_BI_HEALTH_URL', 'http://localhost:8097')
MOM_HEALTH = os.environ.get('FL_MOM_HEALTH_URL', 'http://localhost:8098')
AI_HEALTH = os.environ.get('FL_AI_HEALTH_URL', 'http://localhost:8099')


def service_token():
    """构造服务间调用令牌（与 ServiceTokenService 同格式），仅用于直连 /internal 的冒烟请求。"""
    secret = os.environ.get('FL_SERVICE_AUTH_SECRET', '')
    if not secret:
        return None
    service_id = os.environ.get('FL_SMOKE_SERVICE_ID', 'fl-smoke')
    expires_at = int(time.time()) + 60
    nonce = secrets.token_hex(12)
    canonical = f'FLS1|{service_id}|{expires_at}|{nonce}'
    signature = base64.urlsafe_b64encode(
        hmac.new(secret.encode(), canonical.encode(), hashlib.sha256).digest()
    ).decode().rstrip('=')
    return f'FLS1.{service_id}.{expires_at}.{nonce}.{signature}'


def call(method, url, token=None, body=None, headers=None):
    request_headers = {'Content-Type': 'application/json'}
    if token:
        request_headers['Authorization'] = f'Bearer {token}'
    if '/internal/' in url:
        token_value = service_token()
        if token_value:
            request_headers['X-FL-Service-Token'] = token_value
    if headers:
        request_headers.update(headers)
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data=data, headers=request_headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status, json.loads(response.read().decode() or '{}')
    except urllib.error.HTTPError as error:
        try:
            payload = json.loads(error.read().decode() or '{}')
        except json.JSONDecodeError:
            payload = {}
        return error.code, payload


def check(name, condition, detail=''):
    if condition:
        print(f'  ✓ {name}')
        return
    print(f'  ✗ {name} {detail}')
    sys.exit(1)


def totp_code(secret_b32, at=None):
    """按 RFC 6238 生成 6 位动态码，供冒烟在强制 MFA 环境下登录管理端。"""
    key = base64.b32decode(secret_b32.upper() + '=' * ((8 - len(secret_b32) % 8) % 8))
    counter = int((at or time.time()) // 30).to_bytes(8, 'big')
    digest = hmac.new(key, counter, hashlib.sha1).digest()
    offset = digest[-1] & 0x0F
    return str((int.from_bytes(digest[offset:offset + 4], 'big') & 0x7FFFFFFF) % 1000000).zfill(6)


def seed_password(username):
    """种子账号口令不在仓库内：由 start-local.sh 生成到 .run/local-credentials.env，
    或以 FL_SEED_CREDENTIALS=user=pass,user=pass 注入。缺配置直接失败，避免“默认口令”回归。"""
    raw = ''
    path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                        '.run', 'local-credentials.env')
    if os.path.exists(path):
        raw = ','.join(
            line.strip() for line in open(path, encoding='utf-8')
            if line.strip() and not line.startswith('#'))
    raw = raw + ',' + os.environ.get('FL_SEED_CREDENTIALS', '')
    for item in raw.split(','):
        name, _, pwd = item.partition('=')
        if name.strip() == username:
            return pwd.strip()
    raise SystemExit(f'缺少账号 {username} 的本地口令：请先运行 scripts/dev/start-local.sh，'
                     f'或设置 FL_SEED_CREDENTIALS=user=pass,...')


def login(username, password, client='fl-work'):
    secret = None
    status, payload = call('POST', f'{USER}/api/auth/login',
                           body={'username': username, 'password': password, 'clientId': client})
    data = payload.get('data', {})
    if status == 200 and data.get('mfaEnrollmentRequired'):
        enroll_status, enroll_payload = call(
            'POST', f'{USER}/api/auth/mfa/enroll', body={'mfaToken': data['mfaToken']})
        secret = enroll_payload.get('data', {}).get('secret')
        if enroll_status == 200 and secret:
            call('POST', f'{USER}/api/auth/mfa/activate',
                 body={'mfaToken': data['mfaToken'], 'code': totp_code(secret)})
            status, payload = call('POST', f'{USER}/api/auth/login',
                                   body={'username': username, 'password': password,
                                         'clientId': client})
            data = payload.get('data', {})
    if status == 200 and data.get('mfaRequired') and not data.get('token'):
        status, payload = call('POST', f'{USER}/api/auth/mfa/verify',
                               body={'mfaToken': data['mfaToken'],
                                     'code': totp_code(secret) if secret else ''})
        data = payload.get('data', {})
    check(f'登录 {username}', status == 200 and data.get('token'),
          f'status={status} body={payload}')
    return payload['data']


def switch_tenant(login_data, tenant_id):
    status, payload = call('POST', f'{USER}/api/auth/switch-tenant', login_data['token'],
                           {'tenantId': tenant_id})
    check(f'切换租户 {tenant_id}', status == 200 and payload['data']['tenantId'] == tenant_id,
          f'status={status} body={payload}')
    return payload['data']


def poll(description, fn, timeout=15):
    deadline = time.time() + timeout
    last = None
    while time.time() < deadline:
        last = fn()
        if last:
            check(description, True)
            return
        time.sleep(0.5)
    check(description, False, f'等待超时，最后结果={last}')


def main():
    print('== 健康检查 ==')
    health_urls = [f'http://localhost:{port}'
                   for port in (8080, 8081, 8082, 8083, 8084, 8085, 8086, 8090)]
    health_urls.append(HCM_HEALTH)
    health_urls.append(FIN_HEALTH)
    health_urls.append(EAM_HEALTH)
    health_urls.append(GRC_HEALTH)
    health_urls.append(PAY_HEALTH)
    health_urls.append(OAC_HEALTH)
    health_urls.append(SCM_HEALTH)
    health_urls.append(PM_HEALTH)
    health_urls.append(BI_HEALTH)
    health_urls.append(MOM_HEALTH)
    health_urls.append(AI_HEALTH)
    for base in health_urls:
        status, _ = call('GET', f'{base}/actuator/health')
        check(f'服务 {base} 健康', status == 200)

    print('== 用户端主链 ==')
    zhangsan = login('zhangsan', seed_password('zhangsan'))
    tenants = [t['tenantId'] for t in zhangsan['tenants']]
    check('登录返回可访问租户', 'tnt_demo' in tenants, str(tenants))

    demo = switch_tenant(zhangsan, 'tnt_demo')
    tenant_token = demo['token']
    check('租户令牌含工作台权限点',
          'workbench:read' in demo['permissions'] and 'workbench:app:subscribe' in demo['permissions'],
          str(demo['permissions']))
    check('员工不含待办审批权限', 'workbench:todo:approve' not in demo['permissions'])

    status, payload = call('GET', f'{USER}/api/expense/employee/me', tenant_token)
    employee = payload.get('data', {})
    check('员工组织信息自动带出', status == 200
          and employee.get('name') == '张三'
          and employee.get('departmentName') == '研发中心'
          and employee.get('costCenter') == 'CC-RD-001'
          and employee.get('canSubmit') is True,
          f'status={status} employee={employee}')
    check('审批人回退到租户管理员', employee.get('approverName') == '租户管理员'
          and employee.get('approverSource') == 'TENANT_ADMIN',
          f'approver={employee.get("approverName")}/{employee.get("approverSource")}')

    status, payload = call('GET', f'{USER}/api/expense/reports', tenant_token)
    check('费用域按租户返回 4 条 mock 数据（分页契约）',
          status == 200 and payload['data']['total'] == 4 and len(payload['data']['items']) == 4,
          f'status={status} total={payload.get("data", {}).get("total")} '
          f'size={len(payload.get("data", {}).get("items", []))}')
    check('费用列表分页元数据完整',
          payload['data'].get('page') == 1 and payload['data'].get('size') == 20
          and payload['data'].get('pages') == 1,
          f'page={payload["data"].get("page")} size={payload["data"].get("size")} '
          f'pages={payload["data"].get("pages")}')

    status, payload = call('POST', f'{USER}/api/expense/reports', tenant_token,
                           {'amount': 88.8, 'currency': 'CNY', 'category': 'MEAL'})
    check('提交报销单', status == 200 and payload['data']['status'] == 'PENDING')
    submitted_report_no = payload['data']['reportNo']

    status, payload = call('GET', f'{USER}/api/expense/summary', tenant_token)
    check('费用汇总更新为 5 条', status == 200 and payload['data']['count'] == 5)

    print('== 工作台聚合 ==')
    status, payload = call('GET', f'{USER}/api/workbench/summary', tenant_token)
    summary = payload.get('data', {})
    check('工作台首页统计', status == 200
          and summary.get('tenantId') == 'tnt_demo'
          and summary.get('pendingTodoCount', 0) >= 2
          and summary.get('subscribedAppCount') == 54
          and summary.get('availableAppCount') == 2
          and summary.get('unreadMessageCount', 0) >= 3,
          f'status={status} data={summary}')

    status, payload = call('GET', f'{USER}/api/workbench/todos', tenant_token)
    todo_data = payload.get('data', {})
    check('统一待办列表', status == 200
          and todo_data.get('counts', {}).get('total', 0) >= 3
          and todo_data.get('counts', {}).get('pending', 0) >= 2,
          f'status={status} counts={todo_data.get("counts")}')

    status, payload = call('GET', f'{USER}/api/workbench/todos/td_exp_exp_demo_001', tenant_token)
    todo = payload.get('data', {})
    check('待办详情含字段与时间线', status == 200
          and todo.get('type') == 'EXPENSE_APPROVAL'
          and len(todo.get('detail', {}).get('fields', [])) >= 3
          and len(todo.get('detail', {}).get('timeline', [])) >= 1,
          f'status={status} todo={todo}')

    status, payload = call('POST', f'{USER}/api/workbench/todos/td_sys_demo_001/read', tenant_token)
    check('待办标记已读', status == 200 and payload.get('data', {}).get('unread') is False,
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/workbench/messages', tenant_token)
    message_data = payload.get('data', {})
    check('消息列表与未读计数', status == 200
          and message_data.get('counts', {}).get('total', 0) >= 4
          and message_data.get('counts', {}).get('unread', 0) >= 3,
          f'status={status} counts={message_data.get("counts")}')

    status, payload = call('POST', f'{USER}/api/workbench/messages/msg_demo_002/read', tenant_token)
    check('单条消息已读', status == 200 and payload.get('data', {}).get('read') is True,
          f'status={status}')

    status, payload = call('POST', f'{USER}/api/workbench/messages/read-all', tenant_token,
                           {'category': 'ALL'})
    check('全部消息已读', status == 200 and payload.get('data', {}).get('unreadCount') == 0,
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/workbench/apps', tenant_token)
    apps = payload.get('data', {})
    check('应用清单 54 已订阅 + 2 未开通', status == 200
          and apps.get('subscribedCount') == 54
          and apps.get('availableCount') == 2
          and len(apps.get('items', [])) == 56,
          f'status={status} counts={apps.get("subscribedCount")}/{apps.get("availableCount")}')
    expense_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-exp'), {})
    check('费用应用返回工作台跳转地址', expense_app.get('entryPath') == '/apps/expense',
          str(expense_app))
    fin_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-fin'), {})
    check('财务会计应用已上线并返回 /apps/fin',
          fin_app.get('name') == '财务会计' and fin_app.get('availability') == 'READY'
          and fin_app.get('entryPath') == '/apps/fin',
          str(fin_app))
    ar_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-fin-ar'), {})
    check('应收与收入应用已上线并返回 /apps/fin?tab=ar',
          ar_app.get('name') == '应收与收入' and ar_app.get('availability') == 'READY'
          and ar_app.get('entryPath') == '/apps/fin?tab=ar',
          str(ar_app))
    ap_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-fin-ap'), {})
    check('应付与结算应用已上线并返回 /apps/fin?tab=ap',
          ap_app.get('name') == '应付与结算' and ap_app.get('availability') == 'READY'
          and ap_app.get('entryPath') == '/apps/fin?tab=ap',
          str(ap_app))
    budget_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-fin-budget'), {})
    check('全面预算应用已上线并返回 /apps/fin?tab=budget',
          budget_app.get('name') == '全面预算' and budget_app.get('availability') == 'READY'
          and budget_app.get('entryPath') == '/apps/fin?tab=budget',
          str(budget_app))
    tax_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-fin-tax'), {})
    check('税务与发票应用已上线并返回 /apps/fin?tab=tax',
          tax_app.get('name') == '税务与发票' and tax_app.get('availability') == 'READY'
          and tax_app.get('entryPath') == '/apps/fin?tab=tax',
          str(tax_app))
    for app_id, name, path in (
            ('fl-scm', '丰麟云供应链', '/apps/scm?tab=supplier'),
            ('fl-scm-supplier', '供应商管理', '/apps/scm?tab=supplier'),
            ('fl-scm-purchase', '采购管理', '/apps/scm?tab=purchase'),
            ('fl-scm-inventory', '库存与仓储', '/apps/scm?tab=inventory'),
            ('fl-scm-logistics', '物流与运输', '/apps/scm?tab=logistics'),
            ('fl-scm-replenishment', '需求计划与补货', '/apps/scm?tab=replenishment')):
        scm_app = next((a for a in apps.get('subscribed', []) if a['appId'] == app_id), {})
        check(f'{name}应用已上线并返回 {path}',
              scm_app.get('name') == name
              and scm_app.get('availability') == 'READY'
              and scm_app.get('entryPath') == path, str(scm_app))
    for app_id, name, path in (
            ('fl-crm', '丰麟云客户', '/apps/crm?tab=account'),
            ('fl-crm-account', '客户 360', '/apps/crm?tab=account'),
            ('fl-crm-lead', '线索与商机', '/apps/crm?tab=lead'),
            ('fl-crm-quote', '报价与销售合同', '/apps/crm?tab=quote'),
            ('fl-crm-order', '订单与履约', '/apps/crm?tab=order'),
            ('fl-crm-member', '会员与营销', '/apps/crm?tab=member')):
        crm_app = next((a for a in apps.get('subscribed', []) if a['appId'] == app_id), {})
        check(f'{name}应用已上线并返回 {path}',
              crm_app.get('name') == name
              and crm_app.get('availability') == 'READY'
              and crm_app.get('entryPath') == path, str(crm_app))
    for app_id, name, path in (
            ('fl-prj', '丰麟云项目', '/apps/pm?tab=project'),
            ('fl-pm-project', '立项与计划', '/apps/pm?tab=project'),
            ('fl-pm-execution', '执行与工时', '/apps/pm?tab=execution'),
            ('fl-pm-finance', '成本与收入', '/apps/pm?tab=finance')):
        pm_app = next((a for a in apps.get('subscribed', []) if a['appId'] == app_id), {})
        check(f'{name}应用已上线并返回 {path}',
              pm_app.get('name') == name
              and pm_app.get('availability') == 'READY'
              and pm_app.get('entryPath') == path, str(pm_app))
    asset_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-asset'), {})
    check('固定资产应用已上线并返回 /apps/eam',
          asset_app.get('name') == '固定资产' and asset_app.get('availability') == 'READY'
          and asset_app.get('entryPath') == '/apps/eam',
          str(asset_app))
    contract_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-ctr'), {})
    check('合同应用已上线并返回 /apps/grc',
          contract_app.get('name') == '合同全生命周期'
          and contract_app.get('availability') == 'READY'
          and contract_app.get('entryPath') == '/apps/grc',
          str(contract_app))
    legal_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-grc-legal'), {})
    check('法务与诉讼应用已上线并返回 /apps/grc?tab=legal',
          legal_app.get('name') == '法务与诉讼'
          and legal_app.get('availability') == 'READY'
          and legal_app.get('entryPath') == '/apps/grc?tab=legal',
          str(legal_app))
    audit_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-grc-audit'), {})
    check('内控与审计应用已上线并返回 /apps/grc?tab=audit',
          audit_app.get('name') == '内控与审计'
          and audit_app.get('availability') == 'READY'
          and audit_app.get('entryPath') == '/apps/grc?tab=audit',
          str(audit_app))
    pay_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-pay'), {})
    check('薪酬与个税应用已上线并返回 /apps/pay',
          pay_app.get('name') == '薪酬与个税' and pay_app.get('availability') == 'READY'
          and pay_app.get('entryPath') == '/apps/pay',
          str(pay_app))
    recruit_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-hcm-recruit'), {})
    check('招聘与人才应用已上线并返回 /apps/hcm?tab=recruit',
          recruit_app.get('availability') == 'READY'
          and recruit_app.get('entryPath') == '/apps/hcm?tab=recruit',
          str(recruit_app))
    perf_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-hcm-perf'), {})
    check('绩效与目标应用已上线并返回 /apps/hcm?tab=performance',
          perf_app.get('availability') == 'READY'
          and perf_app.get('entryPath') == '/apps/hcm?tab=performance',
          str(perf_app))
    training_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-hcm-training'), {})
    check('培训与学习应用已上线并返回 /apps/hcm?tab=training',
          training_app.get('name') == '培训与学习'
          and training_app.get('availability') == 'READY'
          and training_app.get('entryPath') == '/apps/hcm?tab=training',
          str(training_app))
    facility_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-eam-facility'), {})
    check('设施与空间应用已上线并返回 /apps/eam?tab=facility',
          facility_app.get('name') == '设施与空间'
          and facility_app.get('availability') == 'READY'
          and facility_app.get('entryPath') == '/apps/eam?tab=facility',
          str(facility_app))
    oac_admin_app = next((a for a in apps.get('subscribed', []) if a['appId'] == 'fl-oac-admin'), {})
    check('行政服务应用已上线并返回 /apps/oac?tab=admin',
          oac_admin_app.get('name') == '行政服务'
          and oac_admin_app.get('availability') == 'READY'
          and oac_admin_app.get('entryPath') == '/apps/oac?tab=admin',
          str(oac_admin_app))

    status, payload = call('POST', f'{USER}/api/workbench/apps/fl-exp/launch', tenant_token)
    check('启动费用应用', status == 200 and payload.get('data', {}).get('entryPath') == '/apps/expense',
          f'status={status} body={payload}')

    status, _ = call('POST', f'{USER}/api/workbench/apps/fl-mkt/launch', tenant_token)
    check('未订阅应用禁止启动', status == 403, f'status={status}')

    status, payload = call('POST', f'{USER}/api/workbench/apps/fl-mkt/subscribe', tenant_token)
    check('订阅开通未开通应用', status == 200
          and payload.get('data', {}).get('subscription') == 'SUBSCRIBED',
          f'status={status} body={payload}')

    status, _ = call('POST', f'{USER}/api/workbench/apps/fl-mkt/subscribe', tenant_token)
    check('重复订阅返回 409', status == 409, f'status={status}')

    status, payload = call('GET', f'{USER}/api/workbench/summary', tenant_token)
    check('订阅后可开通数量更新为 1', status == 200
          and payload.get('data', {}).get('availableAppCount') == 1,
          f'status={status} data={payload.get("data")}')

    print('== 事件驱动：报销提交 → 工作台待办 ==')

    def submitted_todo_visible():
        status, payload = call('GET',
                               f'{USER}/api/workbench/todos?keyword={submitted_report_no}',
                               tenant_token)
        return status == 200 and payload.get('data', {}).get('total') == 1

    poll('报销提交事件生成待办', submitted_todo_visible)

    status, payload = call('GET',
                           f'{USER}/api/workbench/todos?keyword={submitted_report_no}',
                           tenant_token)
    submitted_todo = (payload.get('data', {}).get('items') or [{}])[0]
    check('待办展示申请人/部门/金额/审批人', status == 200
          and submitted_todo.get('applicant') == '张三'
          and submitted_todo.get('department') == '研发中心'
          and float(submitted_todo.get('amount') or 0) == 88.8
          and submitted_todo.get('approver', {}).get('name') == '租户管理员',
          f'status={status} todo={submitted_todo}')

    status, payload = call('GET', f'{USER}/api/workbench/messages?keyword='
                                  + urllib.parse.quote('费用报销'), tenant_token)
    submitted_messages = payload.get('data', {}).get('items', [])
    check('工作台消息包含申请人部门与金额', status == 200
          and any('研发中心' in m.get('body', '') and '88.8' in m.get('body', '')
                  for m in submitted_messages),
          f'status={status} messages={submitted_messages[:2]}')

    print('== 权限与审批（租户管理员） ==')
    status, _ = call('POST', f'{USER}/api/workbench/todos/td_exp_exp_demo_001/approve',
                     tenant_token, {'comment': '员工无权审批'})
    check('员工审批返回 403', status == 403, f'status={status}')

    tenantadmin = login('tenantadmin', seed_password('tenantadmin'))
    admin_tenant = switch_tenant(tenantadmin, 'tnt_demo')
    manager_token = admin_tenant['token']
    check('租户管理员含审批权限', 'workbench:todo:approve' in admin_tenant['permissions'],
          str(admin_tenant['permissions']))

    status, payload = call('GET',
                           f'{USER}/api/workbench/todos?keyword={submitted_report_no}',
                           manager_token)
    routed_todo = (payload.get('data', {}).get('items') or [{}])[0]
    routed_todo_id = routed_todo.get('id')
    status, payload = call('POST', f'{USER}/api/workbench/todos/{routed_todo_id}/approve',
                           manager_token, {'comment': '组织与审批人校验通过'})
    check('路由审批人处理新报销待办', status == 200
          and payload.get('data', {}).get('status') == 'APPROVED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/workbench/todos/td_exp_exp_demo_001/approve',
                           manager_token, {'comment': '票据齐全，同意报销'})
    check('待办审批通过', status == 200 and payload.get('data', {}).get('status') == 'APPROVED',
          f'status={status} body={payload}')

    status, _ = call('POST', f'{USER}/api/workbench/todos/td_exp_exp_demo_001/approve',
                     manager_token, {'comment': '重复审批'})
    check('重复审批返回 409', status == 409, f'status={status}')

    def expense_report_approved():
        status, payload = call('GET', f'{USER}/api/expense/reports', manager_token)
        if status != 200:
            return False
        return any(item['id'] == 'exp_demo_001' and item['status'] == 'APPROVED'
                   for item in payload.get('data', {}).get('items', []))

    poll('审批结果事件回流费用域', expense_report_approved)

    print('== 财务会计（FL-FIN-03）主链 ==')
    caiwu = login('caiwu', seed_password('caiwu'))
    caiwu_tenant = switch_tenant(caiwu, 'tnt_demo')
    accountant_token = caiwu_tenant['token']
    check('财务会计划分制单/审核/记账权限',
          'fin:voucher:write' in caiwu_tenant['permissions']
          and 'fin:voucher:post' not in caiwu_tenant['permissions'],
          str(caiwu_tenant['permissions']))

    status, _ = call('GET', f'{USER}/api/fin/accounts/tree', tenant_token)
    check('普通员工无财务会计权限返回 403', status == 403, f'status={status}')

    status, payload = call('GET', f'{USER}/api/fin/accounts/tree', accountant_token)
    check('科目树含演示科目', status == 200 and payload['data']['accountCount'] >= 30
          and payload['data']['maxLevel'] >= 2, f'status={status} tree={payload.get("data")}')

    status, payload = call('POST', f'{USER}/api/fin/vouchers', accountant_token, {
        'voucherDate': '2026-12-17', 'summary': '借贷不平校验',
        'lines': [
            {'accountCode': '660201', 'debitAmount': 100, 'creditAmount': 0},
            {'accountCode': '224101', 'debitAmount': 0, 'creditAmount': 90},
        ],
    })
    check('借贷不平凭证被拒绝', status == 400, f'status={status} body={payload}')

    def expense_voucher_ready():
        status, payload = call('GET', f'{USER}/api/fin/vouchers?keyword=EXP202612010001',
                               accountant_token)
        items = payload.get('data', {}).get('items') or []
        return status == 200 and len(items) == 1 and items[0]['source'] == 'EXPENSE'

    poll('报销审批通过自动生成凭证', expense_voucher_ready)

    status, payload = call('GET', f'{USER}/api/fin/vouchers?keyword=EXP202612010001',
                           accountant_token)
    auto_voucher = (payload.get('data', {}).get('items') or [{}])[0]
    voucher_id = auto_voucher.get('id')
    check('自动凭证借贷与来源正确', auto_voucher.get('status') == 'DRAFT'
          and float(auto_voucher.get('totalDebit') or 0) == 1280.5
          and float(auto_voucher.get('totalCredit') or 0) == 1280.5
          and auto_voucher.get('sourceRef') == 'exp_demo_001',
          str(auto_voucher))

    status, _ = call('POST', f'{USER}/api/fin/vouchers/{voucher_id}/review', accountant_token,
                     {'comment': '制单人自审'})
    check('制单人不能审核自己的凭证', status == 403, f'status={status}')

    status, payload = call('POST', f'{USER}/api/fin/vouchers/{voucher_id}/submit',
                           accountant_token)
    check('提交凭证审核', status == 200 and payload['data']['status'] == 'SUBMITTED',
          f'status={status} body={payload}')

    manager_fin = login('caiwuzhuguan', seed_password('caiwuzhuguan'))
    manager_fin_tenant = switch_tenant(manager_fin, 'tnt_demo')
    manager_fin_token = manager_fin_tenant['token']
    check('财务主管含审核与关账权限',
          'fin:voucher:review' in manager_fin_tenant['permissions']
          and 'fin:period:close' in manager_fin_tenant['permissions'],
          str(manager_fin_tenant['permissions']))

    status, payload = call('POST', f'{USER}/api/fin/vouchers/{voucher_id}/review',
                           manager_fin_token, {'comment': '票据齐全'})
    check('财务主管审核凭证', status == 200 and payload['data']['status'] == 'REVIEWED',
          f'status={status} body={payload}')

    status, _ = call('POST', f'{USER}/api/fin/vouchers/{voucher_id}/post', manager_fin_token)
    check('审核人不能兼任记账人', status == 403, f'status={status}')

    status, payload = call('POST', f'{USER}/api/fin/vouchers/{voucher_id}/post', manager_token)
    check('租户管理员记账', status == 200 and payload['data']['status'] == 'POSTED',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/fin/reports/balance-sheet?period=2026-12',
                           manager_fin_token)
    sheet = payload.get('data', {})
    check('资产负债表平衡', status == 200 and sheet.get('balanced') is True
          and float(sheet.get('totalAssets') or 0) == 9400000.0,
          f'status={status} sheet={sheet}')

    status, payload = call('GET', f'{USER}/api/fin/reports/profit-loss?period=2026-12',
                           manager_fin_token)
    profit = payload.get('data', {})
    check('利润表反映本期费用', status == 200
          and float(profit.get('yearExpense') or 0) >= 1280.5,
          f'status={status} profit={profit}')

    status, payload = call('GET', f'{USER}/api/fin/reports/ledger?period=2026-12',
                           manager_fin_token)
    ledger = payload.get('data', {})
    check('科目余额表试算平衡', status == 200 and ledger.get('balanced') is True,
          f'status={status} ledger={ledger}')

    status, payload = call('GET', f'{USER}/api/fin/vouchers?keyword=EXP202612010001',
                           manager_fin_token)
    posted = (payload.get('data', {}).get('items') or [{}])[0]
    check('账证一致：凭证已记账', posted.get('status') == 'POSTED'
          and posted.get('postedBy') == 'u_tadmin', str(posted))

    status, payload = call('POST', f'{USER}/api/fin/periods/tnt_demo_p_2026-11/close',
                           manager_fin_token, {'comment': '十一月关账'})
    check('月结关账', status == 200 and payload['data']['period']['status'] == 'CLOSED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/fin/vouchers', accountant_token, {
        'voucherDate': '2026-11-20', 'summary': '关账后录入',
        'lines': [
            {'accountCode': '660201', 'debitAmount': 10, 'creditAmount': 0},
            {'accountCode': '224101', 'debitAmount': 0, 'creditAmount': 10},
        ],
    })
    check('关账后禁止录入凭证', status == 422, f'status={status} body={payload}')

    print('== 固定资产（FL-EAM-01）主链 ==')
    status, _ = call('GET', f'{USER}/api/eam/assets', tenant_token)
    check('员工无固定资产权限返回 403', status == 403, f'status={status}')

    status, payload = call('GET', f'{USER}/api/eam/meta/options', manager_token)
    meta = payload.get('data', {})
    check('固定资产元数据', status == 200
          and len(meta.get('categories', [])) == 5
          and len(meta.get('locations', [])) == 3,
          f'status={status} categories={len(meta.get("categories", []))}')

    status, payload = call('GET', f'{USER}/api/eam/assets', manager_token)
    check('种子资产卡 20 张', status == 200 and payload['data']['total'] == 20,
          f'status={status} total={payload.get("data", {}).get("total")}')

    category = meta['categories'][0]
    location = meta['locations'][0]
    status, payload = call('POST', f'{USER}/api/eam/assets', manager_token, {
        'name': '冒烟测试服务器', 'categoryId': category['id'], 'spec': '2U 机架式',
        'purchaseDate': '2025-01-10', 'originalCost': 60000,
        'departmentId': 'dept_demo_rd', 'departmentName': '研发中心',
        'locationId': location['id'], 'custodianName': '张三',
    })
    check('购置入账生成资产卡片', status == 200
          and payload['data']['status'] == 'IDLE'
          and payload['data']['assetNo'].endswith('-0021'),
          f'status={status} body={payload}')
    asset_id = payload['data']['id']
    asset_no = payload['data']['assetNo']

    status, payload = call('POST', f'{USER}/api/eam/assets/{asset_id}/issue', manager_token,
                           {'departmentName': '研发中心', 'custodianName': '张三'})
    check('领用资产流转为在用', status == 200 and payload['data']['status'] == 'IN_USE',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/eam/assets/{asset_id}/timeline', manager_token)
    check('资产变更时间线含购置与领用', status == 200
          and [e['eventType'] for e in payload['data']][:2] == ['PURCHASE', 'ISSUE'],
          f'status={status} timeline={payload.get("data")}')

    status, payload = call('GET', f'{USER}/api/eam/depreciation/preview?period=2026-12',
                           manager_token)
    preview = payload.get('data', {})
    check('折旧预览覆盖全部在用资产', status == 200 and preview.get('assetCount', 0) >= 21
          and float(preview.get('totalAmount') or 0) > 0,
          f'status={status} preview={preview.get("assetCount")}/{preview.get("totalAmount")}')

    status, payload = call('POST', f'{USER}/api/eam/depreciation/runs', manager_token,
                           {'period': '2026-12', 'remark': '冒烟计提'})
    depreciation = payload.get('data', {})
    check('月度折旧计提成功', status == 200 and depreciation.get('status') == 'POSTED'
          and float(depreciation.get('totalAmount') or 0) > 0
          and depreciation.get('eventId'), f'status={status} body={payload}')
    run_id = depreciation['id']
    total_depreciation = float(depreciation['totalAmount'])

    status, _ = call('POST', f'{USER}/api/eam/depreciation/runs', manager_token,
                     {'period': '2026-12'})
    check('同期重复计提取返回 409', status == 409, f'status={status}')

    def depreciation_voucher_ready():
        status, payload = call('GET', f'{USER}/api/fin/vouchers?keyword={run_id}',
                               manager_fin_token)
        items = payload.get('data', {}).get('items') or []
        return status == 200 and len(items) == 1 and items[0]['source'] == 'EAM_DEPRECIATION'

    poll('折旧事件生成财务凭证（账实一致）', depreciation_voucher_ready)

    status, payload = call('GET', f'{USER}/api/fin/vouchers?keyword={run_id}', manager_fin_token)
    depreciation_voucher = (payload.get('data', {}).get('items') or [{}])[0]
    check('折旧凭证借贷与金额正确', depreciation_voucher.get('status') == 'POSTED'
          and depreciation_voucher.get('sourceRef') == run_id
          and abs(float(depreciation_voucher.get('totalDebit') or 0)
                  - total_depreciation) < 0.01,
          str(depreciation_voucher))

    status, payload = call('POST', f'{USER}/api/eam/inventory/plans', manager_token, {
        'name': '冒烟盘点计划', 'startDate': '2026-12-20', 'endDate': '2026-12-25',
        'owner': '赵六', 'assetIds': [asset_id],
    })
    plan = payload.get('data', {})
    check('新建盘点计划生成任务', status == 200 and plan.get('plan', {}).get('status') == 'DRAFT'
          and len(plan.get('tasks', [])) == 1, f'status={status} body={payload}')
    plan_id = plan['plan']['id']
    task_id = plan['tasks'][0]['id']

    status, _ = call('POST', f'{USER}/api/eam/inventory/plans/{plan_id}/start', manager_token)
    check('开始盘点计划', status == 200, f'status={status}')

    status, payload = call('POST', f'{USER}/api/eam/inventory/tasks/{task_id}/check',
                           manager_token, {'result': 'FOUND', 'remark': '账实相符'})
    check('录入盘点结果', status == 200 and payload['data']['result'] == 'FOUND',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/eam/inventory/plans/{plan_id}/close',
                           manager_token)
    check('结束盘点计划', status == 200
          and payload['data']['plan']['status'] == 'COMPLETED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/eam/assets/{asset_id}/dispose', manager_token,
                           {'disposeType': 'SCRAP', 'disposeDate': '2026-12-26',
                            'income': 800, 'reason': '冒烟报废'})
    check('资产报废处置', status == 200 and payload['data']['status'] == 'DISPOSED',
          f'status={status} body={payload}')

    status, _ = call('POST', f'{USER}/api/eam/assets/{asset_id}/dispose', manager_token,
                     {'disposeType': 'SCRAP'})
    check('重复处置返回 409', status == 409, f'status={status}')

    status, payload = call('GET', f'{USER}/api/eam/assets?keyword={asset_no}', manager_token)
    check('处置资产可追溯', status == 200 and payload['data']['total'] == 1
          and payload['data']['items'][0]['disposeType'] == 'SCRAP',
          f'status={status} body={payload}')

    print('== 合同全生命周期（FL-GRC-01）主链 ==')
    status, _ = call('GET', f'{USER}/api/grc/contracts', tenant_token)
    check('员工无合同权限返回 403', status == 403, f'status={status}')

    status, payload = call('GET', f'{USER}/api/grc/meta/options', manager_token)
    grc_meta = payload.get('data', {})
    check('合同元数据', status == 200
          and len(grc_meta.get('types', [])) >= 5
          and len(grc_meta.get('counterparties', [])) >= 5,
          f'status={status} types={len(grc_meta.get("types", []))}')

    status, payload = call('GET', f'{USER}/api/grc/contracts', manager_token)
    check('合同种子 10 份', status == 200
          and payload.get('data', {}).get('total') == 10,
          f'status={status} total={payload.get("data", {}).get("total")}')

    grc_type = grc_meta['types'][0]
    grc_cp = grc_meta['counterparties'][0]
    status, payload = call('POST', f'{USER}/api/grc/contracts', manager_token, {
        'name': '冒烟测试合同全生命周期', 'typeId': grc_type['id'],
        'counterpartyId': grc_cp['id'], 'amount': 100000, 'currency': 'CNY',
        'startDate': '2027-01-01', 'endDate': '2027-12-31',
        'departmentId': 'dept_demo_rd', 'departmentName': '研发中心',
    })
    check('起草合同', status == 200 and payload.get('data', {}).get('status') == 'DRAFT',
          f'status={status} body={payload}')
    grc_contract_id = payload['data']['id']

    status, payload = call('POST', f'{USER}/api/grc/contracts/{grc_contract_id}/submit',
                           manager_token, {'comment': '冒烟提交'})
    check('提交合同审批', status == 200
          and payload.get('data', {}).get('status') == 'PENDING_APPROVAL',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/grc/contracts/{grc_contract_id}/approve',
                           manager_token, {'decision': 'APPROVE', 'comment': '冒烟审批'})
    check('合同审批通过', status == 200
          and payload.get('data', {}).get('status') == 'APPROVED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/grc/contracts/{grc_contract_id}/sign',
                           manager_token, {'signType': 'INTERNAL', 'signerName': '租户管理员'})
    check('合同签署', status == 200 and payload.get('data', {}).get('status') == 'SIGNED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/grc/contracts/{grc_contract_id}/renew',
                           manager_token, {
                               'newStartDate': '2028-01-01', 'newEndDate': '2028-12-31',
                               'amount': 120000, 'remark': '冒烟续签',
                           })
    renewed_contract = payload.get('data', {})
    check('合同续签生成新合同', status == 200
          and renewed_contract.get('status') == 'DRAFT'
          and renewed_contract.get('previousContractId') == grc_contract_id,
          f'status={status} body={payload}')
    renewed_id = renewed_contract.get('id')

    status, payload = call('POST', f'{USER}/api/grc/contracts/{renewed_id}/submit',
                           manager_token, {'comment': '续签合同提交'})
    check('续签合同提交审批', status == 200
          and payload.get('data', {}).get('status') == 'PENDING_APPROVAL',
          f'status={status} body={payload}')
    status, _ = call('POST', f'{USER}/api/grc/contracts/{renewed_id}/approve',
                     manager_token, {'decision': 'APPROVE'})
    check('续签合同审批通过', status == 200, f'status={status}')
    status, _ = call('POST', f'{USER}/api/grc/contracts/{renewed_id}/sign',
                     manager_token, {'signType': 'INTERNAL', 'signerName': '租户管理员'})
    check('续签合同签署', status == 200, f'status={status}')

    status, payload = call('POST', f'{USER}/api/grc/contracts/{renewed_id}/terminate',
                           manager_token, {'reason': '冒烟终止'})
    check('合同终止', status == 200
          and payload.get('data', {}).get('status') == 'TERMINATED',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/grc/contracts/{grc_contract_id}', manager_token)
    grc_detail = payload.get('data', {})
    check('原合同已续签并留痕', status == 200
          and grc_detail.get('contract', {}).get('status') == 'RENEWED'
          and len(grc_detail.get('renewals', [])) >= 1,
          f'status={status} detail={grc_detail.get("contract", {})}')

    status, payload = call('POST', f'{USER}/api/grc/reminders/scan', manager_token,
                           {'withinDays': 30})
    check('到期续签提醒扫描', status == 200
          and payload.get('data', {}).get('withinDays') == 30,
          f'status={status} body={payload}')

    print('== 薪酬与个税（FL-HCM-03）主链 ==')
    status, _ = call('GET', f'{USER}/api/pay/payroll/batches', tenant_token)
    check('员工无薪酬权限返回 403', status == 403, f'status={status}')

    status, payload = call('GET', f'{USER}/api/pay/meta/options', manager_token)
    pay_meta = payload.get('data', {})
    check('薪酬元数据字典', status == 200
          and len(pay_meta.get('salaryItemTypes', [])) == 2
          and len(pay_meta.get('deductionTypes', [])) == 6
          and pay_meta.get('defaultCity') == 'SHANGHAI',
          f'status={status} meta={pay_meta}')

    status, payload = call('GET', f'{USER}/api/pay/salary-items', manager_token)
    check('薪资项目 6 类', status == 200 and len(payload.get('data', [])) == 6,
          f'status={status} size={len(payload.get("data", []))}')

    status, payload = call('GET', f'{USER}/api/pay/profiles?size=50', manager_token)
    profiles = payload.get('data', {})
    check('员工薪资档案 10 份', status == 200 and profiles.get('total') == 10
          and len(profiles.get('items', [])) == 10,
          f'status={status} total={profiles.get("total")}')

    status, payload = call('GET', f'{USER}/api/pay/social-configs', manager_token)
    check('社保公积金城市配置齐全', status == 200
          and len(payload.get('data', [])) >= 2
          and any(c.get('city') == 'SHANGHAI' and c.get('pensionEmployeeRate') == 0.08
                  for c in payload.get('data', [])),
          f'status={status} configs={payload.get("data")}')

    status, payload = call('GET', f'{USER}/api/pay/special-deductions', manager_token)
    check('专项附加扣除样例', status == 200 and len(payload.get('data', [])) >= 5,
          f'status={status} size={len(payload.get("data", []))}')

    status, payload = call('GET', f'{USER}/api/pay/payroll/batches', manager_token)
    pay_batches = payload.get('data', {})
    seeded_batch = (pay_batches.get('items') or [{}])[0]
    pay_batch_id = seeded_batch.get('id')
    check('2026-12 种子算薪批次', status == 200
          and pay_batches.get('total') == 1
          and seeded_batch.get('periodNo') == '2026-12'
          and seeded_batch.get('status') == 'DRAFT',
          f'status={status} batch={seeded_batch}')

    status, payload = call('POST', f'{USER}/api/pay/payroll/batches/{pay_batch_id}/calculate',
                           manager_token)
    calculated = payload.get('data', {})
    check('月度算薪：应发/社保/公积金/个税/实发', status == 200
          and calculated.get('employeeCount') == 10
          and abs(calculated.get('grossTotal', 0) - 296800.00) < 0.01
          and abs(calculated.get('socialEmployeeTotal', 0) - 26556.71) < 0.01
          and abs(calculated.get('fundEmployeeTotal', 0) - 17704.47) < 0.01
          and abs(calculated.get('taxTotal', 0) - 6211.88) < 0.01
          and abs(calculated.get('netTotal', 0) - 246326.94) < 0.01,
          f'status={status} batch={calculated}')

    status, payload = call('GET', f'{USER}/api/pay/payroll/batches/{pay_batch_id}/items',
                           manager_token)
    pay_items = payload.get('data', [])
    zhang_item = next((i for i in pay_items if i['employeeId'] == 'emp_demo_001'), {})
    check('工资表行：张三应发 33000 / 个税 633 / 实发 27467', status == 200
          and len(pay_items) == 10
          and abs(zhang_item.get('grossAmount', 0) - 33000.00) < 0.01
          and abs(zhang_item.get('socialEmployee', 0) - 2940.00) < 0.01
          and abs(zhang_item.get('taxAmount', 0) - 633.00) < 0.01
          and abs(zhang_item.get('netAmount', 0) - 27467.00) < 0.01,
          f'status={status} item={zhang_item}')

    status, payload = call('POST', f'{USER}/api/pay/payroll/batches/{pay_batch_id}/submit',
                           manager_token, {'comment': '提交工资表审批'})
    check('提交工资表审批', status == 200
          and payload.get('data', {}).get('status') == 'PENDING_APPROVAL',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/pay/tax-details?period=2026-12', manager_token)
    check('个税明细按累计预扣返回 10 条', status == 200
          and len(payload.get('data', [])) == 10,
          f'status={status} size={len(payload.get("data", []))}')

    status, payload = call('POST', f'{USER}/api/pay/payroll/batches/{pay_batch_id}/approve',
                           manager_token, {'decision': 'APPROVE', 'comment': '同意发放'})
    check('审批通过工资表', status == 200
          and payload.get('data', {}).get('status') == 'APPROVED',
          f'status={status} body={payload}')

    status, _ = call('POST', f'{USER}/api/pay/payroll/batches/{pay_batch_id}/approve',
                     manager_token, {'decision': 'APPROVE'})
    check('重复审批返回 409', status == 409, f'status={status}')

    status, payload = call('POST', f'{USER}/api/pay/payroll/batches/{pay_batch_id}/payslips',
                           manager_token)
    check('发放工资条 10 张', status == 200
          and payload.get('data', {}).get('issuedCount') == 10,
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/pay/payslips?period=2026-12&size=50',
                           manager_token)
    manager_payslips = payload.get('data', {}).get('items', [])
    check('工资条分页 10 条', status == 200
          and payload.get('data', {}).get('total') == 10,
          f'status={status} total={payload.get("data", {}).get("total")}')

    status, payload = call('GET', f'{USER}/api/pay/payslips?period=2026-12&size=50',
                           tenant_token)
    self_payslips = payload.get('data', {}).get('items', [])
    check('员工自助仅能看到本人工资条', status == 200
          and len(self_payslips) == 1
          and self_payslips[0].get('employeeName') == '张三',
          f'status={status} items={self_payslips}')

    others = [item for item in manager_payslips
              if item.get('employeeName') != '张三']
    if others:
        status, payload = call('GET', f'{USER}/api/pay/payslips/{others[0].get("id")}',
                               tenant_token)
        check('员工不能查看他人工资条详情', status == 403, f'status={status} body={payload}')

    status, payload = call('GET',
                           f'{USER}/api/pay/payroll/batches/{pay_batch_id}/bank-file',
                           manager_token)
    bank_file = payload.get('data', {})
    check('银行代发 CSV 10 行且金额正确', status == 200
          and bank_file.get('recordCount') == 10
          and abs(bank_file.get('totalAmount', 0) - 246326.94) < 0.01
          and bank_file.get('content', '').startswith('工号,姓名,开户银行,银行账号,实发金额,摘要')
          and 'EMP-2024-001,张三' in bank_file.get('content', ''),
          f'status={status} file={bank_file.get("fileNo")}')

    def payroll_voucher_ready():
        status, payload = call('GET', f'{USER}/api/fin/vouchers?keyword={pay_batch_id}',
                               manager_fin_token)
        items = payload.get('data', {}).get('items', [])
        return (status == 200 and len(items) == 1 and items[0].get('source') == 'PAYROLL'
                and items[0].get('status') == 'POSTED')

    poll('工资审批事件生成工资凭证', payroll_voucher_ready)

    status, payload = call('GET', f'{USER}/api/fin/vouchers?keyword={pay_batch_id}',
                           manager_fin_token)
    payroll_voucher = (payload.get('data', {}).get('items') or [{}])[0]
    check('工资凭证借贷平衡（借费用/贷社保/公积金/个税/银行）', status == 200
          and abs(payroll_voucher.get('totalDebit', 0) - 383298.98) < 0.01
          and abs(payroll_voucher.get('totalCredit', 0) - 383298.98) < 0.01
          and [line.get('accountCode') for line in payroll_voucher.get('lines', [])]
          == ['660207', '2212', '2213', '2222', '1002'],
          f'status={status} voucher={payroll_voucher}')

    status, payload = call('POST', f'{USER}/api/pay/payroll/batches/{pay_batch_id}/lock',
                           manager_token, {'comment': '工资表锁定'})
    check('锁定工资表', status == 200
          and payload.get('data', {}).get('status') == 'LOCKED',
          f'status={status} body={payload}')

    print('== 租户隔离 ==')
    lisi = login('lisi', seed_password('lisi'))
    second = switch_tenant(lisi, 'tnt_second')
    status, payload = call('GET', f'{USER}/api/expense/reports', second['token'])
    check('第二租户仅见自己的 2 条数据', status == 200 and payload['data']['total'] == 2
          and len(payload['data']['items']) == 2,
          f'status={status} total={payload.get("data", {}).get("total")} '
          f'size={len(payload.get("data", {}).get("items", []))}')

    status, payload = call('GET', f'{USER}/api/grc/contracts', second['token'])
    check('员工无合同权限返回 403', status == 403, f'status={status}')

    second_admin = login('tenantadmin2', seed_password('tenantadmin2'))
    second_admin_session = switch_tenant(second_admin, 'tnt_second')
    status, payload = call('GET', f'{USER}/api/grc/contracts', second_admin_session['token'])
    check('第二租户合同数据隔离', status == 200
          and payload.get('data', {}).get('total') == 0,
          f'status={status} total={payload.get("data", {}).get("total")}')

    status, payload = call('GET', f'{USER}/api/pay/payroll/batches',
                           second_admin_session['token'])
    check('第二租户薪酬批次隔离', status == 200
          and payload.get('data', {}).get('total') == 0,
          f'status={status} total={payload.get("data", {}).get("total")}')

    status, payload = call('GET', f'{USER}/api/expense/employee/me', second['token'])
    check('第二租户员工组织投影隔离且可提交', status == 200
          and payload.get('data', {}).get('name') == '李四'
          and payload.get('data', {}).get('departmentName') == '制造基地'
          and payload.get('data', {}).get('canSubmit') is True,
          f'status={status} employee={payload.get("data")}')

    status, payload = call('GET', f'{USER}/api/workbench/todos', second['token'])
    check('第二租户工作台待办隔离', status == 200
          and payload.get('data', {}).get('counts', {}).get('total') == 2,
          f'status={status} counts={payload.get("data", {}).get("counts")}')

    status, _ = call('GET', f'{USER}/api/workbench/todos/td_exp_exp_demo_001', second['token'])
    check('跨租户读取待办详情返回 404', status == 404, f'status={status}')

    status, _ = call('GET', f'{USER}/api/fin/vouchers', second['token'])
    check('第二租户无财务会计权限返回 403', status == 403, f'status={status}')

    print('== 事件消费幂等 ==')
    event_id = 'evt_smoke_' + uuid.uuid4().hex[:12]
    report_id = 'exp_smoke_' + uuid.uuid4().hex[:8]
    report_no = 'EXP2026129' + uuid.uuid4().hex[:5].upper()
    envelope = {
        'eventId': event_id,
        'eventType': 'fl.expense.report.submitted',
        'schemaVersion': 1,
        'source': 'fl-biz-expense',
        'tenantId': 'tnt_demo',
        'occurredAt': '2026-12-17T06:00:00Z',
        'payload': {
            'reportId': report_id,
            'reportNo': report_no,
            'tenantId': 'tnt_demo',
            'applicant': '张三',
            'amount': 260.0,
            'currency': 'CNY',
            'category': 'MEAL',
            'status': 'PENDING',
            'submittedAt': '2026-12-17T06:00:00Z'
        }
    }
    internal_headers = {
        'X-FL-User': 'event-relay',
        'X-FL-User-Name': 'event-relay',
        'X-FL-Tenant': 'tnt_demo',
        'X-FL-Event-Topic': 'fl.expense.report.submitted'
    }
    status, payload = call('POST', f'{WORKBENCH}/internal/events', body=envelope,
                           headers=internal_headers)
    check('首次事件投递被处理', status == 200 and payload.get('data', {}).get('handled') is True,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{WORKBENCH}/internal/events', body=envelope,
                           headers=internal_headers)
    check('重复事件被幂等跳过', status == 200
          and payload.get('data', {}).get('duplicated') is True,
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/workbench/todos?keyword={report_no}', tenant_token)
    check('重复事件只生成一条待办', status == 200
          and payload.get('data', {}).get('total') == 1,
          f'status={status} total={payload.get("data", {}).get("total")}')

    print('== 组织人事（HCM）主链 ==')
    status, payload = call('GET', f'{USER}/api/hcm/org/tree', manager_token)
    tree = payload.get('data', {})
    check('组织架构树', status == 200 and tree.get('departmentCount', 0) >= 3
          and tree.get('employeeCount', 0) >= 10,
          f'status={status} tree={tree}')

    status, payload = call('GET', f'{USER}/api/hcm/employees', manager_token)
    roster = payload.get('data', {})
    check('员工花名册分页', status == 200 and roster.get('total', 0) >= 10
          and len(roster.get('items', [])) >= 10,
          f'status={status} total={roster.get("total")}')

    status, payload = call('GET', f'{USER}/api/hcm/employees?status=PROBATION', manager_token)
    check('按状态筛选试用期员工', status == 200
          and payload.get('data', {}).get('total', 0) >= 1,
          f'status={status} total={payload.get("data", {}).get("total")}')

    status, payload = call('GET', f'{USER}/api/hcm/directory', manager_token)
    check('通讯录按租户返回', status == 200
          and payload.get('data', {}).get('total', 0) >= 10,
          f'status={status} total={payload.get("data", {}).get("total")}')

    employee_no = 'EMP-SMOKE-' + uuid.uuid4().hex[:6].upper()
    username_seed = 'smoke' + uuid.uuid4().hex[:6]
    status, payload = call('POST', f'{USER}/api/hcm/employees', manager_token, {
        'employeeNo': employee_no,
        'name': '冒烟员工',
        'gender': 'FEMALE',
        'mobile': '13800007777',
        'email': f'{username_seed}@fenglin.demo',
        'departmentId': 'dept_demo_hr',
        'positionId': 'pos_demo_hrbp',
        'managerId': 'emp_demo_003',
        'employmentType': 'FULL_TIME',
        'hireDate': '2026-12-18',
        'probationMonths': 3,
        'username': username_seed,
    })
    created = payload.get('data', {}).get('employee', {})
    check('入职并开通 IAM 账号', status == 200 and created.get('status') == 'PROBATION'
          and created.get('iamAccount', {}).get('username'),
          f'status={status} employee={created}')
    employee_id = created.get('id')
    iam_username = created.get('iamAccount', {}).get('username')

    status, payload = call('GET', f'{USER}/api/users', manager_token)
    iam_users = {item['username']: item for item in payload.get('data', [])}
    check('IAM 账号绑定员工且待激活',
          status == 200 and iam_users.get(iam_username, {}).get('status') == 'PENDING',
          f'status={status} user={iam_users.get(iam_username)}')

    status, payload = call('POST', f'{USER}/api/hcm/employees/{employee_id}/regularize',
                           manager_token, {'effectiveDate': '2027-03-18', 'remark': '冒烟转正'})
    check('办理转正', status == 200
          and payload.get('data', {}).get('employee', {}).get('status') == 'ACTIVE',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/hcm/employees/{employee_id}/transfer',
                           manager_token, {
                               'departmentId': 'dept_demo_fin',
                               'positionId': 'pos_demo_finance',
                               'managerId': 'emp_demo_008',
                               'effectiveDate': '2027-04-01',
                               'remark': '冒烟调岗',
                           })
    check('办理调岗', status == 200
          and payload.get('data', {}).get('employee', {}).get('department', {}).get('id')
          == 'dept_demo_fin',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/hcm/employees/{employee_id}/timeline', manager_token)
    check('员工异动时间线', status == 200
          and len(payload.get('data', {}).get('items', [])) >= 3,
          f'status={status} timeline={payload.get("data")}')

    status, payload = call('POST', f'{USER}/api/hcm/employees/{employee_id}/offboard',
                           manager_token, {'leaveDate': '2027-06-30', 'reason': '冒烟测试离职'})
    check('办理离职并停用账号', status == 200
          and payload.get('data', {}).get('employee', {}).get('status') == 'LEFT'
          and payload.get('data', {}).get('employee', {}).get('iamAccount', {}).get('status')
          == 'DISABLED',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/users', manager_token)
    iam_users = {item['username']: item for item in payload.get('data', [])}
    check('离职后 IAM 账号已停用',
          status == 200 and iam_users.get(iam_username, {}).get('status') == 'DISABLED',
          f'status={status} user={iam_users.get(iam_username)}')

    status, payload = call('GET', f'{USER}/api/hcm/employees', tenant_token)
    check('员工自助仅见本人档案', status == 200
          and payload.get('data', {}).get('total') == 1
          and payload['data']['items'][0]['id'] == 'emp_demo_001',
          f'status={status} data={payload.get("data")}')

    status, _ = call('POST', f'{USER}/api/hcm/employees/emp_demo_001/offboard', tenant_token,
                     {'reason': '员工无权办理离职'})
    check('员工无离职权限返回 403', status == 403, f'status={status}')

    status, payload = call('GET', f'{USER}/api/hcm/employees', second['token'])
    check('跨租户员工档案隔离', status == 200
          and payload.get('data', {}).get('total') == 1
          and payload['data']['items'][0]['id'] == 'emp_second_001',
          f'status={status} data={payload.get("data")}')

    print('== 协同办公（OAC-01）主链 ==')
    oa_login = login('tenantadmin', seed_password('tenantadmin'))
    oa_tenant = switch_tenant(oa_login, 'tnt_demo')
    oa_token = oa_tenant['token']
    check('协同管理员含 oac 权限点',
          {'oac:read', 'oac:announcement:write', 'oac:document:write', 'oac:meeting:write',
           'oac:task:write', 'oac:archive:read', 'oac:archive:write', 'oac:archive:borrow',
           'oac:knowledge:read', 'oac:knowledge:write',
           'oac:knowledge:publish'}.issubset(set(oa_tenant.get('permissions') or [])),
          str(oa_tenant.get('permissions')))

    status, payload = call('GET', f'{USER}/api/oac/announcement-categories', oa_token)
    categories = payload.get('data', [])
    check('公告分类字典可用', status == 200 and len(categories) >= 3, f'status={status}')
    category_id = categories[0]['id']

    status, payload = call('POST', f'{USER}/api/oac/announcements', oa_token,
                           {'categoryId': category_id, 'title': '冒烟测试公告',
                            'summary': '协同办公契约联调', 'content': '第一段\n第二段'})
    announcement_id = payload.get('data', {}).get('id')
    check('新建公告为草稿', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/announcements/{announcement_id}/publish',
                           oa_token, {})
    check('发布公告', status == 200 and payload['data']['status'] == 'PUBLISHED'
          and payload['data']['publishedAt'], f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/announcements/{announcement_id}/read',
                           tenant_token)
    check('已读回执按人去重', status == 200 and payload['data']['readCount'] >= 1
          and payload['data']['alreadyRead'] is False, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/announcements/{announcement_id}/read',
                           tenant_token)
    check('重复阅读不新增回执', status == 200 and payload['data']['alreadyRead'] is True,
          f'status={status} body={payload}')

    status, payload = call('GET',
                           f'{USER}/api/oac/announcements/{announcement_id}/receipts', oa_token)
    check('回执明细可查', status == 200
          and any(item['userId'] == 'u_zhangsan' for item in payload.get('data', [])),
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/oac/document-folders', oa_token)
    folders = payload.get('data', [])
    check('文档目录可用', status == 200 and len(folders) >= 1, f'status={status}')
    folder_id = folders[0]['id']

    status, payload = call('POST', f'{USER}/api/oac/documents', oa_token,
                           {'folderId': folder_id, 'title': '冒烟测试文档',
                            'summary': '版本联调', 'visibility': 'DEPARTMENT',
                            'content': '第一版正文'})
    document_id = payload.get('data', {}).get('id')
    check('新建文档为 v1', status == 200 and payload['data']['currentVersion'] == 1
          and payload['data']['visibility'] == 'DEPARTMENT', f'status={status} body={payload}')

    status, payload = call('PUT', f'{USER}/api/oac/documents/{document_id}', oa_token,
                           {'content': '第二版正文', 'changeNote': '冒烟升版'})
    check('文档内容更新即升版', status == 200 and payload['data']['currentVersion'] == 2,
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/oac/documents/{document_id}/versions', oa_token)
    check('版本历史两条', status == 200 and len(payload.get('data', [])) == 2,
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/oac/meeting-rooms', oa_token)
    rooms = payload.get('data', [])
    check('会议室字典可用', status == 200 and len(rooms) >= 3, f'status={status}')
    room_id = rooms[0]['id']
    meeting_body = {'title': '冒烟测试会议', 'roomId': room_id,
                    'startTime': '2027-03-01T10:00:00', 'endTime': '2027-03-01T11:00:00',
                    'agenda': '议程一\n议程二',
                    'participants': [{'userId': 'u_zhangsan', 'userName': '张三'}]}
    status, payload = call('POST', f'{USER}/api/oac/meetings', oa_token, meeting_body)
    meeting_id = payload.get('data', {}).get('id')
    participants = payload.get('data', {}).get('participants', [])
    check('预约会议并生成参会人回执',
          status == 200 and payload['data']['status'] == 'BOOKED'
          and any(item['role'] == 'ORGANIZER' and item['attendanceStatus'] == 'ACCEPTED'
                  for item in participants)
          and any(item['attendanceStatus'] == 'INVITED' for item in participants),
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/meetings', oa_token, meeting_body)
    check('会议室时段冲突返回 409', status == 409, f'status={status} body={payload}')

    status, payload = call('PUT', f'{USER}/api/oac/meetings/{meeting_id}/minutes', oa_token,
                           {'content': '冒烟测试会议纪要'})
    check('会议纪要落库', status == 200 and payload['data']['content'] == '冒烟测试会议纪要',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/oac/tasks', oa_token)
    check('任务列表含状态计数', status == 200
          and 'TODO' in payload['data']['statusCounts']
          and 'IN_PROGRESS' in payload['data']['statusCounts'], f'status={status}')

    status, payload = call('POST', f'{USER}/api/oac/tasks', oa_token,
                           {'title': '冒烟测试任务', 'taskType': 'TEAM',
                            'assigneeId': 'u_zhangsan', 'assigneeName': '张三',
                            'priority': 'HIGH', 'dueDate': '2027-03-05'})
    task_id = payload.get('data', {}).get('id')
    check('新建任务为待处理', status == 200 and payload['data']['status'] == 'TODO',
          f'status={status} body={payload}')

    for target in ('IN_PROGRESS', 'REVIEW', 'DONE'):
        status, payload = call('PUT', f'{USER}/api/oac/tasks/{task_id}', oa_token,
                               {'status': target})
    check('任务状态流转 待处理→进行中→待验收→已完成',
          status == 200 and payload['data']['status'] == 'DONE'
          and payload['data']['completedAt'], f'status={status} body={payload}')

    status, payload = call('PUT', f'{USER}/api/oac/tasks/{task_id}', oa_token, {'status': 'TODO'})
    check('已完成不可回退返回 409', status == 409, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/tasks/{task_id}/comments', oa_token,
                           {'content': '冒烟测试评论'})
    check('任务评论落库', status == 200 and payload['data']['content'] == '冒烟测试评论',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/oac/announcements', second['token'])
    cross_ids = {item['id'] for item in payload.get('data', {}).get('items', [])}
    check('跨租户公告隔离', status == 200 and announcement_id not in cross_ids
          and 'ann_demo_001' not in cross_ids, f'status={status} ids={sorted(cross_ids)}')

    status, _ = call('POST', f'{USER}/api/oac/announcements', tenant_token,
                     {'title': '员工无公告发布权限', 'content': '仅校验 403'})
    check('员工无公告发布权限返回 403', status == 403, f'status={status}')

    print('== 档案与知识（OAC P1 收尾单元） ==')
    status, payload = call('GET', f'{USER}/api/oac/archive-meta/options', oa_token)
    check('档案元数据字典可用', status == 200
          and len(payload.get('data', {}).get('levels', [])) == 2, f'status={status}')

    archive_ts = int(time.time())
    status, payload = call('POST', f'{USER}/api/oac/archives', oa_token, {
        'categoryId': 'acat_demo_rd', 'archiveNo': f'AR-SMOKE-{archive_ts}',
        'title': '冒烟档案归档借阅归还', 'description': '冒烟闭环',
        'archiveLevel': 'DOCUMENT', 'securityLevel': 'INTERNAL', 'retentionYears': 5})
    archive_id = payload.get('data', {}).get('id')
    check('新建档案为待归档', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/archives/{archive_id}/archive', oa_token, {})
    check('档案归档并计算保管期', status == 200 and payload['data']['status'] == 'ARCHIVED'
          and payload['data']['retentionUntil'], f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/archive-borrows', oa_token,
                           {'recordId': archive_id, 'reason': '冒烟借阅'})
    borrow_id = payload.get('data', {}).get('id')
    check('档案借阅申请待审批', status == 200
          and payload['data']['status'] == 'PENDING', f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/archive-borrows/{borrow_id}/approve',
                           oa_token, {})
    check('档案借阅审批通过', status == 200
          and payload['data']['status'] == 'APPROVED', f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/oac/archive-borrows/{borrow_id}/return',
                           oa_token, {})
    check('档案归还闭环', status == 200 and payload['data']['status'] == 'RETURNED'
          and payload['data']['returnedAt'], f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/oac/archives/retention-reminders?withinDays=90',
                           oa_token)
    check('保管期到期提醒可用', status == 200 and len(payload.get('data', [])) >= 2,
          f'status={status} size={len(payload.get("data", []))}')

    status, payload = call('GET', f'{USER}/api/oac/archives/search?q='
                           + urllib.parse.quote('冒烟档案'), oa_token)
    check('档案检索命中', status == 200 and payload.get('data', {}).get('total', 0) >= 1,
          f'status={status} body={payload}')

    knowledge_ts = int(time.time())
    status, payload = call('POST', f'{USER}/api/oac/knowledge/articles', oa_token, {
        'spaceId': 'ksp_demo_company', 'categoryId': 'kcat_demo_guide',
        'title': f'冒烟知识文章{knowledge_ts}', 'summary': '冒烟文章版本与发布',
        'content': '第一版：冒烟正文', 'keywords': '冒烟,知识', 'visibility': 'PUBLIC'})
    article_id = payload.get('data', {}).get('id')
    check('知识文章新建为草稿', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')

    status, payload = call('PUT', f'{USER}/api/oac/knowledge/articles/{article_id}', oa_token,
                           {'content': '第二版：补充冒烟说明', 'changeNote': '冒烟升版'})
    check('知识文章升版', status == 200 and payload['data']['currentVersion'] == 2,
          f'status={status} body={payload}')

    call('POST', f'{USER}/api/oac/knowledge/articles/{article_id}/submit', oa_token, {})
    status, payload = call('POST', f'{USER}/api/oac/knowledge/articles/{article_id}/publish',
                           oa_token, {})
    check('知识文章发布', status == 200 and payload['data']['status'] == 'PUBLISHED'
          and payload['data']['publishedAt'], f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/oac/knowledge/articles/search?q='
                           + urllib.parse.quote(f'冒烟知识文章{knowledge_ts}'), oa_token)
    check('知识全文检索命中', status == 200
          and payload.get('data', {}).get('total', 0) >= 1, f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/workbench/apps', tenant_token)
    oac_apps = {item['appId']: item for item in payload.get('data', {}).get('items', [])}
    for app_id, entry in {'fl-oac-archive': '/apps/oac?tab=archive',
                          'fl-oac-knowledge': '/apps/oac?tab=knowledge',
                          'fl-oac-admin': '/apps/oac?tab=admin'}.items():
        app = oac_apps.get(app_id, {})
        status, launch = call('POST', f'{USER}/api/workbench/apps/{app_id}/launch',
                              tenant_token)
        check(f'{app_id} 入口可启动', app.get('availability') == 'READY'
              and app.get('entryPath') == entry and status == 200
              and launch.get('data', {}).get('entryPath') == entry,
              f'app={app} launch_status={status}')

    print('== 供应链三单元（真实 /api/scm/**） ==')
    scm_login = switch_tenant(login('tenantadmin', seed_password('tenantadmin')), 'tnt_demo')
    scm_token = scm_login['token']
    scm_permissions = set(scm_login.get('permissions', []))
    check('租户管理员具备供应链九个权限点',
          {'scm:supplier:read', 'scm:supplier:write', 'scm:supplier:approve',
           'scm:purchase:read', 'scm:purchase:write', 'scm:purchase:approve',
           'scm:inventory:read', 'scm:inventory:write', 'scm:inventory:adjust'}
          <= scm_permissions, str(sorted(scm_permissions)))

    suffix = int(time.time())
    supplier_name = f'冒烟供应商{suffix}'
    status, payload = call('POST', f'{USER}/api/scm/suppliers', scm_token, {
        'name': supplier_name,
        'level': 'GENERAL',
        'taxNo': f'91310000SMOKE{suffix}',
        'contactName': '冒烟联系人',
        'contactPhone': '13800000000',
        'contactEmail': 'smoke@example.com',
        'address': '上海市浦东新区',
        'bankName': '冒烟银行',
        'bankAccount': f'622200{suffix}',
        'paymentTerms': 'NET_30',
        'remark': '冒烟测试'
    })
    supplier_id = payload.get('data', {}).get('id')
    check('新建供应商为草稿并自动生成编码', status == 200
          and payload['data']['status'] == 'DRAFT'
          and payload['data']['code'].startswith('SUP-'), f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/scm/suppliers/{supplier_id}/submit',
                           scm_token, {})
    check('供应商提交准入审核', status == 200 and payload['data']['status'] == 'PENDING',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/scm/suppliers/{supplier_id}/approve',
                           scm_token, {'comment': '冒烟准入通过'})
    check('供应商准入通过', status == 200 and payload['data']['status'] == 'APPROVED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/scm/suppliers/{supplier_id}/evaluations',
                           scm_token, {'periodNo': '2027-Q1', 'deliveryScore': 92,
                                       'qualityScore': 96, 'priceScore': 88,
                                       'serviceScore': 94, 'remark': '冒烟评估'})
    check('供应商绩效评分按 30/30/20/20 计算并评级',
          status == 200 and payload['data']['totalScore'] == 92.8
          and payload['data']['grade'] == 'A_PLUS', f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/scm/suppliers/{supplier_id}/freeze',
                           scm_token, {'reason': '冒烟冻结'})
    check('供应商冻结', status == 200 and payload['data']['status'] == 'FROZEN',
          f'status={status}')
    status, payload = call('POST', f'{USER}/api/scm/suppliers/{supplier_id}/unfreeze',
                           scm_token, {})
    check('供应商解冻', status == 200 and payload['data']['status'] == 'APPROVED',
          f'status={status}')
    status, payload = call('POST', f'{USER}/api/scm/suppliers/{supplier_id}/blacklist',
                           scm_token, {'reason': '冒烟黑名单'})
    check('供应商加入黑名单', status == 200 and payload['data']['status'] == 'BLACKLISTED',
          f'status={status}')

    status, payload = call('GET', f'{USER}/api/scm/suppliers?status=APPROVED&page=1&size=20',
                           scm_token)
    approved_suppliers = payload.get('data', {}).get('items', [])
    check('供应商列表状态筛选返回合格在册', status == 200 and approved_suppliers,
          f'status={status} body={payload}')
    purchase_supplier = approved_suppliers[0]

    status, payload = call('GET', f'{USER}/api/scm/materials?status=ACTIVE', scm_token)
    materials = payload.get('data', [])
    check('物料主数据可用', status == 200 and materials, f'status={status}')
    material = next((item for item in materials if item.get('quantity', 0) > 0), materials[0])

    status, payload = call('GET', f'{USER}/api/scm/warehouses', scm_token)
    warehouses = payload.get('data', [])
    check('仓库与库位可用', status == 200 and len(warehouses) >= 2,
          f'status={status} body={payload}')
    warehouse = warehouses[0]
    target_warehouse = warehouses[1]

    def stock_qty(warehouse_id):
        status, body = call('GET',
                            f'{USER}/api/scm/stocks?materialId={material["id"]}'
                            f'&warehouseId={warehouse_id}&size=100', scm_token)
        rows = body.get('data', {}).get('items', [])
        return status, sum(float(row.get('quantity', 0)) for row in rows), rows

    status, qty_before, _ = stock_qty(warehouse['id'])
    check('查询库存数量', status == 200, f'status={status}')

    status, payload = call('GET', f'{USER}/api/scm/stocks?page=1&size=5', scm_token)
    data = payload.get('data') or {}
    check('库存分页（默认契约 page/size/total/pages）',
          status == 200 and isinstance(data.get('items'), list)
          and len(data.get('items', [])) <= 5 and data.get('page') == 1
          and data.get('size') == 5 and 'total' in data and 'pages' in data,
          f'status={status} body={payload}')
    status, payload = call('GET', f'{USER}/api/scm/stocks?size=101', scm_token)
    check('库存分页上限 400', status == 400, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/scm/requisitions', scm_token, {
        'title': f'冒烟请购{suffix}',
        'departmentName': '采购部',
        'applicant': 'tenantadmin',
        'requiredDate': '2026-12-31',
        'currency': 'CNY',
        'remark': '冒烟测试',
        'lines': [{
            'materialId': material['id'],
            'materialCode': material['sku'],
            'materialName': material['name'],
            'spec': material.get('spec'),
            'unit': material.get('unit'),
            'quantity': 5,
            'estimatedUnitPrice': material.get('avgCost') or 10
        }]
    })
    requisition_id = payload.get('data', {}).get('id')
    check('新建请购单为草稿', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')
    call('POST', f'{USER}/api/scm/requisitions/{requisition_id}/submit', scm_token, {})
    status, payload = call('POST', f'{USER}/api/scm/requisitions/{requisition_id}/approve',
                           scm_token, {})
    check('请购单提交并审批通过', status == 200 and payload['data']['status'] == 'APPROVED',
          f'status={status}')

    status, payload = call('POST', f'{USER}/api/scm/rfqs', scm_token, {
        'requisitionId': requisition_id,
        'title': f'冒烟询价{suffix}',
        'deadline': '2026-12-25',
        'buyer': 'tenantadmin',
        'remark': '冒烟询价'
    })
    rfq_id = payload.get('data', {}).get('id')
    check('由已审批请购单创建询价单', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/scm/requisitions/{requisition_id}', scm_token)
    requisition_lines = payload.get('data', {}).get('lines', [])
    status, payload = call('POST', f'{USER}/api/scm/rfqs/{rfq_id}/quotes', scm_token, {
        'supplierId': purchase_supplier['id'],
        'leadDays': 7,
        'validUntil': '2026-12-31',
        'remark': '冒烟报价',
        'lines': [{
            'materialId': line['materialId'],
            'materialCode': line['materialCode'],
            'materialName': line['materialName'],
            'unit': line['unit'],
            'quantity': line['quantity'],
            'unitPrice': 55.5
        } for line in requisition_lines]
    })
    quote_id = payload.get('data', {}).get('id')
    check('供应商报价落库', status == 200 and payload['data']['totalAmount'] == 277.5,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/scm/rfqs/{rfq_id}/award', scm_token,
                           {'quoteId': quote_id, 'remark': '冒烟定标：价格与交期最优'})
    order_id = payload.get('data', {}).get('id')
    check('询价比价定标生成采购订单', status == 200
          and payload['data']['status'] == 'DRAFT', f'status={status} body={payload}')

    call('POST', f'{USER}/api/scm/orders/{order_id}/submit', scm_token, {})
    status, payload = call('POST', f'{USER}/api/scm/orders/{order_id}/approve',
                           scm_token, {})
    check('采购订单审批通过', status == 200 and payload['data']['status'] == 'APPROVED',
          f'status={status}')

    status, payload = call('GET', f'{USER}/api/scm/orders/{order_id}', scm_token)
    order_line = payload['data']['lines'][0]
    status, payload = call('POST', f'{USER}/api/scm/orders/{order_id}/receipts',
                           scm_token, {
                               'type': 'RECEIPT',
                               'warehouseId': warehouse['id'],
                               'receiptDate': '2026-12-18',
                               'remark': '冒烟收货',
                               'lines': [{'orderLineId': order_line['id'], 'quantity': 5}]
                           })
    receipt_id = payload.get('data', {}).get('id')
    check('采购收货建单为草稿', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/scm/receipts/{receipt_id}/confirm',
                           scm_token, {})
    check('采购收货确认入库', status == 200 and payload['data']['status'] == 'CONFIRMED',
          f'status={status}')
    status, qty_after_receipt, _ = stock_qty(warehouse['id'])
    check('收货后库存数量增加 5', status == 200 and abs(qty_after_receipt - qty_before - 5) < 1e-6,
          f'before={qty_before} after={qty_after_receipt}')

    status, payload = call('GET', f'{USER}/api/scm/orders/{order_id}', scm_token)
    check('订单收货数量与状态回写', status == 200
          and payload['data']['status'] in ('RECEIVED', 'PARTIALLY_RECEIVED')
          and payload['data']['lines'][0]['receivedQuantity'] == 5,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/scm/orders/{order_id}/receipts',
                           scm_token, {
                               'type': 'RETURN',
                               'warehouseId': warehouse['id'],
                               'receiptDate': '2026-12-18',
                               'remark': '冒烟退货',
                               'lines': [{'orderLineId': order_line['id'], 'quantity': 2}]
                           })
    return_id = payload.get('data', {}).get('id')
    status, payload = call('POST', f'{USER}/api/scm/receipts/{return_id}/confirm',
                           scm_token, {})
    check('采购退货确认出库', status == 200 and payload['data']['status'] == 'CONFIRMED',
          f'status={status}')
    status, qty_after_return, _ = stock_qty(warehouse['id'])
    check('退货后库存数量净增加 3', status == 200 and abs(qty_after_return - qty_before - 3) < 1e-6,
          f'before={qty_before} after={qty_after_return}')

    status, payload = call('POST', f'{USER}/api/scm/stocks/issue', scm_token, {
        'materialId': material['id'], 'warehouseId': warehouse['id'],
        'quantity': 1, 'sourceType': 'MANUAL', 'sourceRef': f'MO-{suffix}',
        'remark': '冒烟出库'
    })
    status, qty_after_issue, _ = stock_qty(warehouse['id'])
    check('库存出库扣减 1', status == 200 and abs(qty_after_issue - qty_after_return + 1) < 1e-6,
          f'before={qty_after_return} after={qty_after_issue}')

    status, dest_before, _ = stock_qty(target_warehouse['id'])
    status, payload = call('POST', f'{USER}/api/scm/stocks/transfer', scm_token, {
        'materialId': material['id'], 'fromWarehouseId': warehouse['id'],
        'toWarehouseId': target_warehouse['id'], 'quantity': 1, 'remark': '冒烟调拨'
    })
    status, qty_after_transfer, _ = stock_qty(warehouse['id'])
    status2, dest_after, _ = stock_qty(target_warehouse['id'])
    check('库存调拨源仓减 1、目标仓加 1', status == 200 and status2 == 200
          and abs(qty_after_transfer - qty_after_issue + 1) < 1e-6
          and abs(dest_after - dest_before - 1) < 1e-6,
          f'source={qty_after_issue}->{qty_after_transfer} target={dest_before}->{dest_after}')

    status, payload = call('POST', f'{USER}/api/scm/stocktakes', scm_token, {
        'warehouseId': warehouse['id'], 'name': f'冒烟盘点{suffix}',
        'plannedDate': '2026-12-18', 'remark': '冒烟盘点'
    })
    stocktake_id = payload.get('data', {}).get('id')
    check('新建盘点单为草稿', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/scm/stocktakes/{stocktake_id}/start',
                           scm_token, {})
    check('盘点单开始盘点', status == 200 and payload['data']['status'] == 'COUNTING',
          f'status={status}')
    status, payload = call('GET', f'{USER}/api/scm/stocktakes/{stocktake_id}', scm_token)
    stocktake_line = payload['data']['lines'][0]
    counted = 0
    call('POST', f'{USER}/api/scm/stocktakes/{stocktake_id}/lines/{stocktake_line["id"]}/count',
         scm_token, {'countedQuantity': counted})
    status, payload = call('POST', f'{USER}/api/scm/stocktakes/{stocktake_id}/complete',
                           scm_token, {})
    check('盘点完成生成差异', status == 200 and payload['data']['status'] == 'COMPLETED'
          and payload['data']['lines'][0]['differenceQuantity'] == -stocktake_line['bookQuantity'],
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/scm/stocktakes/{stocktake_id}/adjust',
                           scm_token, {})
    check('盘点差异调整完成', status == 200 and payload['data']['status'] == 'ADJUSTED',
          f'status={status}')
    status, qty_after_adjust, _ = stock_qty(warehouse['id'])
    check('盘点差异调整后库存与实盘一致（实盘 0 允许落库）',
          status == 200 and qty_after_adjust == 0,
          f'before={qty_after_transfer} after={qty_after_adjust}')

    status, payload = call('GET', f'{USER}/api/scm/alerts', scm_token)
    alerts = payload.get('data', [])
    check('安全库存预警返回物料与缺口口径', status == 200
          and any(item.get('quantity') is not None and item.get('safetyStock') is not None
                  for item in alerts), f'status={status} alerts={alerts[:2]}')

    status, payload = call('GET',
                           f'{USER}/api/scm/stock-movements?materialId={material["id"]}&limit=50',
                           scm_token)
    movement_types = {item['movementType'] for item in payload.get('data', [])}
    check('库存流水覆盖收货/退货/出库/调拨/盘点',
          status == 200 and {'RECEIPT', 'RETURN', 'ISSUE', 'TRANSFER_OUT', 'STOCKTAKE_LOSS'}
          <= movement_types, f'status={status} types={sorted(movement_types)}')

    status, payload = call('GET', f'{USER}/api/scm/suppliers/{supplier_id}/evaluations',
                           scm_token)
    check('供应商评估记录可追溯', status == 200 and len(payload.get('data', [])) >= 1,
          f'status={status}')

    print('== 项目三单元（真实 /api/pm/**） ==')
    pm_login = switch_tenant(login('tenantadmin', seed_password('tenantadmin')), 'tnt_demo')
    pm_token = pm_login['token']
    pm_permissions = set(pm_login.get('permissions', []))
    check('租户管理员具备项目九个权限点',
          {'pm:project:read', 'pm:project:write', 'pm:project:approve', 'pm:task:write',
           'pm:timesheet:read', 'pm:timesheet:write', 'pm:timesheet:approve',
           'pm:cost:write', 'pm:revenue:write'} <= pm_permissions,
          str(sorted(pm_permissions)))

    project_suffix = int(time.time())
    status, payload = call('POST', f'{USER}/api/pm/projects', pm_token, {
        'name': f'冒烟交付项目{project_suffix}',
        'projectType': 'CUSTOMER',
        'customerId': 'acc_demo_001',
        'customerName': '华东智造集团有限公司',
        'managerId': 'u_demo_pm',
        'managerName': '王项目经理',
        'department': '研发交付部',
        'priority': 'HIGH',
        'plannedStart': '2027-05-01',
        'plannedEnd': '2027-12-31',
        'contractAmount': 500000,
        'budgetAmount': 350000,
        'defaultHourlyRate': 200,
        'revenueMethod': 'MILESTONE',
        'description': '冒烟测试项目'
    })
    project_id = payload.get('data', {}).get('id')
    check('新建项目为草稿并自动生成编号', status == 200
          and payload['data']['status'] == 'DRAFT'
          and payload['data']['projectNo'].startswith('PRJ-'),
          f'status={status} body={payload}')

    status, payload = call('PUT', f'{USER}/api/pm/projects/{project_id}/charter', pm_token,
                           {'background': '现状系统割裂', 'objectives': '统一项目平台',
                            'scope': '一期交付', 'deliverables': '平台一套',
                            'successCriteria': '验收通过', 'assumptions': '网络就绪',
                            'constraints': '预算 35 万', 'status': 'CONFIRMED'})
    check('项目章程确认', status == 200 and payload['data']['status'] == 'CONFIRMED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/submit', pm_token)
    check('项目提交立项审批', status == 200 and payload['data']['status'] == 'PENDING',
          f'status={status}')
    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/approve', pm_token,
                           {'comment': '冒烟立项通过'})
    check('项目立项审批通过', status == 200 and payload['data']['status'] == 'APPROVED',
          f'status={status} body={payload}')
    status, _ = call('POST', f'{USER}/api/pm/projects/{project_id}/approve', pm_token, {})
    check('重复立项审批返回 409', status == 409, f'status={status}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/wbs', pm_token,
                           {'code': '1', 'name': '实施阶段', 'weight': 1})
    wbs_id = payload.get('data', {}).get('id')
    check('WBS 根节点层级为 1', status == 200 and payload['data']['level'] == 1,
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/wbs', pm_token,
                           {'code': '1.1', 'name': '现状调研', 'parentId': wbs_id, 'weight': 0.4})
    check('WBS 子节点层级为 2', status == 200 and payload['data']['level'] == 2,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/tasks', pm_token, {
        'wbsId': wbs_id, 'name': '冒烟实施任务', 'assigneeId': 'u_demo_dev',
        'assigneeName': '陈开发', 'priority': 'HIGH', 'plannedStart': '2027-05-02',
        'plannedEnd': '2027-06-30', 'estimatedHours': 20, 'description': '冒烟任务'})
    task_id = payload.get('data', {}).get('id')
    check('新建任务为待开始', status == 200 and payload['data']['status'] == 'TODO',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/pm/tasks/{task_id}/status', pm_token,
                           {'status': 'IN_PROGRESS', 'progress': 40})
    check('任务进入进行中并更新进度', status == 200
          and payload['data']['status'] == 'IN_PROGRESS' and payload['data']['progress'] == 40,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/milestones', pm_token,
                           {'name': '冒烟上线里程碑', 'plannedDate': '2027-06-30',
                            'weight': 1, 'revenueAmount': 120000, 'description': '冒烟里程碑'})
    milestone_id = payload.get('data', {}).get('id')
    check('新建里程碑为计划中', status == 200 and payload['data']['status'] == 'PLANNED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/dependencies', pm_token, {
        'predecessorType': 'TASK', 'predecessorId': task_id,
        'successorType': 'MILESTONE', 'successorId': milestone_id,
        'dependencyType': 'FS', 'lagDays': 0})
    check('新增任务到里程碑依赖', status == 200
          and payload['data']['predecessorName'] == '冒烟实施任务', f'status={status}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/baselines', pm_token,
                           {'name': '冒烟基线', 'baselineDate': '2027-05-01'})
    baseline_id = payload.get('data', {}).get('id')
    check('生成计划基线', status == 200
          and float(payload['data']['totalHours']) == 20
          and float(payload['data']['totalCost']) == 4000,
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/pm/baselines/{baseline_id}/approve', pm_token, {})
    check('批准计划基线', status == 200 and payload['data']['status'] == 'APPROVED',
          f'status={status}')

    status, payload = call('POST', f'{USER}/api/pm/timesheets', pm_token, {
        'projectId': project_id, 'userId': 'u_demo_dev', 'userName': '陈开发',
        'weekStart': '2027-05-03', 'remark': '冒烟工时',
        'entries': [{'taskId': task_id, 'workDate': '2027-05-04', 'hours': 8,
                     'workContent': '冒烟工时填报', 'billable': True}]})
    timesheet_id = payload.get('data', {}).get('id')
    check('工时填报按项目费率计算人工成本', status == 200
          and float(payload['data']['laborCost']) == 1600
          and payload['data']['status'] == 'DRAFT', f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/pm/timesheets/{timesheet_id}/submit', pm_token)
    check('工时提交审批', status == 200 and payload['data']['status'] == 'SUBMITTED',
          f'status={status}')
    status, payload = call('POST', f'{USER}/api/pm/timesheets/{timesheet_id}/approve', pm_token,
                           {'comment': '冒烟工时通过'})
    check('工时审批通过并归集人工成本', status == 200
          and payload['data']['status'] == 'APPROVED'
          and float(payload['data']['laborCost']) == 1600,
          f'status={status} body={payload}')
    status, _ = call('POST', f'{USER}/api/pm/timesheets/{timesheet_id}/approve', pm_token, {})
    check('重复工时审批返回 409', status == 409, f'status={status}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/costs', pm_token, {
        'costType': 'PURCHASE', 'amount': 3000, 'incurredOn': '2027-05-10',
        'vendor': '冒烟供应商', 'description': '冒烟采购成本'})
    check('录入采购成本', status == 200 and float(payload['data']['amount']) == 3000,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/milestones/'
                                   f'{milestone_id}/reach', pm_token,
                           {'actualDate': '2027-06-28'})
    check('里程碑达成', status == 200 and payload['data']['status'] == 'REACHED',
          f'status={status} body={payload}')
    status, payload = call('GET', f'{USER}/api/pm/projects/{project_id}/revenues', pm_token)
    revenues = payload.get('data', [])
    check('里程碑达成自动确认收入', status == 200 and len(revenues) == 1
          and float(revenues[0]['amount']) == 120000, f'status={status} revenues={revenues}')

    status, payload = call('POST', f'{USER}/api/pm/projects/{project_id}/invoice-plans',
                           pm_token, {'milestoneId': milestone_id, 'name': '冒烟上线款',
                                      'amount': 120000, 'planDate': '2027-07-15'})
    plan_id = payload.get('data', {}).get('id')
    check('新增开票计划', status == 200 and payload['data']['status'] == 'PLANNED',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/pm/invoice-plans/{plan_id}/issue', pm_token,
                           {'invoiceNo': f'INV-SMOKE-{project_suffix}'})
    check('开票计划开票', status == 200 and payload['data']['status'] == 'INVOICED',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/pm/projects/{project_id}/profit-loss', pm_token)
    loss = payload.get('data', {})
    check('项目损益：收入 − 人工 − 采购 = 毛利', status == 200
          and float(loss.get('recognizedRevenue') or 0) == 120000
          and float(loss.get('laborCost') or 0) == 1600
          and float(loss.get('purchaseCost') or 0) == 3000
          and float(loss.get('totalCost') or 0) == 4600
          and float(loss.get('grossProfit') or 0) == 115400
          and float(loss.get('grossMargin') or 0) == 0.9617
          and float(loss.get('invoicedAmount') or 0) == 120000,
          f'status={status} loss={loss}')

    pm_second = switch_tenant(login('tenantadmin2', seed_password('tenantadmin2')), 'tnt_second')
    status, payload = call('GET', f'{USER}/api/pm/projects', pm_second['token'])
    project_ids = {item['id'] for item in payload.get('data', {}).get('items', [])}
    check('跨租户项目隔离', status == 200 and project_id not in project_ids,
          f'status={status} ids={sorted(project_ids)}')

    print('== 制造域：BOM → 工艺 → MPS → MRP → 排程 → 工单下达 ==')
    mom_login = switch_tenant(login('tenantadmin', seed_password('tenantadmin')), 'tnt_demo')
    mom_token = mom_login['token']
    check('租户管理员具备制造十五个权限点',
          {'mom:bom:read', 'mom:bom:write', 'mom:bom:release',
           'mom:plan:read', 'mom:plan:write', 'mom:plan:run',
           'mom:execution:read', 'mom:execution:write', 'mom:execution:report',
           'mom:quality:read', 'mom:quality:write', 'mom:quality:inspect',
           'mom:equipment:read', 'mom:equipment:write', 'mom:equipment:maintain'}
          <= set(mom_login['permissions']),
          str(sorted(p for p in mom_login['permissions'] if p.startswith('mom'))))

    status, payload = call('GET', f'{USER}/api/mom/boms?status=RELEASED', mom_token)
    released_boms = payload.get('data', [])
    check('已发布 BOM 可用', status == 200 and len(released_boms) >= 2,
          f'status={status} boms={len(released_boms)}')

    status, payload = call('GET', f'{USER}/api/mom/boms/bom_demo_fg_v1/tree?maxLevel=3',
                           mom_token)
    tree = payload.get('data', {})
    first_level = (tree.get('children') or [{}])[0]
    check('多级 BOM 展开到第二层', status == 200 and first_level.get('children'),
          f'status={status} tree={tree}')

    status, payload = call('GET', f'{USER}/api/mom/routings?status=RELEASED', mom_token)
    check('已发布工艺路线可用', status == 200 and payload.get('data'),
          f'status={status}')

    status, payload = call('POST', f'{USER}/api/mom/routings', mom_token, {
        'materialId': 'mat_demo_sf',
        'plantId': 'plant_demo_001',
        'effectiveFrom': '2026-01-01',
        'description': '冒烟工艺路线',
        'operations': [
            {'seqNo': 10, 'operationCode': 'OP10', 'name': '贴片',
             'workCenterId': 'wc_demo_cut', 'setupMinutes': 20, 'runMinutesPerUnit': 0.9,
             'queueMinutes': 0,
             'parameters': [{'key': 'SOLDER_TEMP', 'value': '250', 'unit': '℃'}]},
            {'seqNo': 20, 'operationCode': 'OP20', 'name': '组装',
             'workCenterId': 'wc_demo_assy', 'setupMinutes': 10, 'runMinutesPerUnit': 2.6,
             'queueMinutes': 0}
        ]
    })
    routing_id = payload.get('data', {}).get('id')
    check('新建工艺路线含工序参数', status == 200
          and len(payload['data'].get('operations', [])) == 2
          and payload['data']['operations'][0]['parameters'][0]['key'] == 'SOLDER_TEMP',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/mom/routings/{routing_id}/release',
                           mom_token)
    check('工艺路线发布', status == 200 and payload['data']['status'] == 'RELEASED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/mps', mom_token, {
        'name': f'冒烟主生产计划{suffix}',
        'plantId': 'plant_demo_001',
        'period': '2026-12',
        'remark': '冒烟测试',
        'lines': [{'materialId': 'mat_demo_fg', 'demandDate': '2026-12-28',
                   'quantity': 30, 'priority': 1}]
    })
    mps_id = payload.get('data', {}).get('id')
    check('主生产计划新建为草稿', status == 200 and payload['data']['status'] == 'DRAFT',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/mom/mps/{mps_id}/release', mom_token)
    check('主生产计划发布', status == 200 and payload['data']['status'] == 'RELEASED',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/mrp/runs', mom_token, {'mpsId': mps_id})
    run = payload.get('data', {})
    run_id = (run.get('run') or {}).get('id')
    check('MRP 逐层展开生成需求与计划订单', status == 200
          and run.get('demands') and run.get('plannedOrders')
          and any(item.get('level', 0) >= 2 for item in run.get('demands', [])),
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/capacity/loads', mom_token,
                           {'runId': run_id})
    loads = payload.get('data', [])
    check('产能负荷不超可用工时', status == 200 and loads
          and all(float(item['requiredMinutes']) <= float(item['availableMinutes'])
                  and float(item['loadRate']) <= 100 for item in loads),
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/schedules', mom_token,
                           {'runId': run_id, 'priorityRule': 'DUE_DATE',
                            'startDate': '2026-12-21', 'horizonDays': 30})
    schedule = payload.get('data', {})
    check('APS 排程输出工序级计划', status == 200 and schedule.get('operationCount', 0) > 0
          and schedule.get('scheduleNo'), f'status={status} body={payload}')

    make_order = next((item for item in run.get('plannedOrders', [])
                       if item.get('orderType') == 'MAKE'), None)
    check('MRP 生成自制计划订单', make_order is not None, str(run.get('plannedOrders')))
    status, payload = call('POST', f'{USER}/api/mom/production-orders', mom_token,
                           {'plannedOrderId': make_order['id'], 'remark': '冒烟工单'})
    work_order = payload.get('data', {})
    work_order_id = work_order.get('id')
    check('计划订单转工单并展开组件', status == 200
          and work_order['status'] == 'DRAFT' and len(work_order.get('lines', [])) >= 2,
          f'status={status} body={payload}')
    status, payload = call('POST',
                           f'{USER}/api/mom/production-orders/{work_order_id}/release',
                           mom_token)
    check('工单下达为已下达', status == 200 and payload['data']['status'] == 'RELEASED'
          and payload['data']['statusLabel'] == '已下达', f'status={status} body={payload}')

    print('== 车间执行：派工 → 报工 → 不良 → NCR → 8D ==')
    status, payload = call('GET',
                           f'{USER}/api/mom/routings?materialId={work_order["materialId"]}'
                           '&status=RELEASED', mom_token)
    routing = next(iter(payload.get('data') or []), None)
    status, payload = call('GET', f'{USER}/api/mom/routings/{routing["id"]}', mom_token)
    operation = (payload.get('data', {}).get('operations') or [{}])[0]
    status, payload = call('GET',
                           f'{USER}/api/mom/workstations?workCenterId='
                           f'{operation.get("workCenterId")}', mom_token)
    station = next(iter(payload.get('data') or []), None)
    status, payload = call('POST', f'{USER}/api/mom/dispatches', mom_token, {
        'orderId': work_order_id,
        'operationSeq': operation.get('seqNo'),
        'workstationId': station.get('id'),
        'teamId': station.get('teamId'),
        'plannedQty': work_order.get('quantity'),
        'remark': '冒烟派工'
    })
    dispatch = payload.get('data', {})
    check('派工到工位与班组', status == 200 and dispatch.get('status') == 'DISPATCHED'
          and dispatch.get('workstationCode') and dispatch.get('teamCode'),
          f'status={status} body={payload}')
    status, payload = call('POST',
                           f'{USER}/api/mom/dispatches/{dispatch.get("id")}/start', mom_token)
    check('派工开工', status == 200 and payload['data']['status'] == 'IN_PROGRESS',
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/production-reports', mom_token, {
        'dispatchId': dispatch.get('id'), 'goodQty': 8, 'defectQty': 2, 'laborMinutes': 120,
        'batchNo': f'SMOKE-BATCH-{suffix}', 'shift': 'A', 'defectReason': '冒烟不良'
    })
    check('工序报工良品/不良/工时', status == 200
          and float(payload['data']['goodQty']) == 8
          and float(payload['data']['defectQty']) == 2
          and float(payload['data']['laborMinutes']) == 120, f'status={status} body={payload}')
    status, payload = call('GET', f'{USER}/api/mom/wip?orderId={work_order_id}', mom_token)
    check('在制 WIP 汇总', status == 200 and payload.get('data')
          and float(payload['data'][0]['wipQty']) == 8, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/barcodes', mom_token, {
        'barcodeType': 'BATCH', 'orderId': work_order_id, 'batchNo': f'SMOKE-BATCH-{suffix}',
        'quantity': 10})
    check('批次条码生成', status == 200 and payload['data']['barcodeType'] == 'BATCH',
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/mom/execution/dashboard?plantId=plant_demo_001',
                           mom_token)
    dashboard = payload.get('data', {})
    check('生产看板计划与实际达成率', status == 200 and dashboard.get('items')
          and dashboard.get('achievementRate') is not None
          and dashboard.get('plannedQty', 0) > 0, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/inspections', mom_token, {
        'inspectionType': 'IPQC', 'orderId': work_order_id,
        'materialId': work_order['materialId'], 'batchNo': f'SMOKE-BATCH-{suffix}',
        'lotQty': 20, 'sampleQty': 5, 'inspector': 'smoke_qc',
        'items': [
            {'itemName': '外观', 'itemType': 'VISUAL', 'standardValue': '无毛刺',
             'measuredValue': '2 件毛刺', 'sampleQty': 5, 'defectQty': 2},
            {'itemName': '尺寸', 'itemType': 'MEASURE', 'standardValue': '合格',
             'measuredValue': '合格', 'sampleQty': 5, 'defectQty': 0}
        ]
    })
    inspection = payload.get('data', {})
    check('IPQC 检验判定不合格', status == 200 and inspection.get('result') == 'FAIL'
          and inspection.get('defectQty') == 2, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/ncrs', mom_token, {
        'inspectionId': inspection.get('id'), 'defectQty': 2, 'defectType': 'PROCESS',
        'defectDesc': '冒烟下料毛刺不良', 'severity': 'MAJOR', 'owner': 'smoke_qc'
    })
    ncr = payload.get('data', {})
    check('NCR 由不合格检验单生成', status == 200 and ncr.get('status') == 'OPEN'
          and ncr.get('inspectionNo') == inspection.get('inspectionNo'),
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/mom/ncrs/{ncr.get("id")}/dispose', mom_token,
                           {'disposition': 'REWORK', 'comment': '返工去毛刺'})
    check('NCR 处置', status == 200 and payload['data']['status'] == 'DISPOSED',
          f'status={status} body={payload}')
    status, payload = call('POST', f'{USER}/api/mom/8d-reports', mom_token, {
        'ncrId': ncr.get('id'), 'title': '冒烟毛刺 8D', 'teamLeader': 'smoke_qc',
        'teamMembers': '质量/工艺/生产', 'd1': '成立小组', 'd2': '问题描述', 'd3': '临时措施'
    })
    check('8D 报告创建', status == 200 and payload['data']['status'] == 'IN_PROGRESS',
          f'status={status} body={payload}')
    status, payload = call('GET',
                           f'{USER}/api/mom/traceability?batchNo=SMOKE-BATCH-{suffix}',
                           mom_token)
    check('批次追溯串联报工与检验', status == 200
          and [item['eventType'] for item in payload.get('data', [])] == ['生产', '检验'],
          f'status={status} body={payload}')

    print('== 设备与 TPM：点检 → 保养 → 停机 → OEE ==')
    status, payload = call('GET', f'{USER}/api/mom/equipment', mom_token)
    equipment = next((item for item in payload.get('data', [])
                      if item.get('equipmentNo') == 'EQ-CUT-01'), None)
    check('设备台账关联 EAM 资产 id', status == 200
          and equipment and equipment.get('eamAssetId') == 'ast_demo_008',
          f'status={status} body={payload}')

    for plan_type, label in (('CHECK', '点检'), ('MAINTENANCE', '保养')):
        status, payload = call('POST', f'{USER}/api/mom/equipment-check-plans', mom_token, {
            'equipmentId': equipment['id'], 'planType': plan_type,
            'name': f'冒烟{label}计划{suffix}', 'cycleDays': 7, 'standardMinutes': 20,
            'items': '温度;振动;润滑', 'nextDueDate': '2026-12-20',
            'assignee': 'smoke_maint'
        })
        plan = payload.get('data', {})
        check(f'{label}计划创建', status == 200 and plan.get('planType') == label,
              f'status={status} body={payload}')
        status, payload = call('POST', f'{USER}/api/mom/equipment-check-tasks', mom_token,
                               {'planId': plan.get('id'), 'plannedDate': '2026-12-18',
                                'executor': 'smoke_maint'})
        task = payload.get('data', {})
        check(f'{label}任务生成', status == 200 and task.get('status') == 'PENDING',
              f'status={status} body={payload}')
        status, payload = call('POST',
                               f'{USER}/api/mom/equipment-check-tasks/{task.get("id")}/execute',
                               mom_token, {'result': 'OK', 'consumedMinutes': 20})
        check(f'{label}任务执行', status == 200 and payload['data']['status'] == 'DONE'
              and payload['data']['resultLabel'] == '正常', f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/maintenance-orders', mom_token, {
        'equipmentId': equipment['id'], 'maintenanceType': 'REPAIR', 'priority': 'HIGH',
        'faultDesc': '冒烟主轴异响', 'assignedTo': 'smoke_maint'
    })
    maintenance = payload.get('data', {})
    check('维修工单创建', status == 200 and maintenance.get('status') == 'OPEN',
          f'status={status} body={payload}')
    status, payload = call('POST',
                           f'{USER}/api/mom/maintenance-orders/{maintenance.get("id")}/start',
                           mom_token)
    check('维修开工', status == 200 and payload['data']['status'] == 'IN_PROGRESS',
          f'status={status} body={payload}')
    status, payload = call('POST',
                           f'{USER}/api/mom/maintenance-orders/{maintenance.get("id")}/complete',
                           mom_token, {'downtimeMinutes': 60, 'remark': '冒烟维修完成'})
    check('维修完工记录停机分钟', status == 200
          and payload['data']['status'] == 'COMPLETED'
          and float(payload['data']['downtimeMinutes']) == 60, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/equipment-downtimes', mom_token, {
        'equipmentId': equipment['id'], 'downtimeType': 'UNPLANNED', 'reasonCode': 'SMOKE',
        'reason': '冒烟停机', 'startAt': '2026-12-18T08:00:00Z', 'endAt': '2026-12-18T09:00:00Z'
    })
    check('停机记录时长为 60 分钟', status == 200 and float(payload['data']['minutes']) == 60,
          f'status={status} body={payload}')
    status, payload = call('GET', f'{USER}/api/mom/equipment/oee?equipmentId={equipment["id"]}'
                           '&from=2026-12-18&to=2026-12-18', mom_token)
    oee = payload.get('data', {})
    check('OEE 可用率/性能/质量输出', status == 200
          and float(oee.get('plannedMinutes', 0)) == 480
          and 0 <= float(oee.get('availability', -1)) <= 100
          and 0 <= float(oee.get('oee', -1)) <= 100, f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/mom/iot/readings', mom_token, {
        'equipmentId': equipment['id'], 'metric': 'SPINDLE_TEMP', 'value': 66.8,
        'unit': '℃', 'quality': 'GOOD', 'source': 'smoke-gateway'
    })
    check('IoT 采集数据接入', status == 200 and payload['data']['metric'] == 'SPINDLE_TEMP',
          f'status={status} body={payload}')

    mom_second = switch_tenant(login('tenantadmin2', seed_password('tenantadmin2')), 'tnt_second')
    status, payload = call('GET', f'{USER}/api/mom/boms', mom_second['token'])
    second_bom_ids = {item['id'] for item in payload.get('data', [])}
    check('跨租户 BOM 隔离', status == 200 and 'bom_demo_fg_v1' not in second_bom_ids,
          f'status={status} ids={sorted(second_bom_ids)}')

    print('== P0 应用中心八单元 ==')
    status, payload = call('GET', f'{USER}/api/workbench/apps', tenant_token)
    apps = {item['appId']: item for item in payload.get('data', {}).get('items', [])}
    p0_units = {
        'fl-exp': '费用报销',
        'fl-hcm': '组织人事',
        'fl-hcm-att': '考勤与排班',
        'fl-fin': '财务会计',
        'fl-asset': '固定资产',
        'fl-ctr': '合同全生命周期',
        'fl-pay': '薪酬与个税',
        'fl-oa': '协同办公'
    }
    missing = [app_id for app_id in p0_units if app_id not in apps]
    check('P0 八个单元均在应用清单中', status == 200 and not missing,
          f'status={status} missing={missing}')
    for app_id, label in p0_units.items():
        app = apps.get(app_id, {})
        status, payload = call('POST', f'{USER}/api/workbench/apps/{app_id}/launch',
                               tenant_token)
        check(f'{label} 可启动（非占位）', app.get('availability') == 'READY'
              and app.get('entryPath')
              and status == 200 and payload.get('data', {}).get('entryPath'),
              f'app={app} launch_status={status}')

    print('== 数据域三单元 ==')
    bi_units = {
        'fl-bi': ('经营分析驾驶舱', '/apps/bi?tab=dashboard'),
        'fl-bi-analysis': ('自助分析与报表', '/apps/bi?tab=analysis'),
        'fl-bi-metric': ('指标与数据资产', '/apps/bi?tab=metric')
    }
    for app_id, (label, path) in bi_units.items():
        app = apps.get(app_id, {})
        status, payload = call('POST', f'{USER}/api/workbench/apps/{app_id}/launch',
                               tenant_token)
        check(f'{label} 可启动', app.get('availability') == 'READY'
              and app.get('entryPath') == path and status == 200
              and payload.get('data', {}).get('entryPath') == path,
              f'app={app} launch_status={status}')

    print('== 制造域五单元 ==')
    mom_units = {
        'fl-mom-bom': ('工艺与 BOM', '/apps/mom?tab=bom'),
        'fl-mom-planning': ('生产计划与排程', '/apps/mom?tab=planning'),
        'fl-mom-execution': ('生产执行', '/apps/mom?tab=execution'),
        'fl-mom-quality': ('质量管理', '/apps/mom?tab=quality'),
        'fl-mom-equipment': ('设备与 TPM', '/apps/mom?tab=equipment')
    }
    for app_id, (label, path) in mom_units.items():
        app = apps.get(app_id, {})
        status, payload = call('POST', f'{USER}/api/workbench/apps/{app_id}/launch',
                               tenant_token)
        check(f'{label} 可启动', app.get('availability') == 'READY'
              and app.get('entryPath') == path and status == 200
              and payload.get('data', {}).get('entryPath') == path,
              f'app={app} launch_status={status}')

    status, payload = call('GET', f'{USER}/api/bi/datasets?keyword='
                           + urllib.parse.quote('订单'), manager_token)
    datasets = payload.get('data', [])
    check('数据域数据集可读', status == 200 and datasets
          and datasets[0].get('code') == 'ds_order_revenue', f'status={status}')

    status, payload = call('POST', f'{USER}/api/bi/datasets/ds_order_revenue/query',
                           manager_token, {
                               'dimensions': ['region'],
                               'measures': [{'field': 'revenue_amount',
                                             'aggregation': 'SUM', 'alias': 'revenue_sum'}],
                               'filters': [], 'sorts': [], 'limit': 100})
    rows = payload.get('data', {}).get('rows', [])
    check('查询构建聚合可用', status == 200 and rows
          and float(payload['data']['totals']['revenue_sum']) > 0, f'status={status}')

    status, payload = call('GET', f'{USER}/api/bi/dashboards', manager_token)
    boards = payload.get('data', [])
    cockpit = next((item for item in boards if item.get('code') == 'cockpit_main'), {})
    dashboard_id = cockpit.get('id') or 'dsh_cockpit_tnt_demo'
    status, payload = call('POST', f'{USER}/api/bi/dashboards/{dashboard_id}/refresh',
                           manager_token, {})
    widgets = payload.get('data', {}).get('widgets', [])
    kpi_values = [float(item.get('value') or 0) for item in widgets
                  if item.get('type') == 'KPI' and item.get('value') is not None]
    check('驾驶舱刷新（聚合下推，KPI 有值）',
          status == 200 and len(widgets) >= 4 and kpi_values and all(value > 0 for value in kpi_values),
          f'status={status} widgets={len(widgets)} kpi={kpi_values} body={payload}')

    print('== 智能域四单元（真实 /api/ai/**） ==')
    ai_units = {
        'fl-ai': ('智能预测', '/apps/ai?tab=forecast'),
        'fl-ai-risk': ('风险预警', '/apps/ai?tab=risk'),
        'fl-ai-audit': ('智能审单', '/apps/ai?tab=audit'),
        'fl-ai-assistant': ('智能问答', '/apps/ai?tab=assistant')
    }
    for app_id, (label, path) in ai_units.items():
        app = apps.get(app_id, {})
        status, payload = call('POST', f'{USER}/api/workbench/apps/{app_id}/launch',
                               tenant_token)
        check(f'{label} 可启动', app.get('availability') == 'READY'
              and app.get('entryPath') == path and status == 200
              and payload.get('data', {}).get('entryPath') == path,
              f'app={app} launch_status={status}')

    status, payload = call('GET', f'{USER}/api/ai/forecast/models?targetType=SALES',
                           manager_token)
    models = payload.get('data', [])
    check('预测模型配置 2 个基线', status == 200 and len(models) == 2
          and {m['code'] for m in models} == {'fcst_sales_ma', 'fcst_sales_lr'},
          f'status={status} models={models}')

    status, payload = call('POST', f'{USER}/api/ai/forecast/runs', manager_token, {
        'targetType': 'SALES', 'subjectType': 'REGION', 'subjectId': 'rg_east',
        'modelCode': 'fcst_sales_lr', 'horizon': 3
    })
    forecast_run = payload.get('data', {}).get('run', {})
    forecast_points = payload.get('data', {}).get('points', [])
    forecast_backtest = payload.get('data', {}).get('backtest', [])
    check('销售预测执行与置信区间', status == 200
          and forecast_run.get('status') == 'SUCCEEDED'
          and len(forecast_points) == 3
          and len(forecast_backtest) == 3
          and forecast_points[0].get('lowerBound') < forecast_points[0].get('forecastValue')
          < forecast_points[0].get('upperBound'),
          f'status={status} body={payload}')

    status, payload = call(
        'GET', f'{USER}/api/ai/forecast/runs/{forecast_run.get("id")}/accuracy',
        manager_token)
    accuracy = payload.get('data', {})
    check('回测准确率（MAPE / 偏差率 / 准确率）', status == 200
          and accuracy.get('mape') is not None
          and accuracy.get('accuracyRate') == round(100 - accuracy.get('mape'), 4)
          and len(accuracy.get('samples', [])) == 3,
          f'status={status} body={payload}')

    status, payload = call(
        'POST', f'{USER}/api/ai/forecast/runs/{forecast_run.get("id")}/rerun',
        manager_token)
    rerun = payload.get('data', {}).get('run', {})
    check('手动重算生成新批次', status == 200 and rerun.get('triggeredBy') == 'RERUN'
          and rerun.get('sourceRunId') == forecast_run.get('id'),
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/ai/risk/churn', manager_token)
    churn = payload.get('data', [])
    levels = {item.get('level') for item in churn}
    check('客户流失分层与特征贡献', status == 200 and len(churn) == 4
          and {'HIGH', 'MEDIUM', 'LOW'} <= levels
          and all(item.get('features') for item in churn),
          f'status={status} churn={churn}')

    status, payload = call('POST', f'{USER}/api/ai/risk/churn/evaluate', manager_token, {})
    evaluation = payload.get('data', {})
    check('流失评分重算与分层统计', status == 200 and evaluation.get('total') == 4
          and evaluation.get('high', 0) >= 1,
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/ai/risk/anomalies', manager_token)
    anomalies = payload.get('data', [])
    check('经营异常离群点', status == 200 and len(anomalies) == 4
          and any(item.get('severity') == 'HIGH' for item in anomalies)
          and any(item.get('deviationRate', 0) > 0 for item in anomalies),
          f'status={status} anomalies={anomalies}')

    status, payload = call('POST', f'{USER}/api/ai/risk/anomalies/detect', manager_token,
                           {'seriesType': 'REVENUE'})
    detection = payload.get('data', {})
    check('异常检测按序列重算', status == 200 and detection.get('detected', 0) >= 1
          and detection.get('items'),
          f'status={status} body={payload}')

    status, payload = call('GET', f'{USER}/api/ai/risk/alerts?status=OPEN', manager_token)
    open_alerts = payload.get('data', [])
    check('风险预警列表（待确认）', status == 200 and open_alerts,
          f'status={status} alerts={open_alerts}')
    alert_id = open_alerts[0].get('id')
    status, payload = call('POST', f'{USER}/api/ai/risk/alerts/{alert_id}/ack',
                           manager_token)
    check('预警确认', status == 200
          and payload.get('data', {}).get('status') == 'ACKNOWLEDGED',
          f'status={status} body={payload}')
    status, _ = call('POST', f'{USER}/api/ai/risk/alerts/{alert_id}/ack', manager_token)
    check('重复确认返回 409', status == 409, f'status={status}')

    status, payload = call('GET', f'{USER}/api/ai/audit/cases?status=PENDING', manager_token)
    audit_cases = payload.get('data', {}).get('items', [])
    check('待审批次队列', status == 200 and payload.get('data', {}).get('total') == 4
          and audit_cases, f'status={status} body={payload}')

    case_id = next(item['id'] for item in audit_cases
                   if item.get('caseNo') == 'AIC202612150001')
    status, payload = call('GET', f'{USER}/api/ai/audit/cases/{case_id}', manager_token)
    detail = payload.get('data', {})
    check('审单建议与命中规则', status == 200
          and detail.get('reviewCase', {}).get('status') == 'PENDING'
          and detail.get('reviewCase', {}).get('riskLevel') == 'HIGH'
          and len(detail.get('findings', [])) >= 2,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/ai/audit/cases/{case_id}/review',
                           manager_token, {'decision': 'CONFIRM', 'comment': '补充附件后确认'})
    reviewed = payload.get('data', {}).get('reviewCase', {})
    check('人工确认审单结论并留痕', status == 200 and reviewed.get('status') == 'CONFIRMED'
          and reviewed.get('reviewerName') and reviewed.get('reviewedAt'),
          f'status={status} body={payload}')
    status, _ = call('POST', f'{USER}/api/ai/audit/cases/{case_id}/review', manager_token,
                     {'decision': 'CONFIRM'})
    check('重复确认返回 409', status == 409, f'status={status}')

    status, payload = call('GET', f'{USER}/api/ai/assistant/catalog', manager_token)
    catalog = payload.get('data', [])
    check('问答口径目录（指标 + AI 口径）', status == 200 and len(catalog) == 7
          and any(item.get('sourceType') == 'BI_METRIC' for item in catalog),
          f'status={status} catalog={catalog}')

    status, payload = call('POST', f'{USER}/api/ai/assistant/questions', manager_token,
                           {'question': '华东区域下一季度销售预测是多少？'})
    answer = payload.get('data', {})
    check('问答答案带来源与口径引用', status == 200 and answer.get('status') == 'ANSWERED'
          and answer.get('sources') and answer.get('calibers')
          and answer.get('confidence', 0) > 0,
          f'status={status} body={payload}')

    status, payload = call('POST', f'{USER}/api/ai/assistant/questions', manager_token,
                           {'question': '昨天火星基地的收入是多少？'})
    no_data = payload.get('data', {})
    check('未知主体返回 NO_DATA 且不编造数值', status == 200
          and no_data.get('status') == 'NO_DATA'
          and not no_data.get('sources') and not no_data.get('calibers')
          and no_data.get('confidence') == 0,
          f'status={status} body={payload}')

    ai_second = switch_tenant(login('tenantadmin2', seed_password('tenantadmin2')), 'tnt_second')
    status, payload = call('GET', f'{USER}/api/ai/risk/churn', ai_second['token'])
    second_ids = {item.get('customerId') for item in payload.get('data', [])}
    check('跨租户流失评分隔离', status == 200
          and 'cus_demo_001' not in second_ids and 'cus_second_001' in second_ids,
          f'status={status} ids={sorted(second_ids)}')

    print('== 管理端与用户端分离 ==')
    status, _ = call('GET', f'{USER}/api/admin/tenants', zhangsan['token'])
    check('用户端网关拒绝管理接口', status == 403, f'status={status}')

    admin = login('platformadmin', seed_password('platformadmin'), 'fl-admin')
    status, payload = call('GET', f'{ADMIN}/api/admin/tenants', admin['token'])
    check('管理端可查租户清单', status == 200 and len(payload['data']) >= 3,
          f'status={status}')

    status, payload = call('GET', f'{ADMIN}/api/audit/events?limit=200', admin['token'])
    actions = [e['action'] for e in payload.get('data', [])]
    check('审计记录包含报销提交', status == 200 and 'EXPENSE_REPORT_SUBMIT' in actions,
          f'status={status} actions={actions[:8]}')
    check('审计记录包含工作台审批', 'WORKBENCH_TODO_APPROVE' in actions, str(actions[:12]))
    check('审计记录包含登录事件', 'AUTH_LOGIN' in actions, str(actions[:8]))

    print('== 未认证访问 ==')
    status, _ = call('GET', f'{USER}/api/expense/reports')
    check('缺少令牌返回 401', status == 401, f'status={status}')

    status, _ = call('GET', f'{USER}/api/workbench/summary')
    check('工作台缺少令牌返回 401', status == 401, f'status={status}')

    print('\n全部冒烟用例通过。')


if __name__ == '__main__':
    main()
