#!/usr/bin/env python3
"""丰麟云枢 · P3 压测数据构造器。

按接近真实的规模向 11 个业务库灌入数据（固定随机种子，可复现）：

| 库 | 表 | 规模 |
| --- | --- | --- |
| fl_hcm | hcm_department / hcm_position / hcm_employee | +60 / +8 / 10,000 员工 |
| fl_workbench | wb_todo / wb_message | 50,000 待办 / 50,000 消息 |
| fl_expense | expense_report | 10,000 报销单 |
| fl_fin | fin_voucher / fin_voucher_line | 20,000 凭证 / 40,000 分录 |
| fl_scm | scm_material / scm_stock / scm_stock_movement | +300 物料 / +2,000 库存 / 10,000 流水 |
| fl_mom | mom_material / mom_bom / mom_bom_line / mom_inventory / mom_mps(+line) | 800 / 200 / 1,000 / 800 / 3(+1,000) |
| fl_bi | bi_dataset_row | 12,000 行（单数据集） |
| fl_ai | ai_observation | 补齐为 36 期 × 12 主体 |

所有造数行主键以 `perf_` 前缀标记，`--reset` 可整批清理后重灌。
用法：
    python3 scripts/perf/seed.py --reset            # 清理旧压测数据并重灌
    python3 scripts/perf/seed.py --scale 0.1        # 10% 规模（快速验证脚本）
"""
from __future__ import annotations

import argparse
import json
import os
import random
import subprocess
import sys
import tempfile
import time
from datetime import date, datetime, timedelta
from pathlib import Path

PGHOST = os.environ.get('FL_DB_HOST', '127.0.0.1')
PGPORT = os.environ.get('FL_DB_PORT', '5432')
PGUSER = os.environ.get('FL_DB_USER', 'fenglin')
PGPASSWORD = os.environ.get('FL_DB_PASSWORD', 'FlPerf#2026pg')
TENANT = 'tnt_demo'
SECOND_TENANT = 'tnt_second'

SURNAMES = ('王李张刘陈杨黄赵周吴徐孙马朱胡林郭何高罗郑梁谢宋唐许韩冯邓曹彭曾肖田董袁潘于蒋蔡余杜叶程苏魏'
            '吕丁任沈姚卢姜崔钟谭陆汪范金石廖贾夏韦付方白邹孟熊秦邱江尹薛闫段雷侯龙史陶黎贺顾毛郝龚邵万钱严覃武戴莫孔向汤')
GIVEN = ('伟芳娜秀英敏静丽强磊洋艳勇军杰娟涛明超秀霞平刚桂英建华文博宇轩浩然子涵雨欣思远嘉怡'
         '俊杰晨曦志强立新永强小龙天成慧敏晓东春梅海燕国栋')

REGIONS = ('华东', '华南', '华北', '西南', '华中')
CHANNELS = ('直销', '渠道', '电商', '大客户')
CATEGORIES = ('软件', '服务', '硬件', '订阅')
EXPENSE_CATEGORIES = ('TRAVEL', 'MEAL', 'EQUIPMENT', 'MEETING', 'TRAINING')
DEPARTMENTS = (('dept_demo_rd', '研发中心', 'CC-RD-001'),
               ('dept_demo_fin', '财务部', 'CC-FIN-001'),
               ('dept_demo_hr', '人力资源部', 'CC-HR-001'),
               ('dept_demo_hq', '集团总部', 'CC-HQ-001'))
POSITIONS = ('pos_demo_engineer', 'pos_demo_hrbp', 'pos_demo_finance')


def run(cmd: list[str], stdin: str | None = None) -> str:
    env = dict(os.environ, PGPASSWORD=PGPASSWORD, LC_ALL='C.UTF-8')
    result = subprocess.run(cmd, input=stdin, capture_output=True, text=True, env=env)
    if result.returncode != 0:
        raise RuntimeError(f'命令失败：{" ".join(cmd)}\n{result.stderr}')
    return result.stdout


def psql(db: str, sql: str, tuples_only: bool = True) -> str:
    args = ['psql', '-h', PGHOST, '-p', PGPORT, '-U', PGUSER, '-d', db, '-v', 'ON_ERROR_STOP=1']
    if tuples_only:
        args.append('-tA')
    args += ['-c', sql]
    return run(args).strip()


def copy_in(db: str, table: str, columns: list[str], rows: list[str], workdir: Path,
            name: str) -> None:
    """用 COPY 灌数据（比逐条 INSERT 快 1~2 个数量级）。"""
    path = workdir / f'{name}.csv'
    path.write_text('\n'.join(rows) + '\n', encoding='utf-8')
    sql = (f"\\copy {table} ({', '.join(columns)}) FROM '{path}' "
           f"WITH (FORMAT csv, QUOTE '\"', ESCAPE '\"')")
    run(['psql', '-h', PGHOST, '-p', PGPORT, '-U', PGUSER, '-d', db, '-v', 'ON_ERROR_STOP=1',
         '-c', sql])


