#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""审批单「值域翻译」配置体检工具。

背景：审批详情里 dataType=DICT / ENTITY 的业务点，必须在 form_schema 里配 valueSource，
      ApprovalContextServiceImpl.decorateDisplayValues 才会把编码翻译成中文。
      漏配（或字典被删、指向不存在的字典类型）会让审批单直接显示 PROJECT / 1 / ACTIVE 这类编码。
      本工具扫描线上全量场景，把「会显示编码」的风险点一次性揪出来，避免靠用户截图才发现。

体检项：
  A. DICT/ENTITY 业务点缺 valueSource —— 且被审批页面直接展示（高危，会在审批单显示编码）
  B. valueSource 指向的字典类型不存在 / 字典项为空 —— 配了也翻译不出来（高危）
  C. valueSource 指向的实体(appCode/table/valueField/labelField)不全 —— 主数据翻译失效（高危）
  D. DICT/ENTITY 业务点缺 valueSource 但页面未直接展示 —— 提示级（业务方可能提交时已翻译成中文名）

数据获取：默认通过 ssh polaris_106 在 blob-mysql 容器内只读查询 settings 库；
         可用 --offline 从本地 TSV 文件读取（便于离线分析 / 复核）。

用法：
  # 在线体检（需能 ssh polaris_106）
  python value_source_audit.py
  # 离线复核（TSV 列：biz_type<TAB>json）
  python value_source_audit.py --offline --dir /path/to/dump
  # 输出 JSON（供 CI / 钉钉机器人消费）
  python value_source_audit.py --json

