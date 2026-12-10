"""Small redacted heuristic review, not a secret-scanning certification or a Git-history scan."""
import re,json,datetime
from pathlib import Path
root=Path(__file__).resolve().parents[2]
rules={'private_key':re.compile(r'-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----'),'jwt_literal':re.compile(r'eyJ[A-Za-z0-9_-]{16,}\.eyJ[A-Za-z0-9_-]{16,}\.[A-Za-z0-9_-]{16,}'),'literal_config_secret':re.compile(r'(?im)^\s*(?:password|secret|api[-_]key)\s*:\s*[\"\']?(?!\$\{|[\"\']?\s*$)[A-Za-z0-9+/=_-]{12,}')}
files=[p for folder in ['backend/src/main','frontend/src'] for p in (root/folder).rglob('*') if p.is_file() and p.suffix in {'.java','.yml','.yaml','.ts','.html','.json'}]
findings=[]
for p in files:
 text=p.read_text(encoding='utf-8-sig')
 for kind,pattern in rules.items():
  for match in pattern.finditer(text):findings.append({'file':p.relative_to(root).as_posix(),'line':text[:match.start()].count('\n')+1,'rule':kind,'value':'REDACTED'})
output=root/'docs/security/phase30/workspace-scan.json';output.write_text(json.dumps({'checkedAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'files':len(files),'findings':findings,'limitations':'Heuristic production source scan only. No Git history, environment, deployment, binaries or proof that secrets are absent.'},indent=2)+'\n',encoding='utf-8')
print(json.dumps({'files':len(files),'findings':findings}));raise SystemExit(bool(findings))
