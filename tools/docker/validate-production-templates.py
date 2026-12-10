"""Local syntax/model checks only: no up/start/migrate, DNS change, ACME or remote SSH."""
import json,os,subprocess,datetime
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
output=ROOT/'output/production';output.mkdir(parents=True,exist_ok=True)
checks=[]
def run(command,expect_ok=True):
 result=subprocess.run(command,cwd=ROOT,capture_output=True,text=True,encoding='utf-8',errors='replace',timeout=60)
 if expect_ok and result.returncode:raise RuntimeError('Local syntax validation failed: '+command[-1]+'; no deployment executed; '+result.stderr[-1200:])
 return result
endpoint=run(['docker','context','inspect','--format','{{.Endpoints.docker.Host}}']).stdout.strip()
if not endpoint.startswith(('npipe://','unix://')):raise RuntimeError('Remote Docker context refused: local-only validation')
if os.environ.get('DOCKER_HOST') and not os.environ['DOCKER_HOST'].startswith(('npipe://','unix://')):raise RuntimeError('Remote DOCKER_HOST refused')
base=ROOT/'docker-compose.yml';overlay=ROOT/'infra/production/compose.production.yml';acme=ROOT/'infra/production/compose.acme-bootstrap.yml'
values={'COMPOSE_PROJECT_NAME':'vetmanager32-syntax-only','SECRETS_DIR':str(output/'nonexistent-secrets'),'VET_DB_NAME':'vetmanager','VET_ORIGIN':'https://vet.example.com','VET_BOOTSTRAP_LOGIN':'syntax-only','VET_NGINX_CONFIG':str(ROOT/'infra/production/nginx.production.conf.example'),'VET_ACME_BOOTSTRAP_CONFIG':str(ROOT/'infra/production/nginx.acme-bootstrap.conf.example'),'VET_ACME_DIR':str(output/'acme-not-started')}
for name in ['BACKEND','FRONTEND','PROXY']:values['VET_'+name+'_IMAGE']='registry.example.com/syntax/'+name.lower()+'@sha256:'+'0'*64
# Fake digest references are never pulled or used to execute containers.
env=output/'validation.env';env.write_text(''.join(k+'='+v.replace('\\','/')+'\n' for k,v in values.items()),encoding='utf-8')
compose=['docker','compose','--profile','tools','--env-file',str(env),'-f',str(base),'-f',str(overlay)]
model=json.loads(run(compose+['config','--format','json']).stdout)
services=model['services'];assert set(str(p['published']) for p in services['proxy']['ports'])=={'80','443'}
for name in ['mysql','backend','frontend']:assert not services[name].get('ports')
for name in ['backend','frontend','proxy']:
 assert not services[name].get('build');assert '@sha256:' in services[name]['image']
assert services['migrate']['image']==services['backend']['image']==services['bootstrap']['image']
assert services['backend']['environment']['SPRING_FLYWAY_ENABLED']=='false'
checks.append({'check':'Compose production merge: 80/443 only, no DB/backend publication, no server builds, same backend jobs','passed':True})
bootstrap=json.loads(run(compose+['-f',str(acme),'config','--format','json']).stdout)['services']['proxy']
assert set(str(p['published']) for p in bootstrap['ports'])=={'80'}
assert not bootstrap.get('secrets') and not bootstrap.get('depends_on')
checks.append({'check':'ACME bootstrap: HTTP only, no TLS secrets or app dependencies','passed':True})
# Empty image variables must fail instead of selecting local/dev defaults.
missing=output/'missing-release.env';missing.write_text(''.join(k+'='+v.replace('\\','/')+'\n' for k,v in values.items() if not k.endswith('_IMAGE')),encoding='utf-8')
missing_env=dict(os.environ)
for key in list(missing_env):
 if key in ('VET_BACKEND_IMAGE','VET_FRONTEND_IMAGE','VET_PROXY_IMAGE'):missing_env.pop(key)
result=subprocess.run(['docker','compose','--env-file',str(missing),'-f',str(base),'-f',str(overlay),'config','--quiet'],cwd=ROOT,env=missing_env,capture_output=True,timeout=60)
assert result.returncode!=0
checks.append({'check':'Missing approved image references fail closed','passed':True})
for script in sorted((ROOT/'infra/production/scripts').glob('*.sh')):
 assert b'\r\n' not in script.read_bytes(), 'Linux script must use LF: '+script.name
 run(['docker','run','--rm','--pull=never','--network','none','--read-only','--cap-drop','ALL','--security-opt','no-new-privileges','--mount','type=bind,source='+str(script)+',target=/check.sh,readonly','--entrypoint','bash','vetmanager/backend:phase31','-n','/check.sh'])
 checks.append({'check':'Bash syntax only: '+script.name,'passed':True})
# Reuse localhost laboratory PEMs ONLY as syntax fixtures; not production certificates.
lab=ROOT/'output/docker/phase31.env'
if not lab.exists():raise RuntimeError('Phase31 local certificate fixtures missing; Nginx syntax not certified')
local=dict(line.split('=',1) for line in lab.read_text(encoding='utf-8-sig').splitlines() if line and not line.startswith('#'))
secrets=Path(local['SECRETS_DIR'])
for name in ['nginx.production.conf.example','nginx.acme-bootstrap.conf.example']:
 command=['docker','run','--rm','--pull=never','--network','none','--read-only','--user','101:101','--cap-drop','ALL','--security-opt','no-new-privileges','--tmpfs','/tmp:rw,noexec,nosuid,size=32m,uid=101,gid=101','--mount','type=bind,source='+str(ROOT/'infra/production'/name)+',target=/etc/nginx/nginx.conf,readonly']
 for source,target in [('tls.crt','tls_certificate'),('tls.key','tls_private_key')]:command+=['--mount','type=bind,source='+str(secrets/source)+',target=/run/secrets/'+target+',readonly']
 command+=['--entrypoint','nginx','vetmanager/proxy:phase31','-t'];run(command)
 checks.append({'check':'Nginx syntax only: '+name,'passed':True})
report={'verifiedAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'checks':checks,'realDeployment':False,'serverConnections':False,'dnsChanges':False,'certificateIssuance':False,'migrationsExecuted':False,'backupProviderTested':False,'systemdRuntimeTested':False,'limitations':'Local cached phase31 images, no network/ports, nginx -t and bash -n only; dummy registry references used for model validation. This does not prove Ubuntu/DNS/TLS/offsite restoration.'}
p=ROOT/'docs/deployment/production/validacion-local.json';p.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
print(json.dumps({'passed':len(checks),'realDeployment':False,'productionOrExternalChanges':False},indent=2))