def csv(*values) -> str:
    out = []
    for value in values:
        if value is None:
            out.append('')
        elif isinstance(value, bool):
            out.append('t' if value else 'f')
        elif isinstance(value, (datetime, date)):
            out.append(value.strftime('%Y-%m-%d %H:%M:%S' if isinstance(value, datetime)
                                      else '%Y-%m-%d'))
        else:
            text = str(value).replace('"', '""')
            out.append(f'"{text}"' if (',' in text or '"' in text or '\n' in text) else text)
    return ','.join(out)


def db_sizes() -> dict[str, str]:
    out = run(['psql', '-h', PGHOST, '-p', PGPORT, '-U', PGUSER, '-d', 'postgres', '-tA', '-F', '=',
               '-c', "select datname, pg_size_pretty(pg_database_size(datname)) from pg_database "
                     "where datname like 'fl_%' order by datname"],
              ).strip()
    sizes = {}
    for line in out.splitlines():
        if '=' in line:
            key, value = line.split('=', 1)
            sizes[key] = value
    return sizes


def reset(workdir: Path) -> None:
    statements = {
        'fl_hcm': ["delete from hcm_employee where id like 'perf\\_%'",
                   "delete from hcm_position where id like 'perf\\_%'",
                   "delete from hcm_department where id like 'perf\\_%'"],
        'fl_workbench': ["delete from wb_todo where id like 'perf\\_%' or id like 'td\\_exp\\_%'",
                         "delete from wb_message where id like 'perf\\_%'"
                         " or id like 'msg\\_exp\\_%' or id like 'msg\\_todo\\_%'",
                         "delete from wb_activity where id like 'act\\_exp\\_%'"
                         " or id like 'act\\_todo\\_%'"],
        'fl_expense': ["delete from expense_report where id like 'perf\\_%'"
                       " or id like 'exp\\_%'"],
        'fl_fin': ["delete from fin_voucher_line where id like 'perf\\_%'",
                   "delete from fin_voucher where id like 'perf\\_%'"],
        'fl_scm': ["delete from scm_stock_movement where id like 'perf\\_%'",
                   "delete from scm_stock where id like 'perf\\_%'",
                   "delete from scm_material where id like 'perf\\_%'",
                   "delete from scm_warehouse where id like 'perf\\_%'",
                   "delete from scm_location where id like 'perf\\_%'"],
        'fl_mom': ["delete from mom_mps_line where id like 'perf\\_%'",
                   "delete from mom_mps where id like 'perf\\_%'",
                   "delete from mom_mrp_demand where id like 'perf\\_%'",
                   "delete from mom_planned_order where id like 'perf\\_%'",
                   "delete from mom_mrp_run where id like 'perf\\_%'",
                   "delete from mom_bom_line where id like 'perf\\_%'",
                   "delete from mom_bom where id like 'perf\\_%'",
                   "delete from mom_inventory where id like 'perf\\_%'",
                   "delete from mom_material where id like 'perf\\_%'"],
        'fl_bi': ["delete from bi_dataset_row where id like 'perf\\_%'"],
        'fl_ai': ["delete from ai_observation where id like 'perf\\_%'"],
    }
    for db, sqls in statements.items():
        for sql in sqls:
            psql(db, sql)
    # 造数使用 DELETE + COPY 反复重灌会留下死元组与表膨胀（曾出现 5 万行 161MB），
    # 这里对压测主表做 VACUUM FULL 回收，保证每次压测的物理表大小一致、结果可比较。
    for db, table in (('fl_hcm', 'hcm_employee'), ('fl_workbench', 'wb_todo'),
                      ('fl_workbench', 'wb_message'), ('fl_workbench', 'wb_activity'), ('fl_expense', 'expense_report'),
                      ('fl_fin', 'fin_voucher'), ('fl_fin', 'fin_voucher_line'),
                      ('fl_scm', 'scm_stock'), ('fl_scm', 'scm_stock_movement'),
                      ('fl_mom', 'mom_material'), ('fl_mom', 'mom_bom_line'),
                      ('fl_bi', 'bi_dataset_row'), ('fl_ai', 'ai_observation')):
        psql(db, f'VACUUM (FULL, ANALYZE) {table}')
    print('已清理历史压测数据并回收表膨胀')


