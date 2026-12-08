"""Compare the staging JVM's JDBC route with the CLI route. Never emit credential values."""
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import urllib.request
import urllib.error
import zipfile

schema = 'feel2real_codi_staging'
pilot = Path('/opt/f2r-codi-staging/app.jar').resolve()
pid = subprocess.check_output(['systemctl','show','--property=MainPID','--value','codi-staging.service'],text=True).strip()
proc = Path('/proc', pid)
args = (proc/'cmdline').read_bytes().split(b'\0')
if str(pilot).encode() not in args:
    raise SystemExit('Staging PID does not match the expected jar')
wanted = {'CODI_DB_HOST','CODI_DB_PORT','CODI_DB_PASSWORD','SPRING_CONFIG_LOCATION','SPRING_DATASOURCE_URL','SPRING_DATASOURCE_USERNAME','SPRING_DATASOURCE_PASSWORD'}
env = {}
for item in (proc/'environ').read_bytes().split(b'\0'):
    k,_,v=item.partition(b'=')
    if k.decode() in wanted:
        env[k.decode()]=v.decode()
if env.get('SPRING_CONFIG_LOCATION') != 'classpath:/config/application-codi-staging.yaml':
    raise SystemExit('Inspect the custom staging configuration location first')
with zipfile.ZipFile(pilot) as archive, tempfile.TemporaryDirectory(dir='/run') as td:
    private = Path(td)
    config = archive.read('BOOT-INF/classes/config/application-codi-staging.yaml').decode()
    ds = config.split('  datasource:\n',1)[1].split('\n  jpa:',1)[0]
    def property_value(name):
        value = re.search(r'^    '+name+r':\s*(\S+)',ds,re.M)[1].strip('"\'')
        return re.sub(r'\$\{(\w+)(?::([^}]*))?}',lambda m:env.get(m[1],m[2] or ''),value)
    url=env.get('SPRING_DATASOURCE_URL') or property_value('url')
    user=env.get('SPRING_DATASOURCE_USERNAME') or property_value('username')
    password=env.get('SPRING_DATASOURCE_PASSWORD') or property_value('password')
    endpoint = re.fullmatch(r'jdbc:mysql://([a-zA-Z0-9.\[\]:_-]+):(\d+)/feel2real_codi_staging(?:\?[^\s]*)?',url)
    if not endpoint or user != 'codi_staging' or not password:
        raise SystemExit('Refused non-pilot database route')
    print('staging.jdbc transport=TCP host='+endpoint[1]+' port='+endpoint[2]+' db='+schema+' user='+user)
    print('runtime.env matches running app: host=%s port=%s password=%s' % (os.getenv('CODI_DB_HOST')==endpoint[1],
          os.getenv('CODI_DB_PORT','3306')==endpoint[2],os.getenv('CODI_DB_PASSWORD')==password),flush=True)
    print('DB credential sources '+('match' if password == os.getenv('CODI_DB_PASSWORD') else 'differ'), flush=True)
    # Require encryption and pass exactly the JVM credential. No credential in argv or output.
    import shutil
    client=shutil.which('mysql')
    if client:
        help_text=subprocess.run([client,'--no-defaults','--help'],capture_output=True,text=True).stdout
        tls='--ssl-mode=REQUIRED' if '--ssl-mode' in help_text else '--ssl'
        env_cli={'MYSQL_PWD':password,'HOME':'/nonexistent','PATH':'/usr/bin:/bin'}
        user_check=subprocess.run([client,'--no-defaults',tls,'--protocol=TCP','--connect-timeout=5',
             '-h',endpoint[1],'-P',endpoint[2],'-u',user,'-D',schema,'-Nse','SELECT CURRENT_USER()'],
             env=env_cli,capture_output=True,text=True)
        if user_check.returncode==0:
            print('Same-credential TLS CLI grant='+user_check.stdout.strip())
        else:
            err=re.search(r'ERROR (\d+)',user_check.stderr)
            print('Same-credential TLS CLI error='+ (err[1] if err else 'client_failed'))
    try:
        with urllib.request.urlopen('http://127.0.0.1:8083/actuator/flyway', timeout=4) as response:
            if response.headers.get_content_type()=='application/json' or 'json' in response.headers.get('Content-Type',''):
                for ctx in json.load(response).get('contexts',{}).values():
                    for flyway in ctx.get('flywayBeans',{}).values():
                        for migration in flyway.get('migrations',[]):
                            if str(migration.get('version')) in ['1170','1171','1179','1180']:
                                print('actuator migration',migration['version'],migration.get('state'))
    except (ValueError, OSError):
        print('actuator.flyway unavailable')
    drivers=[p for p in archive.namelist() if re.fullmatch(r'BOOT-INF/lib/mysql-connector-j-[^/]+\.jar',p)]
    if len(drivers)!=1: raise SystemExit('Missing staging JDBC driver')
    driver=private/'connector.jar'; driver.write_bytes(archive.read(drivers[0]))
    source=private/'PilotHistory.java'
    source.write_text('''import java.sql.*;
class PilotHistory {
 public static void main(String[] a) throws Exception {
   try (Connection c = DriverManager.getConnection(System.getenv("PILOT_JDBC"),"codi_staging",System.getenv("PILOT_DB_SECRET"))) {
     c.setReadOnly(true);
     try(Statement s=c.createStatement()) {
       try(ResultSet r=s.executeQuery("SELECT DATABASE(),CURRENT_USER(),USER(),@@port")) {
         r.next();
         if (!"feel2real_codi_staging".equals(r.getString(1)) || !r.getString(2).startsWith("codi_staging@")) throw new IllegalStateException();
         System.out.printf("MySQL grant=%s connected_as=%s server_port=%d%n",r.getString(2),r.getString(3),r.getInt(4));
       }
       try(ResultSet r=s.executeQuery("SELECT COUNT(*) FROM flyway_schema_history WHERE version='1183'")) {
         r.next();
         System.out.printf("Staging Flyway V1183 history rows=%d%n", r.getInt(1));
       }
       try(ResultSet r=s.executeQuery("SELECT version,script,success,type FROM flyway_schema_history WHERE version IN ('1170','1171','1172','1179','1180','1183') ORDER BY installed_rank")) {
         while (r.next()) System.out.printf("Flyway %s %s success=%s type=%s%n",r.getString(1),r.getString(2),r.getBoolean(3),r.getString(4));
       }
     }
   } catch(SQLException e) {System.out.printf("JDBC failed: SQLState=%s code=%d%n",e.getSQLState(),e.getErrorCode());System.exit(1);}
 }
}''')
    j=subprocess.run([str((proc/'exe').resolve()),'-Xmx64m','--class-path',str(driver),str(source)],
          env={'PILOT_JDBC':url,'PILOT_DB_SECRET':password,'PATH':'/usr/bin:/bin'},capture_output=True,text=True)
    print(j.stdout)
    if j.returncode:
        logs=subprocess.run(['journalctl','-u','codi-staging.service','--no-pager','-o','cat','-g','Current version of schema|Successfully applied|validated .* migrations'],capture_output=True,text=True).stdout
        for line in logs.splitlines()[-10:]:
            for m in re.finditer(r'(?:now at version v?|Current version of schema [^:]+:\s*)(\d+)',line):
                print('staging application Flyway startup version='+m[1])
        raise SystemExit('Staging JDBC inspection incomplete')
