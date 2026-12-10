"""Destructive-to-containers only in a generated vetmanager31-* LAB. Never deletes a volume/database."""
import argparse,json,subprocess,ssl,uuid,urllib.request,urllib.parse,http.cookiejar,datetime
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
parser=argparse.ArgumentParser();parser.add_argument('--env-file',required=True);args=parser.parse_args()
env_path=Path(args.env_file).resolve();values={}
for line in env_path.read_text(encoding='utf-8-sig').splitlines():
 if line and not line.startswith('#'):k,v=line.split('=',1);values[k]=v
project=values.get('COMPOSE_PROJECT_NAME','')
if not project.startswith('vetmanager31-') or not env_path.is_relative_to(ROOT/'output/docker'):
 raise SystemExit('Only a generated lab env in output/docker with project vetmanager31-* is accepted')
base=values['VET_ORIGIN'];url=urllib.parse.urlparse(base)
if url.scheme!='https' or url.hostname not in ('localhost','127.0.0.1'):raise SystemExit('Lab HTTPS loopback only')
compose=['docker','compose','--env-file',str(env_path)]
results=[]
def check(ok,label):
 if not ok:raise RuntimeError(label)
def run(arguments,data=None,allow_failure=False):
 r=subprocess.run(arguments,cwd=ROOT,input=data,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=300)
 if not allow_failure and r.returncode:raise RuntimeError('Command failed: '+arguments[0]+' '+arguments[1]+' (output retained locally, not credentials)')
 return r