def seed_hcm(scale: float, workdir: Path) -> dict:
    rnd = random.Random(20260101)
    now = datetime.now().replace(microsecond=0)
    dept_rows, pos_rows, emp_rows = [], [], []

    for i in range(int(60 * scale) or 1):
        dept_rows.append(csv(f'perf_dept_{i:03d}', TENANT, 'le_demo', 'dept_demo_hq',
                             f'压测部门{i:02d}', f'PF{i:03d}',
                             f'/dept_demo_hq/perf_dept_{i:03d}/', 2, None, 'ACTIVE', i,
                             now, now, f'CC-PF-{i:03d}'))
    for i in range(int(8 * scale) or 1):
        pos_rows.append(csv(f'perf_pos_{i:02d}', TENANT, f'PF-P{i}', f'压测岗位{i:02d}',
                            'TECH', f'P{5 + i % 3}', 'ACTIVE', now, now))

    dept_ids = [d[0] for d in DEPARTMENTS] + [f'perf_dept_{i:03d}' for i in range(int(60 * scale) or 1)]
    pos_ids = list(POSITIONS) + [f'perf_pos_{i:02d}' for i in range(int(8 * scale) or 1)]
    total = int(10000 * scale)
    for i in range(total):
        name = rnd.choice(SURNAMES) + rnd.choice(GIVEN) + (rnd.choice(GIVEN) if i % 3 == 0 else '')
        hire = date(2015, 1, 1) + timedelta(days=rnd.randint(0, 4200))
        status = 'ACTIVE' if rnd.random() > 0.05 else 'PROBATION'
        dept = rnd.choice(dept_ids)
        emp_rows.append(csv(
            f'perf_emp_{i:06d}', TENANT, f'PF-2026-{i:06d}', name,
            rnd.choice(('男', '女')), f'138{rnd.randint(10000000, 99999999)}',
            f'perf{i:06d}@fenglin.example', f'{rnd.randint(100, 999)}****{rnd.randint(1000, 9999)}',
            date(1975, 1, 1) + timedelta(days=rnd.randint(0, 9000)),
            'le_demo', dept, rnd.choice(pos_ids), 'emp_demo_004', 'FULL_TIME', status, hire, 3,
            None, None, None, None, None, None, None, now, now))

    copy_in('fl_hcm', 'hcm_department',
            ['id', 'tenant_id', 'legal_entity_id', 'parent_id', 'name', 'code', 'path', 'level_no',
             'manager_employee_id', 'status', 'sort_order', 'created_at', 'updated_at', 'cost_center'],
            dept_rows, workdir, 'hcm_department')
    copy_in('fl_hcm', 'hcm_position',
            ['id', 'tenant_id', 'code', 'name', 'job_family', 'job_level', 'status', 'created_at',
             'updated_at'], pos_rows, workdir, 'hcm_position')
    copy_in('fl_hcm', 'hcm_employee',
            ['id', 'tenant_id', 'employee_no', 'name', 'gender', 'mobile', 'email', 'id_card_masked',
             'birth_date', 'legal_entity_id', 'department_id', 'position_id', 'manager_id',
             'employment_type', 'status', 'hire_date', 'probation_months', 'probation_end_date',
             'regularization_date', 'leave_date', 'leave_reason', 'iam_user_id', 'iam_username',
             'iam_status', 'created_at', 'updated_at'], emp_rows, workdir, 'hcm_employee')
    return {'hcm_employee': total, 'hcm_department': len(dept_rows), 'hcm_position': len(pos_rows)}


def seed_workbench(scale: float, workdir: Path) -> dict:
    rnd = random.Random(20260102)
    now = datetime.now().replace(microsecond=0)
    todo_rows, msg_rows = [], []
    todo_total = int(50000 * scale)
    base = now - timedelta(days=180)
    for i in range(todo_total):
        submitted = base + timedelta(minutes=rnd.randint(0, 180 * 24 * 60))
        roll = rnd.random()
        status = 'PENDING' if roll < 0.55 else ('APPROVED' if roll < 0.85 else 'REJECTED')
        todo_rows.append(csv(
            f'perf_td_{i:06d}', TENANT, 'EXPENSE_APPROVAL' if i % 10 < 7 else 'SYSTEM_TASK',
            f'差旅报销审批单 PF-{i:06d}', status,
            rnd.choice(('HIGH', 'MEDIUM', 'LOW')), rnd.random() < 0.4, 'fl-exp', '丰麟云费用',
            rnd.choice(SURNAMES) + rnd.choice(GIVEN), rnd.choice(DEPARTMENTS)[1],
            round(rnd.uniform(200, 60000), 2), 'CNY', f'perf_exp_{i:06d}', f'EXP-PERF-{i:06d}',
            rnd.choice(EXPENSE_CATEGORIES), submitted, submitted + timedelta(days=2),
            f'压测报销单 PF-{i:06d}，申请金额 {rnd.randint(200, 60000)} 元',
            None, None, None, None,
            # 30% 待办不指定审批人，走租户管理员兜底（写场景用于审批吞吐测试）
            ('emp_demo_004' if i % 10 < 7 else None), ('李雷' if i % 10 < 7 else None),
            ('MANAGER' if i % 10 < 7 else None), now, now))
    msg_total = int(50000 * scale)
    for i in range(msg_total):
        created = base + timedelta(minutes=rnd.randint(0, 180 * 24 * 60))
        msg_rows.append(csv(
            f'perf_msg_{i:06d}', TENANT,
            rnd.choice(('APPROVAL', 'SYSTEM', 'ANNOUNCEMENT', 'SECURITY')),
            f'压测站内消息 PF-{i:06d}', f'这是第 {i} 条压测消息正文，用于验证消息分页与未读统计。',
            rnd.choice(('INFO', 'WARN', 'ERROR')), rnd.random() < 0.5,
            '/apps/expense?tab=reports', created, now))

    copy_in('fl_workbench', 'wb_todo',
            ['id', 'tenant_id', 'type', 'title', 'status', 'priority', 'unread', 'source_app_id',
             'source_app_name', 'applicant', 'department', 'amount', 'currency', 'business_id',
             'business_no', 'category', 'submitted_at', 'due_at', 'summary', 'resolved_at',
             'resolution_action', 'resolution_operator', 'resolution_comment', 'approver_id',
             'approver_name', 'approver_source', 'created_at', 'updated_at'],
            todo_rows, workdir, 'wb_todo')
    copy_in('fl_workbench', 'wb_message',
            ['id', 'tenant_id', 'category', 'title', 'body', 'level', 'is_read', 'link',
             'created_at', 'updated_at'], msg_rows, workdir, 'wb_message')
    return {'wb_todo': todo_total, 'wb_message': msg_total}


