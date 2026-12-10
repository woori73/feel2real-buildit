"""Validate versioned migrations on the running rehearsal DB via its live JDBC settings."""
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile
import zlib

jar = Path('/opt/f2r-codi-staging/app.jar')
target = Path(sys.argv[1])
pid = subprocess.check_output(['systemctl', 'show', '-p', 'MainPID', '--value', 'codi-staging.service'], text=True).strip()
proc = Path('/proc') / pid
if str(jar).encode() not in (proc / 'cmdline').read_bytes().split(b'\0'):
    sys.exit('phone_preflight=wrong_service')
env = dict(pair.split(b'=', 1) for pair in (proc / 'environ').read_bytes().split(b'\0') if b'=' in pair)
if env.get(b'SPRING_CONFIG_LOCATION') != b'classpath:/config/application-codi-staging.yaml' or any(env.get(name) for name in [b'SPRING_DATASOURCE_URL', b'SPRING_DATASOURCE_USERNAME', b'SPRING_DATASOURCE_PASSWORD']):
    sys.exit('phone_preflight=unexpected_datasource')
with zipfile.ZipFile(jar) as old, zipfile.ZipFile(target) as new, tempfile.TemporaryDirectory(dir='/run') as td:
    cfg = 'BOOT-INF/classes/config/application-codi-staging.yaml'
    if old.read(cfg).split(b'  datasource:', 1)[1].split(b'  jpa:', 1)[0] != new.read(cfg).split(b'  datasource:', 1)[1].split(b'  jpa:', 1)[0]:
        sys.exit('phone_preflight=datasource_changed')
    url = re.search(r'^    url: (jdbc:mysql:.+)$', old.read(cfg).decode(), re.M)[1]
    url = url.replace('${CODI_DB_HOST}', env[b'CODI_DB_HOST'].decode()).replace('${CODI_DB_PORT:3306}', env.get(b'CODI_DB_PORT', b'3306').decode())
    if not re.fullmatch(r'jdbc:mysql://[\w.\[\]:-]+:\d+/feel2real_codi_staging\?[^\s]+', url):
        sys.exit('phone_preflight=unexpected_database')
    pending = {}
    for name in new.namelist():
        match = re.fullmatch(r'BOOT-INF/classes/db/(?:migration|codi-acceptance-seed)/(V([0-9]+)__[^/]+\.sql)', name)
        if match:
            number = int(match[2])
            if number in pending:
                sys.exit('phone_preflight=duplicate_version')
            crc = zlib.crc32(''.join(new.read(name).decode('utf-8-sig').replace('\r\n','\n').replace('\r','\n').split('\n')).encode())
            pending[number] = (match[1], crc)
    private = Path(td)
    connector, = [name for name in old.namelist() if re.fullmatch(r'BOOT-INF/lib/mysql-connector-j-[^/]+\.jar', name)]
    (private / 'jdbc.jar').write_bytes(old.read(connector))
    (private / 'ReadHistory.java').write_text('''
import java.sql.*;
class ReadHistory {
 public static void main(String[] args) throws Exception {
  try (Connection c=DriverManager.getConnection(System.getenv("PILOT_JDBC"),"codi_staging",System.getenv("PILOT_PASSWORD"))) {
   c.setReadOnly(true);
   c.setAutoCommit(false);
   try (Statement s=c.createStatement()) {
    try (ResultSet r=s.executeQuery("SELECT DATABASE(),CURRENT_USER()")) {
     if(!r.next() || !"feel2real_codi_staging".equals(r.getString(1)) || !r.getString(2).startsWith("codi_staging@")) throw new IllegalStateException();
    }
    try (ResultSet r=s.executeQuery("SELECT version,script,checksum,type,success FROM flyway_schema_history ORDER BY installed_rank")) {
     while(r.next()) {
      if(!r.getBoolean(5)) throw new IllegalStateException();
      if(r.getString(1)!=null) System.out.println(String.join("\\t",r.getString(1),r.getString(2),String.valueOf(r.getLong(3)),r.getString(4)));
     }
    }
   } finally { c.rollback(); }
  }
 }
}
''')
    read = subprocess.run([str((proc/'exe').resolve()), '-Xmx64m', '--class-path', str(private/'jdbc.jar'), str(private/'ReadHistory.java')],
                          env={'PATH':'/usr/bin:/bin','PILOT_JDBC':url,'PILOT_PASSWORD':env[b'CODI_DB_PASSWORD'].decode()}, capture_output=True, text=True)
    if read.returncode:
        sys.exit('phone_preflight=read_failed')
    active = {}
    baseline = 0
    for line in read.stdout.splitlines():
        ver, name, crc, kind = line.split('\t')
        if kind == 'BASELINE':
            baseline = max(baseline, int(ver))
        elif kind == 'DELETE':
            active.pop(int(ver), None)
        elif kind == 'SQL':
            active[int(ver)] = (name, int(crc) & 0xffffffff)
        else:
            sys.exit('phone_preflight=unknown_history_type')
    latest = max(active)
    for ver, entry in active.items():
        if pending.get(ver) != entry:
            sys.exit('phone_preflight=mismatch_V'+str(ver))
    missing = sorted(set(pending) - set(active) - {v for v in pending if v <= baseline})
    if any(v <= latest for v in missing):
        sys.exit('phone_preflight=out_of_order_V'+str(min(missing)))
    if latest < 1180 or set(missing) - {1181,1182,1183,1187,1189,1190,1191,1192,1193,1194,1196,1197,1198,1199}:
        sys.exit('phone_preflight=unexpected_range')
    print('phone_history=V%d pending=%s' % (latest, ','.join(map(str, missing)) or 'none'), flush=True)
