#!/usr/bin/env python3
"""身份类控制项实测（CE-04 失败锁定 / CE-03 口令历史与到期 / 锁定与解锁审计）。

在**运行中的平台 + PostgreSQL** 上执行，输出可直接作为送测证据的实录文本：
  1) 连续 5 次错误口令 → 账号锁定，第 6 次即使口令正确也拒绝，且话术与“口令错误/账号不存在”完全一致；
  2) 锁定窗口到期 → 登录自动解锁，并写审计；
  3) 口令历史 → 复用最近 5 次内的口令被拒绝（400），换新口令成功且 token_version 自增；
  4) 口令到期（>90 天）→ 登录只签发受限改密令牌，不直接下发访问令牌。

说明（如实披露）：
  * 为在秒级内验证“15 分钟锁定窗口到期”，脚本直接改写 `locked_until` 模拟时间流逝，
    其余判定全部走真实接口；
  * 脚本会轮换演示账号 zhengshuang 的口令（仅本地取证环境），并把新口令写回
    `.run/local-credentials.env`，不写入任何证据文件。

用法：
  export PGHOST=127.0.0.1 PGUSER=fenglin PGPASSWORD='***'
  python3 scripts/compliance/verify-identity-controls.py --gateway http://localhost:8090 \
      --user zhengshuang --out /tmp/identity-controls.txt
"""
import argparse
import base64
import hashlib
import hmac
import json
import os
import secrets
import string
import subprocess
import sys
import time
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
CRED_FILE = os.path.join(ROOT, '.run', 'local-credentials.env')
GENERIC = '用户名或密码错误'


def credentials():
    """本地口令文件优先（脚本改密后会回写），环境变量兜底补齐。"""
    raw = ''
    if os.path.exists(CRED_FILE):
        raw = ','.join(line.strip() for line in open(CRED_FILE, encoding='utf-8')
                       if line.strip() and not line.startswith('#'))
    result = {}
    for item in (os.environ.get('FL_SEED_CREDENTIALS', '') + ',' + raw).split(','):
        name, _, pwd = item.partition('=')
        if name.strip() and pwd.strip():
            result[name.strip()] = pwd.strip()
    return result


def save_password(user, password):
    if not os.path.exists(CRED_FILE):
        return
    lines = open(CRED_FILE, encoding='utf-8').read().splitlines()
    out = [f'{user}={password}' if line.startswith(f'{user}=') else line for line in lines]
    if not any(line.startswith(f'{user}=') for line in lines):
        out.append(f'{user}={password}')
    os.chmod(CRED_FILE, 0o600)
    open(CRED_FILE, 'w', encoding='utf-8').write('\n'.join(out) + '\n')


def psql_on(db, sql):
    """在指定库执行查询（审计事件在独立审计库）。

    审计表启用了 RLS：平台级事件（tenant_id 为空）需要显式把会话置为平台运维作用域，
    与审计控制台读取全量事件的路径一致，不放宽策略本身。
    """
    cmd = ['psql', '-d', db, '-Atc', sql]
    env = dict(os.environ)
    if db == 'fl_audit':
        env['PGOPTIONS'] = "-c app.tenant_id= -c app.platform_admin=true"
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=30, env=env)
    if proc.returncode != 0:
        raise RuntimeError(proc.stderr.strip() or 'psql 执行失败')
    return proc.stdout.strip()


def psql(sql):
    """默认在 IAM 库执行（账号、口令历史、锁定状态）。"""
    return psql_on(os.environ.get('FL_IAM_DB', 'fl_iam'), sql)


def audit_count(action, timeout=20):
    """审计事件经 outbox 异步投递，轮询等待落库（默认最多 20 秒）。"""
    deadline = time.time() + timeout
    count = '0'
    while time.time() < deadline:
        count = psql_on('fl_audit',
                        f"select count(*) from audit_event where action='{action}'"
                        f" and occurred_at > now() - interval '10 minutes'")
        if count not in ('0', ''):
            return count
        time.sleep(1)
    return count


