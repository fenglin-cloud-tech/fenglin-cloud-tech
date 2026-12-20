#!/usr/bin/env python3
"""三员（系统/安全/审计管理员）在 PostgreSQL + RLS 下的端到端实录。

流程（每个账号）：
  首次登录 → 受限改密令牌 → 改密 → 重新登录 → 强制绑定 MFA → 动态码激活
  → 登录挑战 → 动态码换正式令牌 → 访问本角色控制台入口 → 校验越权 403。

另含职责分离硬性用例：同一账号同时持有 SECURITY_ADMIN + SECURITY_AUDITOR 时登录被拒。

依赖：psycopg2、bcrypt；服务以 postgres profile 启动，IAM 开启 MFA。
用法：
  FL_DB_HOST=127.0.0.1 FL_DB_USER=fenglin FL_DB_PASSWORD=... \
  FL_IAM_URL=http://localhost:8081 python3 scripts/compliance/verify-three-admins.py
"""
import base64
import hashlib
import hmac
import json
import os
import sys
import time
import urllib.error
import urllib.request

import bcrypt
import psycopg2

IAM = os.environ.get('FL_IAM_URL', 'http://localhost:8081')
# 控制台接口经管理端网关访问：由网关注入受信身份头，服务端再按权限点/角色二次校验。
CONSOLE = os.environ.get('FL_ADMIN_URL', 'http://localhost:8090')
DB = dict(
    host=os.environ.get('FL_DB_HOST', '127.0.0.1'),
    port=int(os.environ.get('FL_DB_PORT', '5432')),
    dbname=os.environ.get('FL_DB_NAME', 'fl_iam'),
    user=os.environ.get('FL_DB_USER', 'fenglin'),
    password=os.environ.get('FL_DB_PASSWORD', ''),
)
INITIAL_PASSWORD = os.environ.get('FL_P4_INITIAL_PASSWORD', 'Init@Passw0rd-2026')
NEW_PASSWORD = os.environ.get('FL_P4_NEW_PASSWORD', 'Fenglin@2026-Secure')

ACCOUNTS = [
    ('u_p4_sys', 'p4sysadmin', '系统管理员', 'SYSTEM_ADMIN', 'users'),
    ('u_p4_sec', 'p4secadmin', '安全管理员', 'SECURITY_ADMIN', 'security'),
    ('u_p4_aud', 'p4auditor', '审计管理员', 'SECURITY_AUDITOR', 'audit'),
]
CONFLICT = ('u_p4_sod', 'p4sodadmin', '冲突管理员', 'SECURITY_ADMIN,SECURITY_AUDITOR')

failures = []


def check(name, condition, detail=''):
    print(('  ✓ ' if condition else '  ✗ ') + name + (f'  {detail}' if detail and not condition else ''))
    if not condition:
        failures.append(name)