def seed_expense(scale: float, workdir: Path) -> dict:
    rnd = random.Random(20260103)
    now = datetime.now().replace(microsecond=0)
    rows = []
    total = int(10000 * scale)
    base = now - timedelta(days=200)
    for i in range(total):
        submitted = base + timedelta(minutes=rnd.randint(0, 200 * 24 * 60))
        dept_id, dept_name, cost_center = rnd.choice(DEPARTMENTS)
        roll = rnd.random()
        status = 'SUBMITTED' if roll < 0.4 else ('APPROVED' if roll < 0.8
                                                 else ('DRAFT' if roll < 0.9 else 'REJECTED'))
        rows.append(csv(
            f'perf_exp_{i:06d}', TENANT, f'EXP-PERF-{i:06d}',
            rnd.choice(SURNAMES) + rnd.choice(GIVEN), round(rnd.uniform(100, 80000), 2), 'CNY',
            rnd.choice(EXPENSE_CATEGORIES), status, submitted,
            f'perf_emp_{rnd.randint(0, max(1, int(10000 * scale) - 1)):06d}', dept_id, dept_name,
            cost_center, 'emp_demo_004', '李雷', 'emp_demo_004', '李雷', 'MANAGER'))
    copy_in('fl_expense', 'expense_report',
            ['id', 'tenant_id', 'report_no', 'applicant', 'amount', 'currency', 'category', 'status',
             'submitted_at', 'employee_id', 'department_id', 'department_name', 'cost_center',
             'manager_id', 'manager_name', 'approver_id', 'approver_name', 'approver_source'],
            rows, workdir, 'expense_report')
    return {'expense_report': total}


