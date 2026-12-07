"""Prepare a nonce-named, root-only repair directory. Only the staging unit and schema may be used."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import zipfile

action, private_arg, jar_arg = sys.argv[1:]
private = Path(private_arg).resolve()
if private.parent != Path('/run') or not private.name.startswith('codi-room-') or private.stat().st_mode & 0o077:
    raise SystemExit('Private staging repair directory required')
old = Path('/opt/f2r-codi-staging/app.jar')
if action == 'prepare':
    pid=subprocess.check_output(['systemctl','show','-p','MainPID','--value','codi-staging.service'],text=True).strip()
    proc=Path('/proc',pid)
    if str(old).encode() not in (proc/'cmdline').read_bytes().split(b'\0'):
        raise SystemExit('Expected staging JVM not found')
    selected={'CODI_DB_HOST','CODI_DB_PORT','CODI_DB_PASSWORD','SPRING_CONFIG_LOCATION'}
    variables={}
    for item in (proc/'environ').read_bytes().split(b'\0'):
        k,_,v=item.partition(b'=')
        if k.decode() in selected: variables[k.decode()]=v.decode()
    if variables.get('SPRING_CONFIG_LOCATION')!='classpath:/config/application-codi-staging.yaml':
        raise SystemExit('Unexpected configuration')
    def migrations(z):
        return {p.rsplit('/',1)[-1]:z.read(p) for p in z.namelist()
                if p.startswith(('BOOT-INF/classes/db/migration/','BOOT-INF/classes/db/codi-acceptance-seed/')) and p.endswith('.sql')}
    with zipfile.ZipFile(old) as orig, zipfile.ZipFile(jar_arg) as dest:
        cfg='BOOT-INF/classes/config/application-codi-staging.yaml'
        if orig.read(cfg)!=dest.read(cfg): raise SystemExit('Staging profile changed')
        url=re.search(r'^    url: (jdbc:mysql:.+)$',orig.read(cfg).decode(),re.M)[1]
        url=url.replace('${CODI_DB_HOST}',variables['CODI_DB_HOST']).replace('${CODI_DB_PORT:3306}',variables.get('CODI_DB_PORT','3306'))
        if not re.fullmatch(r'jdbc:mysql://[\w.:-]+:\d+/feel2real_codi_staging\?[^\s]+',url): raise SystemExit('Unexpected JDBC URL')
        previous, target=migrations(orig),migrations(dest)
        bridge=target.copy()
        verified=[('V1170','V1179','extend_parent_notice_body','d070053797f943e9ef56f05af54e5ab7a1ee0247'),
                  ('V1171','V1180','codi_agent_rooms','ee25516b727145f5e167c05509e3819ee6b5981d')]
        for a,b,description,digest in verified:
            source=a+'__'+description+'.sql'; renamed=b+'__'+description+'.sql'
            data=target[renamed]
            if previous.pop(source)!=data or hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()!=digest:
                raise SystemExit('Renamed SQL differs')
            bridge[source]=data
            bridge[renamed]=b'SELECT 1;\n'
        expected=previous.copy()
        for _,b,desc,_ in verified: expected[b+'__'+desc+'.sql']=target[b+'__'+desc+'.sql']
        expected['V1172__codi_call_summaries.sql']=target['V1172__codi_call_summaries.sql']
        if expected!=target: raise SystemExit('Unexpected SQL change')
        for name,sql in [('bridge',bridge),('canonical',target)]:
            root=private/name; root.mkdir()
            for path,data in sql.items(): (root/path).write_bytes(data)
        lib=private/'lib'; lib.mkdir()
        for p in dest.namelist():
            name=p.rsplit('/',1)[-1]
            if p.startswith('BOOT-INF/lib/') and name.startswith(('flyway-','mysql-connector-j','jackson-','gson-','slf4j-api','commons-lang3','snakeyaml','antlr','tomlj')):
                (lib/name).write_bytes(dest.read(p))
    secret=private/'jdbc.json'
    secret.write_text(json.dumps({'PILOT_JDBC':url,'PILOT_DB_SECRET':variables['CODI_DB_PASSWORD']}))
    secret.chmod(0o600)
    action='repair'
env=json.loads((private/'jdbc.json').read_text())
result=subprocess.run(['/usr/bin/java','-Xmx160m','--class-path',str(private/'lib/*'),str(private/'RoomFlyway.java'),
                       action,str(private/'bridge'),str(private/'canonical'),str(private/'touched')],
                      env={**env,'PATH':'/usr/bin:/bin'},text=True,capture_output=True)
for line in result.stdout.splitlines():
    if line.startswith(('Staging Flyway','Restored original','Canonical staging migrations')): print(line)
if result.returncode:
    # Include classes/codes only. No JDBC URL, SQL parameters or user records in workflow logs.
    print('Repair failure types:',sorted(set(re.findall(r'[\w.$]+(?:Exception|Error)',result.stderr)))[:12],flush=True)
    for safe in ('Original pair missing','Existing pilot backup','Unexpected staging history','Final versions missing'):
        if safe in result.stderr: print(safe)
    sys.exit(result.returncode)