def dc(*arguments,data=None):return run(compose+list(arguments),data).stdout
def case(label):results.append({'case':label,'passed':True});print('PASS '+label,flush=True)
def inspect_service(service):return json.loads(run(['docker','inspect',dc('ps','-q',service).decode().strip()]).stdout)[0]
context=ssl._create_unverified_context() # only the explicitly checked loopback LAB URL
opener=urllib.request.build_opener(urllib.request.HTTPSHandler(context=context),urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
token=None
current_login=values['VET_BOOTSTRAP_LOGIN']
current_password=(Path(values['SECRETS_DIR'])/'bootstrap_password').read_text(encoding='utf-8').strip()
def api(path,method='GET',payload=None,extra=None):
 headers={'Origin':base,'X-Branch-Id':'1',**(extra or {})}
 if token:headers['Authorization']='Bearer '+token
 if payload is not None:headers['Content-Type']='application/json'
 request=urllib.request.Request(base+'/api/v1'+path,data=None if payload is None else json.dumps(payload).encode(),headers=headers,method=method)
 with opener.open(request,timeout=30) as response:return json.load(response)
def login(name=None,password=None):
 global token,current_login,current_password
 if name is not None:current_login,current_password=name,password
 token=None;csrf=api('/auth/csrf')['token']
 token=api('/auth/login','POST',{'login':current_login,'password':current_password},{'X-XSRF-TOKEN':csrf})['accessToken']
def root_sql(sql):
 return dc('exec','-T','mysql','sh','-c','export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; exec mysql --protocol=socket -uroot --default-character-set=utf8mb4 -N',data=sql.encode('utf-8'))
check(api('/health/readiness')['status']=='UP','Readiness failed')
with opener.open(base+'/propietarios/nuevo',timeout=20) as response:
 html=response.read();check(response.status==200 and b'<vet-root' in html,'SPA deep link');check(response.headers.get('X-Frame-Options')=='DENY','Proxy headers');check(b'Content-Security-Policy' in html,'Production CSP')
case('HTTPS reverse proxy, readiness and SPA deep link')
states={s:inspect_service(s) for s in ['mysql','backend','frontend','proxy']}
for s in states:check(states[s]['State']['Health']['Status']=='healthy',s+' not healthy')
for s in ['mysql','backend','frontend']:check(not states[s]['HostConfig'].get('PortBindings'),s+' exposed a host port')
for s in ['backend','frontend','proxy']:
 check(states[s]['Config']['User'].split(':')[0] not in ('','0','root'),s+' runs as root');check(states[s]['HostConfig']['ReadonlyRootfs'],s+' rootfs writable')
uid=dc('exec','-T','mysql','sh','-c',"sed -n 's/^Uid:[[:space:]]*\\([0-9]*\\).*/\\1/p' /proc/1/status").decode().strip()
check(uid not in ('','0'),'mysqld PID 1 root')
volume=next(m['Name'] for m in states['mysql']['Mounts'] if m['Destination']=='/var/lib/mysql')
check(volume.startswith(project+'_'),'Unexpected volume')
case('Four healthy services, non-root processes and isolated ports')
# Compare all generated secret strings to image metadata without printing any value.
secrets=[f.read_text().strip() for f in Path(values['SECRETS_DIR']).iterdir() if f.is_file()]
for service in ['backend','frontend','proxy']:
 image=states[service]['Config']['Image'];metadata=run(['docker','image','inspect',image]).stdout.decode()
 history=run(['docker','history','--no-trunc','--format','{{.CreatedBy}}',image]).stdout.decode()
 check(not any(secret and (secret in metadata or secret in history) for secret in secrets),'Secret found in image metadata')
case('No generated credentials in image environment/history')
login();marker=uuid.uuid4().hex[:10];last='Verificación ficticia'
# ADMIN administers identities; business permission is granted explicitly to a synthetic operator.
roles=api('/roles');reception=next(role for role in roles if role['code']=='RECEPTIONIST')
operator_login='docker-operator-'+marker;operator_password=uuid.uuid4().hex+'Aa9!'
operator=api('/users','POST',{'login':operator_login,'name':'Operador ficticio Docker','password':operator_password})
api('/users/'+operator['id']+'/roles','PUT',{'ids':[int(reception['id'])]})
login(operator_login,operator_password)
case('Explicit RBAC assignment to a synthetic receptionist')
owner=api('/owners','POST',{'firstName':'Docker-ficticio-'+marker,'lastName':last,'email':'docker@example.invalid'})
species=next(s for s in api('/pets/species') if s['name']=='Perro')
pet=api('/pets','POST',{'name':'PacienteDocker-'+marker,'speciesId':species['id'],'sex':'UNKNOWN','birthPrecision':'DESCONOCIDA','ownerId':owner['id']})
pet=pet.get('pet',pet);owner_id=int(owner['id']);pet_id=int(pet['id'])
check(api('/owners/'+str(owner_id))['owner']['firstName']==owner['firstName'],'Owner read failed')
case('JWT login and synthetic owner/patient persistence through REST')
# Restart only this project's services; no down, prune, volume deletion or SQL deletion.
dc('restart','mysql');dc('up','-d','--wait','--wait-timeout','180','mysql')
dc('restart','backend','frontend','proxy');dc('up','-d','--wait','--wait-timeout','240','backend','frontend','proxy')
login();check(api('/pets/'+str(pet_id))['pet']['id']==str(pet_id),'Patient lost after restart')
case('Restart all services and recover persisted patient')
old_id=inspect_service('mysql')['Id']
dc('up','-d','--force-recreate','--no-deps','--wait','--wait-timeout','180','mysql')
dc('up','-d','--wait','--wait-timeout','240','backend','frontend','proxy')
new=inspect_service('mysql');check(old_id!=new['Id'],'MySQL container not recreated')
check(next(m['Name'] for m in new['Mounts'] if m['Destination']=='/var/lib/mysql')==volume,'Volume changed')
login();check(api('/owners/'+str(owner_id))['owner']['lastName']==last,'Owner lost after recreation')
case('Recreate MySQL container while retaining the same volume and data')
dump=dc('exec','-T','mysql','sh','-c','export MYSQL_PWD="$(cat /run/secrets/mysql_backup_password)"; exec mysqldump --user=vet_backup --single-transaction --no-tablespaces --hex-blob --set-gtid-purged=OFF --skip-comments "$MYSQL_DATABASE"')
check(len(dump)>1000,'Empty dump');restore='vetmanager_restore_'+marker
root_sql('CREATE DATABASE `'+restore+'` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;')
root_sql('USE `'+restore+'`;\n'+dump.decode('utf-8'))
counts=root_sql(f'SELECT COUNT(*) FROM `{restore}`.flyway_schema_history WHERE success=1; SELECT HEX(apellidos) FROM `{restore}`.propietario WHERE id={owner_id}; SELECT COUNT(*) FROM `{restore}`.responsabilidad WHERE mascota_id={pet_id} AND propietario_id={owner_id} AND hasta IS NULL;').decode().splitlines()
check(counts[0]=='21' and counts[1]==last.encode().hex().upper() and counts[2]=='1','Restored data/encoding/links mismatch')
check(api('/pets/'+str(pet_id))['pet']['id']==str(pet_id),'Source changed during recovery')
case('Logical dump restored into a new database; source, links and UTF-8 preserved')
# Verify least privilege with a forbidden DDL; if permissions are wrong only the LAB is affected.
probe=run(compose+['exec','-T','mysql','sh','-c','export MYSQL_PWD="$(cat /run/secrets/mysql_app_password)"; exec mysql -uvet_app "$MYSQL_DATABASE" -e "CREATE TABLE forbidden_ddl_probe(id INT)"'],allow_failure=True)
check(probe.returncode!=0 and b'1142' in probe.stderr,'Expected MySQL permission denial 1142')
case('Runtime SQL user cannot create schema objects')
login(values['VET_BOOTSTRAP_LOGIN'],(Path(values['SECRETS_DIR'])/'bootstrap_password').read_text().strip())
api('/users/'+operator['id']+'/status','PUT',{'active':False})
case('Synthetic operator deactivated after verification')
report={'verifiedAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'project':project,'origin':base,'volume':volume,'restoreDatabase':restore,'syntheticOwnerId':owner_id,'syntheticPetId':pet_id,'cases':results,'volumesDeleted':False,'productionUsed':False,'tls':'self-signed localhost lab only','mysqlProcessUid':uid}
output=ROOT/'docs/deployment';output.mkdir(parents=True,exist_ok=True);(output/'resultados-docker.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
print('All checks passed. No volume or database was deleted.',flush=True)