只读工具，不写任何库；补配请按报告结论人工编写 SQL（参见 deploy/sql/290*）。
"""
import argparse
import json
import os
import subprocess
import sys
import tempfile

SSH_HOST = 'polaris_106'

# 在线查询：三条只读 SQL，输出 TAB 分隔（biz_type<TAB>json / code<TAB>count）
SQL_SCENES = 'SELECT biz_type, form_schema FROM settings.cfg_biz_scene WHERE deleted=0 AND form_schema IS NOT NULL AND form_schema<>"";'
SQL_PAGES = ('SELECT t.biz_type, p.config FROM settings.cfg_approval_page p '
             'JOIN settings.cfg_approval_template t ON t.id=p.template_id AND t.deleted=0 '
             'WHERE p.deleted=0 AND p.view="APPROVAL";')
SQL_DICTS = 'SELECT code, (SELECT COUNT(*) FROM settings.cfg_dict_item i WHERE i.type_code=d.code AND i.deleted=0) FROM settings.cfg_dict_type d WHERE d.deleted=0;'


def jload(s):
    try:
        return json.loads(s)
    except Exception:
        return None


def load_tsv(path):
    out = {}
    with open(path, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if '\t' not in line:
                continue
            k, v = line.split('\t', 1)
            out[k] = v
    return out


def fetch_online(workdir):
    """通过 ssh 在容器内只读查询，落三个 TSV 到 workdir。"""
    def q(sql, outname):
        remote = (
            'PW=$(docker inspect blob-mysql --format "{{json .Config.Env}}" '
            '| grep -o "MYSQL_ROOT_PASSWORD=[^\\"]*" | head -1 | cut -d= -f2); '
            'docker exec -i -e MYSQL_PWD="$PW" blob-mysql mysql '
            "--default-character-set=utf8mb4 -uroot -N -B -e '%s'" % sql
        )
        p = subprocess.run(['ssh', SSH_HOST, remote], capture_output=True, text=True)
        if p.returncode != 0:
            raise RuntimeError('ssh 查询失败: %s' % p.stderr.strip())
        with open(os.path.join(workdir, outname), 'w', encoding='utf-8') as f:
            f.write(p.stdout)
    q(SQL_SCENES, 'scenes.tsv')
    q(SQL_PAGES, 'pages.tsv')
    q(SQL_DICTS, 'dicts.tsv')


def page_fields(cfg_s):
    """页面字段 key -> (format, source, label)，含 tableColumns。"""
    cfg = jload(cfg_s)
    keys = {}
    if not isinstance(cfg, dict):
        return keys
    for sec in cfg.get('sections', []) or []:
        for fld in sec.get('fields', []) or []:
            if not isinstance(fld, dict):
                continue
            key = fld.get('key', '')
            fmt = fld.get('format', '')
            src = fld.get('source', '')
            if key:
                keys[key] = (fmt, src, fld.get('label', ''))
            for c in (fld.get('tableColumns') or []):
                if isinstance(c, dict) and c.get('key'):
                    keys[c['key']] = (c.get('format', fmt), 'TABLE-COL', c.get('label', ''))
    return keys


def vs_is_complete(vs):
    """valueSource 是否配全。"""
    if not isinstance(vs, dict):
        return False
    kind = str(vs.get('kind', '')).upper()
    if kind == 'DICT':
        return bool(vs.get('dictType'))
    if kind == 'ENTITY':
        e = vs.get('entity')
        return isinstance(e, dict) and all(e.get(k) for k in ('appCode', 'table', 'valueField', 'labelField'))
    return False


def audit(workdir):
    scenes = load_tsv(os.path.join(workdir, 'scenes.tsv'))
    pages = load_tsv(os.path.join(workdir, 'pages.tsv'))
    dicts = load_tsv(os.path.join(workdir, 'dicts.tsv'))

    findings = {'A': [], 'B': [], 'C': [], 'D': []}

    for biz, fs in scenes.items():
        points = jload(fs)
        if not isinstance(points, list):
            continue
        pf = page_fields(pages.get(biz)) if biz in pages else {}
        for p in points:
            if not isinstance(p, dict):
                continue
            code = p.get('code', '')
            name = p.get('name', '')
            dt = str(p.get('dataType', '')).upper()
            if dt not in ('DICT', 'ENTITY') or not code:
                continue
            vs = p.get('valueSource')

            # 页面是否直接展示该 code（FORM key=code / TABLE key=*.code）
            hit_key = None
            if code in pf:
                hit_key = code
            else:
                for k in pf:
                    if k.endswith('.' + code):
                        hit_key = k
                        break

            if not vs_is_complete(vs):
                item = {'bizType': biz, 'code': code, 'name': name, 'dataType': dt,
                        'pageKey': hit_key, 'format': pf.get(hit_key, ('', '', ''))[0] if hit_key else ''}
                if hit_key:
                    findings['A'].append(item)   # 缺配 + 被展示 = 会显示编码
                else:
                    findings['D'].append(item)   # 缺配但未展示
                continue

            # 已配 valueSource：校验指向是否有效
            kind = str(vs.get('kind', '')).upper()
            if kind == 'DICT':
                dtype = vs.get('dictType')
                if dtype not in dicts or int(dicts.get(dtype, '0') or 0) == 0:
                    findings['B'].append({'bizType': biz, 'code': code, 'name': name,
                                          'dictType': dtype, 'reason': '字典类型不存在或无字典项'})
            # ENTITY 完整性已在 vs_is_complete 覆盖；实体是否真有数据需跨库，代价高，这里只校验配置形态

    return findings


def report(findings, as_json=False):
    A, B, C, D = findings['A'], findings['B'], findings['C'], findings['D']
    if as_json:
        print(json.dumps(findings, ensure_ascii=False, indent=2))
        return

    def section(title, rows, cols, note=''):
        print('\n=== %s (%d) ===' % (title, len(rows)))
        if note:
            print('# ' + note)
        if not rows:
            print('  （无）')
            return
        print('  ' + ' | '.join(cols))
        for r in rows:
            print('  ' + ' | '.join(str(r.get(c, '')) for c in cols))

    section('A 高危：审批页面直接展示但未配 valueSource（会显示编码）', A,
            ['bizType', 'code', 'name', 'dataType', 'pageKey', 'format'],
            '需在 form_schema 给该业务点补 valueSource，或页面改展示已翻译的 Name 字段')
    section('B 高危：valueSource 指向的字典不存在/无字典项', B,
            ['bizType', 'code', 'name', 'dictType', 'reason'],
            '补建字典类型与字典项（参见 deploy/sql/290-dept-leader-orgtype-dict.sql）')
    section('C 高危：valueSource 实体配置不全', C,
            ['bizType', 'code', 'name', 'reason'])
    section('D 提示：DICT/ENTITY 未配 valueSource，但页面未直接展示', D,
            ['bizType', 'code', 'name', 'dataType'],
            '确认业务方提交时是否已翻译成中文名；若审批单出现编码再补配')

    risk = len(A) + len(B) + len(C)
    print('\n结论：高危 %d 项，提示 %d 项。%s' % (
        risk, len(D), '审批单值域翻译配置健康。' if risk == 0 else '请按上述高危项补配。'))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--offline', action='store_true', help='从本地目录读 TSV 而非 ssh 拉取')
    ap.add_argument('--dir', help='离线模式的数据目录（需含 scenes.tsv/pages.tsv/dicts.tsv）')
    ap.add_argument('--json', action='store_true', help='以 JSON 输出')
    ap.add_argument('--keep', action='store_true', help='保留临时数据文件（便于复核）')
    args = ap.parse_args()

    if args.offline:
        workdir = args.dir
        if not workdir or not os.path.isdir(workdir):
            print('离线模式需 --dir 指向含 scenes.tsv/pages.tsv/dicts.tsv 的目录', file=sys.stderr)
            sys.exit(2)
    else:
        workdir = tempfile.mkdtemp(prefix='vs-audit-')
        try:
            fetch_online(workdir)
        except Exception as e:
            print('在线拉取失败：%s' % e, file=sys.stderr)
            sys.exit(1)
        if not args.keep:
            pass  # 报告后由 finally 清理

    findings = audit(workdir)
    report(findings, args.json)

    if not args.offline and not args.keep:
        for n in ('scenes.tsv', 'pages.tsv', 'dicts.tsv'):
            try:
                os.remove(os.path.join(workdir, n))
            except OSError:
                pass
        try:
            os.rmdir(workdir)
        except OSError:
            pass


if __name__ == '__main__':
    main()