def seed_fin(scale: float, workdir: Path) -> dict:
    rnd = random.Random(20260104)
    now = datetime.now().replace(microsecond=0)
    # 确保 2026-09 ~ 2026-12 期间存在
    for year, month in ((2026, 9), (2026, 10), (2026, 11), (2026, 12)):
        period_no = f'{year}-{month:02d}'
        start = date(year, month, 1)
        end = date(year + (month // 12), (month % 12) + 1, 1) - timedelta(days=1)
        psql('fl_fin', f"""
            INSERT INTO fin_period (id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                status, created_at, updated_at)
            VALUES ('{TENANT}_p_{period_no}', '{TENANT}', {year}, {month}, '{period_no}',
                '{start}', '{end}', 'OPEN', now(), now())
            ON CONFLICT DO NOTHING
            """)
    accounts = [line.split('|') for line in psql(
        'fl_fin', f"select id, code, name from fin_account where tenant_id = '{TENANT}' "
                  f"order by code").splitlines()]
    debit_accounts = [a for a in accounts if a[1].startswith(('5', '6'))] or accounts
    credit_accounts = [a for a in accounts if a[1].startswith(('2', '1'))] or accounts
    periods = [(f'{TENANT}_p_2026-{m:02d}', f'2026-{m:02d}') for m in (9, 10, 11, 12)]

    voucher_rows, line_rows = [], []
    total = int(20000 * scale)
    for i in range(total):
        period_id, period_no = periods[i % len(periods)]
        month = int(period_no[-2:])
        voucher_date = date(2026, month, rnd.randint(1, 28))
        amount = round(rnd.uniform(100, 500000), 2)
        roll = rnd.random()
        status = 'POSTED' if roll < 0.85 else ('DRAFT' if roll < 0.95 else 'REVIEWED')
        voucher_id = f'perf_vch_{i:06d}'
        voucher_rows.append(csv(
            voucher_id, TENANT, f'记-PERF-{i:06d}', voucher_date, period_id, period_no, status,
            'MANUAL', f'perf_exp_{i:06d}', f'压测凭证 {i:06d}', None, 'CNY', amount, amount,
            'acc_perf', '压测会计',
            None, None, None, None, None, None, None, None, None, None,
            False, now, now))
        debit = rnd.choice(debit_accounts)
        credit = rnd.choice(credit_accounts)
        line_rows.append(csv(f'perf_vcl_{i:06d}_1', TENANT, voucher_id, 1, debit[0], debit[1],
                             debit[2], f'压测凭证 {i:06d} 借方', amount, 0, 'le_demo',
                             rnd.choice(DEPARTMENTS)[1], rnd.choice(DEPARTMENTS)[2], None, now))
        line_rows.append(csv(f'perf_vcl_{i:06d}_2', TENANT, voucher_id, 2, credit[0], credit[1],
                             credit[2], f'压测凭证 {i:06d} 贷方', 0, amount, 'le_demo',
                             None, None, None, now))

    copy_in('fl_fin', 'fin_voucher',
            ['id', 'tenant_id', 'voucher_no', 'voucher_date', 'period_id', 'period_no', 'status',
             'source', 'source_ref', 'summary', 'memo', 'currency', 'total_debit', 'total_credit',
             'created_by', 'created_by_name', 'reviewed_by', 'reviewed_by_name', 'reviewed_at',
             'posted_by', 'posted_by_name', 'posted_at', 'reversed_by', 'reversed_by_name',
             'reversed_at', 'reversal_of', 'cross_period', 'created_at', 'updated_at'],
            voucher_rows, workdir, 'fin_voucher')
    copy_in('fl_fin', 'fin_voucher_line',
            ['id', 'tenant_id', 'voucher_id', 'line_no', 'account_id', 'account_code', 'account_name',
             'summary', 'debit_amount', 'credit_amount', 'aux_legal_entity', 'aux_department',
             'aux_cost_center', 'aux_project', 'created_at'],
            line_rows, workdir, 'fin_voucher_line')
    return {'fin_voucher': total, 'fin_voucher_line': len(line_rows)}


def seed_scm(scale: float, workdir: Path) -> dict:
    rnd = random.Random(20260105)
    now = datetime.now().replace(microsecond=0)
    wh_rows, loc_rows, mat_rows, stock_rows, move_rows = [], [], [], [], []
    warehouses = [f'perf_wh_{i:02d}' for i in range(int(6 * scale) or 1)]
    for i, wh in enumerate(warehouses):
        wh_rows.append(csv(wh, TENANT, f'PWH{i:02d}', f'压测仓{i:02d}', '上海', '王储',
                           'ACTIVE', now, now))
        for j in range(4):
            loc_rows.append(csv(f'{wh}_loc{j}', TENANT, wh, f'A-{j:02d}', f'{j:02d} 货位',
                                'ACTIVE', now, now))
    material_total = int(300 * scale) or 1
    for i in range(material_total):
        mat_rows.append(csv(f'perf_mat_{i:04d}', TENANT, f'PSKU-{i:04d}', f'压测物料{i:04d}',
                            f'规格 {i}', 'PCS', rnd.choice(CATEGORIES), True,
                            rnd.randint(0, 500), 'ACTIVE', now, now))
    locations = [r.split('|') for r in []] or [(wh, f'{wh}_loc{j}') for wh in warehouses
                                               for j in range(4)]
    stock_total = int(2000 * scale) or 1
    for i in range(stock_total):
        mat = f'perf_mat_{i % material_total:04d}'
        wh, loc = locations[i % len(locations)]
        stock_rows.append(csv(f'perf_stk_{i:06d}', TENANT, wh, loc, mat,
                              f'PSKU-{i % material_total:04d}', f'压测物料{i % material_total:04d}',
                              'PCS', f'B{i % 97:03d}', rnd.randint(0, 5000), rnd.randint(0, 100),
                              round(rnd.uniform(5, 500), 2), now, now))
    move_total = int(10000 * scale) or 1
    base = now - timedelta(days=120)
    for i in range(move_total):
        mat_idx = i % material_total
        wh, loc = locations[i % len(locations)]
        qty = round(rnd.uniform(1, 500), 2)
        unit_cost = round(rnd.uniform(5, 500), 2)
        move_rows.append(csv(
            f'perf_mv_{i:06d}', TENANT, rnd.choice(('RECEIPT', 'ISSUE', 'ADJUST')),
            wh, loc, f'perf_mat_{mat_idx:04d}', f'PSKU-{mat_idx:04d}',
            f'压测物料{mat_idx:04d}', 'PCS', f'B{i % 97:03d}', qty, unit_cost,
            round(qty * unit_cost, 2), rnd.randint(0, 5000), 'RECEIPT',
            f'GR-PERF-{i:06d}', '压测员',
            base + timedelta(minutes=rnd.randint(0, 120 * 24 * 60)), None, now))

    copy_in('fl_scm', 'scm_warehouse',
            ['id', 'tenant_id', 'code', 'name', 'address', 'manager', 'status', 'created_at',
             'updated_at'], wh_rows, workdir, 'scm_warehouse')
    copy_in('fl_scm', 'scm_location',
            ['id', 'tenant_id', 'warehouse_id', 'code', 'name', 'status', 'created_at',
             'updated_at'], loc_rows, workdir, 'scm_location')
    copy_in('fl_scm', 'scm_material',
            ['id', 'tenant_id', 'sku', 'name', 'spec', 'unit', 'category', 'batch_managed',
             'safety_stock', 'status', 'created_at', 'updated_at'], mat_rows, workdir, 'scm_material')
    copy_in('fl_scm', 'scm_stock',
            ['id', 'tenant_id', 'warehouse_id', 'location_id', 'material_id', 'material_code',
             'material_name', 'unit', 'batch_no', 'quantity', 'reserved_quantity', 'avg_cost',
             'created_at', 'updated_at'], stock_rows, workdir, 'scm_stock')
    copy_in('fl_scm', 'scm_stock_movement',
            ['id', 'tenant_id', 'movement_type', 'warehouse_id', 'location_id', 'material_id',
             'material_code', 'material_name', 'unit', 'batch_no', 'quantity', 'unit_cost',
             'amount', 'balance_after', 'source_type', 'source_ref', 'operator', 'occurred_at',
             'remark', 'created_at'], move_rows, workdir, 'scm_stock_movement')
    return {'scm_material': len(mat_rows), 'scm_stock': len(stock_rows),
            'scm_stock_movement': len(move_rows)}


def seed_mom(scale: float, workdir: Path) -> dict:
    rnd = random.Random(20260106)
    now = datetime.now().replace(microsecond=0)
    plant = psql('fl_mom', f"select id from mom_plant where tenant_id = '{TENANT}' limit 1")
    mat_rows, bom_rows, bom_line_rows, inv_rows, mps_rows, mps_line_rows = [], [], [], [], [], []

    fg_total = int(200 * scale) or 1
    comp_total = int(600 * scale) or 1
    for i in range(fg_total):
        mat_rows.append(csv(f'perf_mmat_fg_{i:04d}', TENANT, f'PFG-{i:04d}', f'压测成品{i:04d}',
                            f'规格{i}', 'PCS', 'FINISHED', 'MAKE', 'MTS', None, 'MTS',
                            rnd.randint(1, 10), rnd.randint(0, 100), 'ACTIVE', now, now))
    for i in range(comp_total):
        material_type = 'MAKE' if i % 12 == 0 else 'BUY'
        mat_rows.append(csv(f'perf_mmat_cp_{i:04d}', TENANT, f'PCP-{i:04d}', f'压测组件{i:04d}',
                            f'规格{i}', 'PCS', 'COMPONENT', material_type, 'MTS', None, 'MTS',
                            rnd.randint(1, 15), rnd.randint(0, 200), 'ACTIVE', now, now))
    for i in range(fg_total):
        bom_id = f'perf_bom_{i:04d}'
        bom_rows.append(csv(bom_id, TENANT, f'PBOM-{i:04d}', f'perf_mmat_fg_{i:04d}',
                            f'PFG-{i:04d}', f'压测成品{i:04d}', 1, 'RELEASED', 1, plant,
                            date(2026, 1, 1), None, f'压测成品 BOM {i:04d}', 'acc_perf', 'acc_perf',
                            now, now, now))
        for j in range(5):
            comp_idx = (i * 5 + j) % comp_total
            bom_line_rows.append(csv(
                f'perf_bline_{i:04d}_{j}', TENANT, bom_id, j + 1,
                f'perf_mmat_cp_{comp_idx:04d}', f'PCP-{comp_idx:04d}', f'压测组件{comp_idx:04d}',
                'PCS', round(rnd.uniform(1, 5), 2), 0, None, 0, None, now, now))
    # 部分组件本身是 MAKE，做二级 BOM 展开
    for i in range(0, comp_total, 12):
        bom_id = f'perf_bom_cp_{i:04d}'
        bom_rows.append(csv(bom_id, TENANT, f'PBOMC-{i:04d}', f'perf_mmat_cp_{i:04d}',
                            f'PCP-{i:04d}', f'压测组件{i:04d}', 1, 'RELEASED', 1, plant,
                            date(2026, 1, 1), None, f'压测组件 BOM {i:04d}', 'acc_perf', 'acc_perf',
                            now, now, now))
        for j in range(3):
            comp_idx = (i + j + 1) % comp_total
            bom_line_rows.append(csv(
                f'perf_bline_cp_{i:04d}_{j}', TENANT, bom_id, j + 1,
                f'perf_mmat_cp_{comp_idx:04d}', f'PCP-{comp_idx:04d}', f'压测组件{comp_idx:04d}',
                'PCS', round(rnd.uniform(1, 3), 2), 0, None, 0, None, now, now))
    for i in range(comp_total):
        inv_rows.append(csv(f'perf_inv_cp_{i:04d}', TENANT, f'perf_mmat_cp_{i:04d}',
                            f'PCP-{i:04d}', plant, None, rnd.randint(0, 500),
                            rnd.randint(0, 100), 0, now))
    for i in range(fg_total):
        inv_rows.append(csv(f'perf_inv_fg_{i:04d}', TENANT, f'perf_mmat_fg_{i:04d}',
                            f'PFG-{i:04d}', plant, None, rnd.randint(0, 100), 0, 0, now))

    mps_total = 3
    line_total = int(1000 * scale) or 1
    for i in range(mps_total):
        mps_id = f'perf_mps_{i:03d}'
        mps_rows.append(csv(mps_id, TENANT, f'PMPS-2026-{i:04d}', f'压测主生产计划 {i}',
                            plant, '2026-12', 'RELEASED', '压测用', 'acc_perf', 'acc_perf',
                            now, now, now))
    for i in range(line_total):
        mps_id = f'perf_mps_{i % mps_total:03d}'
        fg_idx = i % fg_total
        mps_line_rows.append(csv(f'perf_mpsl_{i:06d}', TENANT, mps_id, i + 1,
                                 f'perf_mmat_fg_{fg_idx:04d}', f'PFG-{fg_idx:04d}',
                                 f'压测成品{fg_idx:04d}', 'PCS',
                                 date(2027, 1, 1) + timedelta(days=i % 60),
                                 rnd.randint(10, 500), 1, 'PLANNED', None))

    copy_in('fl_mom', 'mom_material',
            ['id', 'tenant_id', 'code', 'name', 'spec', 'unit', 'category', 'material_type',
             'source_type', 'scm_material_id', 'planning_strategy', 'lead_days', 'safety_stock',
             'status', 'created_at', 'updated_at'], mat_rows, workdir, 'mom_material')
    copy_in('fl_mom', 'mom_bom',
            ['id', 'tenant_id', 'bom_no', 'material_id', 'material_code', 'material_name', 'version',
             'status', 'base_qty', 'plant_id', 'effective_from', 'effective_to', 'description',
             'created_by', 'released_by', 'released_at', 'created_at', 'updated_at'],
            bom_rows, workdir, 'mom_bom')
    copy_in('fl_mom', 'mom_bom_line',
            ['id', 'tenant_id', 'bom_id', 'line_no', 'component_material_id', 'component_code',
             'component_name', 'unit', 'quantity', 'loss_rate', 'substitute_group',
             'substitute_rank', 'remark', 'created_at', 'updated_at'],
            bom_line_rows, workdir, 'mom_bom_line')
    copy_in('fl_mom', 'mom_inventory',
            ['id', 'tenant_id', 'material_id', 'material_code', 'plant_id', 'warehouse_id',
             'on_hand_qty', 'in_transit_qty', 'safety_stock', 'updated_at'],
            inv_rows, workdir, 'mom_inventory')
    copy_in('fl_mom', 'mom_mps',
            ['id', 'tenant_id', 'mps_no', 'name', 'plant_id', 'period', 'status', 'remark',
             'created_by', 'released_by', 'released_at', 'created_at', 'updated_at'],
            mps_rows, workdir, 'mom_mps')
    copy_in('fl_mom', 'mom_mps_line',
            ['id', 'tenant_id', 'mps_id', 'line_no', 'material_id', 'material_code', 'material_name',
             'unit', 'demand_date', 'quantity', 'priority', 'status', 'remark'],
            mps_line_rows, workdir, 'mom_mps_line')
    return {'mom_material': len(mat_rows), 'mom_bom': len(bom_rows),
            'mom_bom_line': len(bom_line_rows), 'mom_inventory': len(inv_rows),
            'mom_mps': len(mps_rows), 'mom_mps_line': len(mps_line_rows)}


def seed_bi(scale: float, workdir: Path) -> dict:
    rnd = random.Random(20260107)
    now = datetime.now().replace(microsecond=0)
    datasets = [row.split('|') for row in psql(
        'fl_bi', f"select id, code from bi_dataset where tenant_id = '{TENANT}'").splitlines()]
    order_ds = next((d[0] for d in datasets if d[1] == 'ds_order_revenue'), None)
    if not order_ds:
        return {'bi_dataset_row': 0}
    rows = []
    total = int(12000 * scale)
    for i in range(total):
        period = f'2026-{(i % 12) + 1:02d}'
        revenue = round(rnd.uniform(100000, 2000000), 2)
        cost = round(revenue * rnd.uniform(0.4, 0.8), 2)
        payload = json.dumps({
            'period': period,
            'region': rnd.choice(REGIONS),
            'channel': rnd.choice(CHANNELS),
            'product_category': rnd.choice(CATEGORIES),
            'order_count': rnd.randint(10, 500),
            'revenue_amount': revenue,
            'cost_amount': cost,
            'gross_profit_amount': round(revenue - cost, 2),
            'customer_count': rnd.randint(5, 200),
        }, ensure_ascii=False)
        rows.append(csv(f'perf_bir_{i:06d}', TENANT, order_ds, 100 + i, payload,
                        'etl-perf', now, now))
    copy_in('fl_bi', 'bi_dataset_row',
            ['id', 'tenant_id', 'dataset_id', 'row_no', 'row_json', 'sync_batch', 'synced_at',
             'created_at'], rows, workdir, 'bi_dataset_row')
    psql('fl_bi', f"UPDATE bi_dataset SET row_count = (SELECT COUNT(*) FROM bi_dataset_row "
                  f"WHERE tenant_id = '{TENANT}' AND dataset_id = '{order_ds}'), "
                  f"updated_at = now() WHERE id = '{order_ds}'")
    return {'bi_dataset_row': total}


def seed_ai(scale: float, workdir: Path) -> dict:
    """把预测序列补齐到 36 期，覆盖 12 个主体，使线性回归与回测样本有足够历史。"""
    now = datetime.now().replace(microsecond=0)
    subjects = []
    for i, region in enumerate(REGIONS):
        subjects.append(('SALES', 'REGION', f'rg_perf_{i:02d}', region))
    for i, channel in enumerate(CHANNELS):
        subjects.append(('SALES', 'CHANNEL', f'ch_perf_{i:02d}', channel))
    for i in range(2):
        subjects.append(('REVENUE', 'COMPANY', f'co_perf_{i:02d}', f'压测公司{i}'))
    for i in range(2):
        subjects.append(('CASHFLOW', 'COMPANY', f'cf_perf_{i:02d}', f'压测现金流{i}'))

    rows = []
    for series_type, subject_type, subject_id, subject_name in subjects:
        # 用字符编码求和做种子，保证跨进程可复现（不使用随机化的内置 hash）
        seed = sum(ord(ch) for ch in subject_id)
        value = random.Random(seed).uniform(500000, 5000000)
        for m in range(36):
            year = 2024 + m // 12
            month = m % 12 + 1
            value = value * (1 + 0.02 + (0.05 if month in (3, 6, 9, 12) else 0))
            rows.append(csv(f'perf_obs_{series_type}_{subject_id}_{year}-{month:02d}', TENANT,
                            series_type, subject_type, subject_id, subject_name,
                            f'{year}-{month:02d}', round(value, 2), 'CNY', 'BI', now, now))
    copy_in('fl_ai', 'ai_observation',
            ['id', 'tenant_id', 'series_type', 'subject_type', 'subject_id', 'subject_name',
             'period', 'actual_value', 'currency', 'source_domain', 'synced_at', 'created_at'],
            rows, workdir, 'ai_observation')
    return {'ai_observation': len(rows)}


def row_counts() -> dict[str, int]:
    checks = {
        'hcm_employee': ('fl_hcm', "select count(*) from hcm_employee where id like 'perf%'"),
        'wb_todo': ('fl_workbench', "select count(*) from wb_todo where id like 'perf%'"),
        'wb_message': ('fl_workbench', "select count(*) from wb_message where id like 'perf%'"),
        'expense_report': ('fl_expense',
                           "select count(*) from expense_report where id like 'perf%'"),
        'fin_voucher': ('fl_fin', "select count(*) from fin_voucher where id like 'perf%'"),
        'fin_voucher_line': ('fl_fin',
                             "select count(*) from fin_voucher_line where id like 'perf%'"),
        'scm_stock_movement': ('fl_scm',
                               "select count(*) from scm_stock_movement where id like 'perf%'"),
        'bi_dataset_row': ('fl_bi', "select count(*) from bi_dataset_row where id like 'perf%'"),
        'ai_observation': ('fl_ai', "select count(*) from ai_observation where id like 'perf%'"),
    }
    return {name: int(psql(db, sql)) for name, (db, sql) in checks.items()}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--scale', type=float, default=1.0)
    parser.add_argument('--reset', action='store_true')
    parser.add_argument('--out', default='docs/perf/results/seed-summary.json')
    args = parser.parse_args()

    root = Path(__file__).resolve().parents[2]
    started = time.perf_counter()
    size_before = db_sizes()
    with tempfile.TemporaryDirectory() as tmp:
        workdir = Path(tmp)
        if args.reset:
            reset(workdir)
        timings = {}
        summary = {}
        for name, fn in (('hcm', seed_hcm), ('workbench', seed_workbench),
                         ('expense', seed_expense), ('fin', seed_fin), ('scm', seed_scm),
                         ('mom', seed_mom), ('bi', seed_bi), ('ai', seed_ai)):
            t0 = time.perf_counter()
            result = fn(args.scale, workdir)
            elapsed = time.perf_counter() - t0
            timings[name] = round(elapsed, 3)
            summary.update(result)
            print(f'  ✓ {name:<10} {elapsed:7.1f}s  {result}')
    total_elapsed = time.perf_counter() - started
    size_after = db_sizes()
    counts = row_counts()

    manifest = {
        'generatedAt': datetime.now().isoformat(timespec='seconds'),
        'scale': args.scale,
        'seedTimingsSeconds': timings,
        'totalSeconds': round(total_elapsed, 3),
        'insertedRows': summary,
        'seedRowCounts': counts,
        'databaseSizeBefore': size_before,
        'databaseSizeAfter': size_after,
    }
    out = root / args.out
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(f'\n造数完成：{total_elapsed:.1f}s，明细见 {out}')
    for db, size in size_after.items():
        print(f'  {db:<14} {size_before.get(db, "-"):>9} → {size}')
    return 0


if __name__ == '__main__':
    sys.exit(main())
