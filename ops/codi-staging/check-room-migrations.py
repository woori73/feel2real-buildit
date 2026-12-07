"""Read only the pilot schema's version metadata via the staging unit's environment."""
import os
import subprocess
import sys
import tempfile

schema = 'feel2real_codi_staging'
query = """SELECT DATABASE();
SELECT version, script, success FROM flyway_schema_history
WHERE version IN ('1170','1171','1172','1179','1180') ORDER BY installed_rank;"""
import shutil
if not shutil.which('mysql'):
    print('mysql client unavailable', flush=True)
    sys.exit(1)
with tempfile.NamedTemporaryFile(mode='w', dir='/run', prefix='codi-stage-db-') as credentials:
    password = os.environ['CODI_DB_PASSWORD'].replace('\\', '\\\\').replace('"', '\\"').replace('\n', '\\n').replace('\r', '\\r')
    credentials.write('[client]\npassword="' + password + '"\n')
    credentials.flush()
    result = subprocess.run(
        ['mysql', '--defaults-extra-file=' + credentials.name, '--protocol=TCP', '--connect-timeout=5',
     '--host', os.environ['CODI_DB_HOST'], '--port', os.environ.get('CODI_DB_PORT','3306'),
     '--user', 'codi_staging', '--database', schema, '--batch', '--skip-column-names'],
    input=query, text=True, capture_output=True, env={'PATH': '/usr/bin:/bin', 'HOME': '/nonexistent'})
if result.returncode:
    import re
    code = re.search(r'ERROR (\d+)', result.stderr)
    print('Staging history inspection failed: MySQL ' + (code[1] if code else 'client unavailable'), flush=True)
    sys.exit(1)
print(result.stdout.strip())
