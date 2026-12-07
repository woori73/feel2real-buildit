"""Read only the pilot schema's version metadata via the staging unit's environment."""
import os
import subprocess
import sys

schema = 'feel2real_codi_staging'
query = """SELECT DATABASE();
SELECT version, script, success FROM flyway_schema_history
WHERE version IN ('1170','1171','1172','1179','1180') ORDER BY installed_rank;"""
result = subprocess.run(
    ['mysql', '--no-defaults', '--protocol=TCP', '--connect-timeout=5',
     '--host', os.environ['CODI_DB_HOST'], '--port', os.environ.get('CODI_DB_PORT','3306'),
     '--user', 'codi_staging', '--database', schema, '--batch', '--skip-column-names'],
    input=query, text=True, capture_output=True, env={'MYSQL_PWD': os.environ['CODI_DB_PASSWORD']})
if result.returncode:
    import re
    code = re.search(r'ERROR (\d+)', result.stderr)
    sys.exit('Staging history inspection failed: MySQL ' + (code[1] if code else 'client unavailable'))
print(result.stdout.strip())
