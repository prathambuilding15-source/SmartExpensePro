import sys, re, os
sys.path.insert(0, os.path.dirname(__file__))
from strings_table import T
res = sys.argv[1]
used = set(open(sys.argv[2]).read().split())
rows = {}
for line in T.strip().splitlines():
    parts = line.split('|')
    assert len(parts) == 4, line
    k, en, hi, gu = parts
    assert k not in rows, "dup " + k
    rows[k] = (en, hi, gu)
missing = sorted(used - set(rows)); unused = sorted(set(rows) - used)
print("missing:", missing); print("unused:", unused)
def esc(s):
    s = s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace("'", "\\'").replace('"', '\\"')
    if s.startswith('@') or s.startswith('?'): s = '\\' + s
    return s
def check_args(k, vals):
    sig = [sorted(re.findall(r'%\d\$[sd]', v)) for v in vals]
    assert all(x == sig[0] for x in sig), (k, sig)
    for v in vals:
        if re.search(r'%(?!\d\$[sd]|%)', v.replace('%%','')): raise SystemExit("bad percent in " + k)
        if '%%' in v and not sig[0]: raise SystemExit("%% without args in " + k)
for idx, folder in enumerate(['values', 'values-hi', 'values-gu']):
    os.makedirs(os.path.join(res, folder), exist_ok=True)
    out = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    for k in sorted(rows):
        vals = rows[k]; check_args(k, vals)
        attr = ' translatable="false"' if (idx == 0 and k == 'app_name') else ''
        if idx > 0 and k == 'app_name': continue
        out.append(f'    <string name="{k}"{attr}>{esc(vals[idx])}</string>')
    out.append('</resources>')
    open(os.path.join(res, folder, 'strings.xml'), 'w', encoding='utf-8').write('\n'.join(out) + '\n')
print("written", len(rows))