def call(method, path, body=None, token=None, base=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = f'Bearer {token}'
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request((base or IAM) + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status, json.loads(response.read().decode() or '{}')
    except urllib.error.HTTPError as error:
        try:
            return error.code, json.loads(error.read().decode() or '{}')
        except json.JSONDecodeError:
            return error.code, {}


def totp(secret, at=None):
    key = base64.b32decode(secret.upper() + '=' * ((8 - len(secret) % 8) % 8))
    counter = int((at or time.time()) // 30).to_bytes(8, 'big')
    digest = hmac.new(key, counter, hashlib.sha1).digest()
    offset = digest[-1] & 0x0F
    return str((int.from_bytes(digest[offset:offset + 4], 'big') & 0x7FFFFFFF) % 1000000).zfill(6)


def seed():
    password_hash = bcrypt.hashpw(INITIAL_PASSWORD.encode(), bcrypt.gensalt(12)).decode()
    with psycopg2.connect(**DB) as conn, conn.cursor() as cur:
        # 种子账号写入需要平台操作者视角：RLS 由 app.platform_admin 会话变量放行
        # （与平台三员控制台一致，不削弱租户隔离；仅本事务内生效）。
        cur.execute("SET LOCAL app.platform_admin = 'true'")
        cur.execute("SET LOCAL app.tenant_id = ''")
        for user_id, username, display_name, role, _ in ACCOUNTS:
            cur.execute('DELETE FROM mfa_credential WHERE user_id = %s', (user_id,))
            cur.execute('DELETE FROM tenant_membership WHERE user_id = %s', (user_id,))
            cur.execute('DELETE FROM app_user WHERE id = %s', (user_id,))
            cur.execute("""
                INSERT INTO app_user (id, username, password_hash, display_name, status,
                                      must_change_password)
                VALUES (%s, %s, %s, %s, 'ACTIVE', TRUE)
                """, (user_id, username, password_hash, display_name))
            cur.execute("""
                INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles)
                VALUES (%s, 'tnt_platform', '丰麟云枢平台', %s)
                """, (user_id, role))
        user_id, username, display_name, role = CONFLICT
        cur.execute('DELETE FROM tenant_membership WHERE user_id = %s', (user_id,))
        cur.execute('DELETE FROM app_user WHERE id = %s', (user_id,))
        cur.execute("""
            INSERT INTO app_user (id, username, password_hash, display_name, status,
                                  must_change_password)
            VALUES (%s, %s, %s, %s, 'ACTIVE', FALSE)
            """, (user_id, username, password_hash, display_name))
        cur.execute("""
            INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles)
            VALUES (%s, 'tnt_platform', '丰麟云枢平台', %s)
            """, (user_id, role))
        conn.commit()
    print(f'已写入 3 个三员账号 + 1 个职责分离冲突账号（初始口令 {INITIAL_PASSWORD}，仅用于本次实录）')


def login_admin(username, password):
    status, payload = call('POST', '/api/auth/login',
                           {'username': username, 'password': password, 'clientId': 'fl-admin'})
    return status, payload.get('data', {})


def run_account(username, role, expected_entry):
    print(f'== {username}（{role}）')
    # 顺序（P4 身份类闭环后）：MFA 绑定 → 首次改密 → MFA 挑战 → 正式令牌。
    # 首次登录不下发任何业务令牌，也不下发改密令牌，证明改密环节不能绕过第二因素。
    status, data = login_admin(username, INITIAL_PASSWORD)
    check('首次登录要求先绑定 MFA（不预先签发改密令牌）',
          status == 200 and data.get('mfaEnrollmentRequired') is True
          and data.get('passwordChangeRequired') is False
          and data.get('passwordChangeToken') is None, f'status={status} data={data}')
    mfa_token = data.get('mfaToken')

    status, payload = call('POST', '/api/auth/mfa/enroll', {'mfaToken': mfa_token})
    secret = payload.get('data', {}).get('secret')
    check('绑定返回一次性密钥', status == 200 and bool(secret), f'status={status} {payload}')

    status, payload = call('POST', '/api/auth/mfa/activate',
                           {'mfaToken': mfa_token, 'code': totp(secret)})
    check('动态码激活成功', status == 200, f'status={status} {payload}')

    status, data = login_admin(username, INITIAL_PASSWORD)
    check('绑定后登录进入 MFA 挑战（仍未下发业务令牌）',
          status == 200 and data.get('mfaRequired') is True
          and data.get('token') is None, f'status={status} data={data}')

    status, payload = call('POST', '/api/auth/mfa/verify',
                           {'mfaToken': data.get('mfaToken'), 'code': totp(secret)})
    changed = payload.get('data') or {}
    check('MFA 通过后才要求首次改密（改密令牌不绕过第二因素）',
          status == 200 and changed.get('passwordChangeRequired') is True
          and changed.get('token') is None, f'status={status} {payload}')
    ticket = changed.get('passwordChangeToken')
    status, payload = call('POST', '/api/auth/password/change',
                           {'passwordChangeToken': ticket, 'oldPassword': INITIAL_PASSWORD,
                            'newPassword': NEW_PASSWORD})
    check('首次改密成功', status == 200, f'status={status} {payload}')

    status, data = login_admin(username, NEW_PASSWORD)
    check('再次登录进入 MFA 挑战', status == 200 and data.get('mfaRequired') is True
          and data.get('token') is None, f'status={status} data={data}')

    status, payload = call('POST', '/api/auth/mfa/verify',
                           {'mfaToken': data.get('mfaToken'), 'code': totp(secret)})
    token = payload.get('data', {}).get('token')
    check('动态码换取正式令牌', status == 200 and bool(token), f'status={status} {payload}')

    status, payload = call('GET', '/api/admin/console/entry', token=token, base=CONSOLE)
    entries = (payload.get('data') or {}).get('entries', [])
    check(f'控制台入口仅 {expected_entry}', status == 200 and entries == [expected_entry],
          f'status={status} entries={entries}')
    check('职责分离自检通过',
          (payload.get('data') or {}).get('separationOfDutiesOk') is True)

    own = {'users': '/api/admin/console/users',
           'security': '/api/admin/console/security/policies',
           'audit': '/api/admin/console/audit/anchors'}[expected_entry]
    status, _ = call('GET', own, token=token, base=CONSOLE)
    check(f'本职责入口 {own} 可访问（200）', status == 200, f'status={status}')

    other = {'users': '/api/admin/console/security/policies',
             'security': '/api/admin/console/users',
             'audit': '/api/admin/console/users'}[expected_entry]
    status, _ = call('GET', other, token=token, base=CONSOLE)
    check(f'越权访问 {other} 被拒（403）', status == 403, f'status={status}')
    return token


def run_key_rotation(security_token):
    """安全管理员轮换 KMS 主密钥，并确认新旧版本共存、轮换留痕。"""
    print('== KMS 密钥轮换（SECURITY_ADMIN）')
    status, payload = call('GET', '/api/admin/console/security/keys',
                           token=security_token, base=CONSOLE)
    before = (payload.get('data') or []) if status == 200 else []
    check('安全管理员可读取密钥清单', status == 200 and len(before) > 0,
          f'status={status} keys={len(before)}')
    status, payload = call('POST', '/api/admin/console/security/keys/rotate',
                           {'reason': 'P4 取证：密钥轮换演练'}, token=security_token, base=CONSOLE)
    rotated = payload.get('data') or {}
    check('密钥轮换成功并返回新版本', status == 200 and bool(rotated.get('keyId')),
          f'status={status} key={rotated.get("keyId")}')
    status, payload = call('GET', '/api/admin/console/security/keys',
                           token=security_token, base=CONSOLE)
    after = (payload.get('data') or []) if status == 200 else []
    check('轮换后保留历史版本（可解密旧密文）', status == 200 and len(after) > len(before),
          f'before={len(before)} after={len(after)}')


def run_anchor(auditor_token):
    """审计管理员触发日终锚定，并做锚定比对与区间校验。"""
    print('== 审计锚定与校验（SECURITY_AUDITOR）')
    status, payload = call('POST', '/api/admin/console/audit/anchor/run',
                           {'trigger': 'manual'}, token=auditor_token, base=CONSOLE)
    rows = (payload.get('data') or []) if status == 200 else []
    check('日终锚定写入只追加锚定表', status == 200 and len(rows) > 0,
          f'status={status} rows={len(rows)}')

    status, payload = call('GET', '/api/admin/console/audit/anchor/verify',
                           token=auditor_token, base=CONSOLE)
    reports = (payload.get('data') or []) if status == 200 else []
    all_matched = bool(reports) and all(r.get('anchorMatched') for r in reports)
    check('锚定比对全部匹配（链尾哈希 + 签名 + 锚定链）',
          status == 200 and all_matched, f'status={status} reports={len(reports)}')

    status, payload = call('GET', '/api/admin/console/audit/anchors',
                           token=auditor_token, base=CONSOLE)
    anchors = (payload.get('data') or []) if status == 200 else []
    if anchors:
        first = anchors[0]
        path = ('/api/admin/console/audit/chain/verify/range?scope=%s&fromSeq=%s&toSeq=%s'
                % (first.get('scope'), first.get('fromSeq'), first.get('toSeq')))
        status, payload = call('GET', path, token=auditor_token, base=CONSOLE)
        report = payload.get('data') or {}
        check('按区间校验并与锚定比对一致',
              status == 200 and report.get('anchorMatched') is True,
              f'status={status} report={report}')
    else:
        check('按区间校验并与锚定比对一致', False, '无锚定记录')


def run_conflict():
    print('== 职责分离硬性用例')
    status, data = login_admin(CONFLICT[1], INITIAL_PASSWORD)
    check('单一账号同时持授权与审计权限时登录被拒', status == 403,
          f'status={status} data={data}')


def main():
    seed()
    tokens = {}
    for _, username, _, role, entry in ACCOUNTS:
        tokens[role] = run_account(username, role, entry)
    run_conflict()
    if tokens.get('SECURITY_ADMIN'):
        run_key_rotation(tokens['SECURITY_ADMIN'])
    if tokens.get('SECURITY_AUDITOR'):
        run_anchor(tokens['SECURITY_AUDITOR'])
    print()
    if failures:
        print(f'FAILED: {len(failures)} 项未通过：{failures}')
        return 1
    print('PASS：三员在 PostgreSQL + RLS 下完成改密、MFA 绑定、挑战与分离控制台校验。')
    return 0


if __name__ == '__main__':
    sys.exit(main())