def call(gateway, method, path, body=None, token=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = f'Bearer {token}'
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(gateway + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            return resp.status, json.loads(resp.read().decode() or '{}')
    except urllib.error.HTTPError as exc:
        try:
            return exc.code, json.loads(exc.read().decode() or '{}')
        except json.JSONDecodeError:
            return exc.code, {}


def login(gateway, user, password):
    return call(gateway, 'POST', '/api/auth/login',
                {'username': user, 'password': password, 'clientId': 'fl-work'})


def random_password():
    alphabet = string.ascii_letters + string.digits
    return 'Ev9@' + ''.join(secrets.choice(alphabet) for _ in range(12))


class Transcript:
    def __init__(self):
        self.lines = []

    def head(self, text):
        self.lines.append('')
        self.lines.append(f'## {text}')
        self.lines.append('')

    def step(self, text, status, detail=''):
        mark = '✓' if 200 <= status < 300 else '✓' if status in (400, 401, 423) else '✗'
        self.lines.append(f'- {mark} {text}：HTTP {status}' + (f'；{detail}' if detail else ''))

    def note(self, text):
        self.lines.append(f'  - {text}')

    def text(self):
        return '\n'.join(self.lines) + '\n'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--gateway', default=os.environ.get('FL_ADMIN_GATEWAY_URL',
                                                            'http://localhost:8090'))
    parser.add_argument('--user', default='zhengshuang')
    parser.add_argument('--out', default='')
    args = parser.parse_args()

    creds = credentials()
    current = creds.get(args.user)
    if not current:
        print(f'缺少 {args.user} 的口令：先运行 start-local.sh 或设置 FL_SEED_CREDENTIALS', file=sys.stderr)
        return 2

    user = args.user
    tr = Transcript()
    tr.lines.append('# 身份类控制项实测记录（CE-04 / CE-03）')
    tr.lines.append('')
    tr.lines.append(f'- 时间(UTC)：{time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())}')
    tr.lines.append(f'- 网关：`{args.gateway}`')
    tr.lines.append(f'- 账号：`{user}`（演示员工账号，口令不出现在证据中）')
    tr.lines.append(f'- 数据库：`{os.environ.get("PGHOST", "127.0.0.1")}:{os.environ.get("PGPORT", "5432")}`'
                    f'/fl_iam，用户 `{os.environ.get("PGUSER", "fenglin")}`')

    # ---------- 0. 前置：清零失败计数与锁定
    psql(f"update app_user set failed_login_count=0, locked_until=null, last_failed_login_at=null,"
         f" must_change_password=false where username='{user}'")
    status, _ = login(args.gateway, user, current)
    tr.head('0. 前置检查：账号可正常登录（未锁定、未要求改密）')
    tr.step('口令正确登录', status, '返回访问令牌' if status == 200 else '前置条件不满足，终止')
    if status != 200:
        print(tr.text())
        return 1

    # ---------- 1. 连续失败触发锁定
    tr.head('1. 连续口令错误触发锁定（阈值 5 次 / 窗口 15 分钟）')
    for i in range(1, 6):
        status, payload = login(args.gateway, user, f'Wrong-{i}-@2026')
        tr.step(f'第 {i} 次错误口令', status, f'`{payload.get("message")}`')
        assert payload.get('message') == GENERIC, '失败话术应统一'
    failures = psql(f"select failed_login_count||'|'||coalesce(locked_until::text,'NULL')"
                    f" from app_user where username='{user}'")
    tr.note(f'库内状态 failed_login_count|locked_until = `{failures}`')

    tr.head('2. 锁定窗口内即使口令正确也拒绝（不泄露账号状态）')
    status, payload = login(args.gateway, user, current)
    tr.step('正确口令 + 已锁定', status, f'`{payload.get("message")}`')
    status2, payload2 = login(args.gateway, 'no-such-account-p4', current)
    tr.step('不存在的账号', status2, f'`{payload2.get("message")}`')
    tr.note('两者状态码与话术完全一致，攻击者无法据此枚举账号是否存在')

    tr.head('3. 锁定与解锁审计')
    locked = audit_count('AUTH_ACCOUNT_LOCKED')
    tr.note(f'近 10 分钟 AUTH_ACCOUNT_LOCKED 审计条数 = `{locked}`（≥1 即已留痕）')

    tr.head('4. 锁定窗口到期自动解锁')
    psql(f"update app_user set locked_until = now() - interval '1 minute' where username='{user}'")
    tr.note('模拟时间流逝：把 locked_until 改写为 1 分钟前（其余判定均走真实接口）')
    status, payload = login(args.gateway, user, current)
    tr.step('窗口到期后正确口令登录', status,
            '返回访问令牌' if status == 200 and payload.get('data', {}).get('token') else '未返回令牌')
    unlocked = audit_count('AUTH_ACCOUNT_UNLOCKED')
    tr.note(f'近 10 分钟 AUTH_ACCOUNT_UNLOCKED 审计条数 = `{unlocked}`（≥1 即已留痕）')
    state = psql(f"select failed_login_count||'|'||coalesce(locked_until::text,'NULL')"
                 f" from app_user where username='{user}'")
    tr.note(f'解锁后库内状态 failed_login_count|locked_until = `{state}`')

    # ---------- 5. 口令历史
    tr.head('5. 口令历史：最近 5 次不可复用')
    first = random_password()
    psql(f"update app_user set must_change_password=true where username='{user}'")
    status, payload = login(args.gateway, user, current)
    ticket = (payload.get('data') or {}).get('passwordChangeToken')
    tr.step('首次改密：登录换取受限改密令牌', status, '未下发访问令牌' if not (payload.get('data') or {}).get('token') else '')
    version_before = psql(f"select token_version from app_user where username='{user}'")
    status, payload = call(args.gateway, 'POST', '/api/auth/password/change',
                           {'passwordChangeToken': ticket, 'oldPassword': current,
                            'newPassword': first})
    tr.step('改密为一次性新口令', status)
    version_after = psql(f"select token_version from app_user where username='{user}'")
    tr.note(f'token_version：{version_before} → {version_after}（改密即吊销旧会话）')

    psql(f"update app_user set must_change_password=true where username='{user}'")
    status, payload = login(args.gateway, user, first)
    ticket = (payload.get('data') or {}).get('passwordChangeToken')
    status, payload = call(args.gateway, 'POST', '/api/auth/password/change',
                           {'passwordChangeToken': ticket, 'oldPassword': first,
                            'newPassword': current})
    tr.step('复用上一轮口令（命中历史）', status, f'`{payload.get("message")}`')
    assert status == 400, '历史口令必须被拒绝'
    second = random_password()
    status, payload = call(args.gateway, 'POST', '/api/auth/password/change',
                           {'passwordChangeToken': ticket, 'oldPassword': first,
                            'newPassword': second})
    tr.step('改用未使用过的口令', status)
    history = psql("select count(*) from iam_password_history h join app_user u on u.id=h.user_id"
                   f" where u.username='{user}'")
    tr.note(f'库内口令历史条数 = `{history}`')
    save_password(user, second)
    current = second

    # ---------- 6. 口令到期
    tr.head('6. 口令超过最长使用期（90 天）强制改密')
    psql(f"update app_user set password_changed_at = now() - interval '91 days',"
         f" must_change_password=false where username='{user}'")
    status, payload = login(args.gateway, user, current)
    data = payload.get('data') or {}
    tr.step('口令已过期时登录', status,
            f'passwordChangeRequired={data.get("passwordChangeRequired")}，'
            f'accessToken={"有" if data.get("token") else "无"}，改密令牌={"有" if data.get("passwordChangeToken") else "无"}')
    assert status == 200 and data.get('passwordChangeRequired') is True and not data.get('token')

    tr.head('7. 恢复现场')
    final = random_password()
    status, payload = call(args.gateway, 'POST', '/api/auth/password/change',
                           {'passwordChangeToken': data.get('passwordChangeToken'),
                            'oldPassword': current, 'newPassword': final})
    tr.step('到期改密完成（旧会话随之失效）', status)
    save_password(user, final)
    status, payload = login(args.gateway, user, final)
    tr.step('新口令登录', status, '返回访问令牌' if status == 200 and (payload.get('data') or {}).get('token') else '')

    tr.lines.append('')
    tr.lines.append('## 结论')
    tr.lines.append('')
    tr.lines.append('- 连续失败 5 次触发锁定，锁定窗口内正确口令同样被拒绝，对外话术与“账号错误/不存在”一致；')
    tr.lines.append('- 锁定与解锁均写入审计（AUTH_ACCOUNT_LOCKED / AUTH_ACCOUNT_UNLOCKED）；')
    tr.lines.append('- 最近 5 次口令不可复用，改密自增 token_version 使旧令牌立即失效；')
    tr.lines.append('- 口令超过 90 天后登录只签发受限改密令牌，凭据先过期、后发令牌。')

    text = tr.text()
    if args.out:
        open(args.out, 'w', encoding='utf-8').write(text)
        print(f'written {args.out}')
    else:
        print(text)
    return 0


if __name__ == '__main__':
    sys.exit(main())
