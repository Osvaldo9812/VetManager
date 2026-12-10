"""Read-only OSV lookup of resolved public Maven coordinates; no credentials or source sent."""
import json, re, urllib.request, datetime
from pathlib import Path
root=Path(__file__).resolve().parents[2]
packages=[]
for line in (root/'backend/target/phase30-dependencies.txt').read_text(encoding='utf-8-sig').splitlines():
    parts=re.sub(r'\x1b\[[0-9;]*m','',line).strip().split(' -- ')[0].split(':')
    if len(parts)>=5 and parts[-1] in ('compile','runtime','test','provided','system'):
        packages.append({'name':parts[0]+':'+parts[1],'version':parts[-2],'scope':parts[-1]})
if not packages: raise RuntimeError('No resolved Maven dependencies')
findings=[]
for start in range(0,len(packages),100):
    batch=packages[start:start+100]
    payload={'queries':[{'package':{'ecosystem':'Maven','name':p['name']},'version':p['version']} for p in batch]}
    request=urllib.request.Request('https://api.osv.dev/v1/querybatch',data=json.dumps(payload).encode(),headers={'Content-Type':'application/json'})
    with urllib.request.urlopen(request,timeout=45) as response: results=json.load(response)['results']
    if len(results)!=len(batch): raise RuntimeError('Incomplete OSV response')
    for package,result in zip(batch,results):
        if result.get('vulns'): findings.append({**package,'advisories':result['vulns']})
out=root/'docs/security/phase30';out.mkdir(parents=True,exist_ok=True)
report={'checkedAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'source':'https://api.osv.dev/v1/querybatch','packages':packages,'findings':findings,'limitations':'Known version advisories only; no reachability proof, zero-days or server/OS scan.'}
(out/'maven-osv.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
print(json.dumps({'packages':len(packages),'affectedPackages':len(findings),'findings':findings},indent=2))
