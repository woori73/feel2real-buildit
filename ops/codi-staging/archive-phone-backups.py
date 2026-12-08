"""Keep the running and two latest rollback JARs local. Archive only old staging backups."""
import hashlib
import os
from pathlib import Path
import re
import shutil
import stat
import subprocess
import sys
import tempfile

root = Path('/opt/f2r-codi-staging')
bucket = sys.argv[1]
if not bucket.startswith('s3://') or not bucket.endswith('/codi-staging/pilot/'):
    sys.exit('archive=invalid_target')
def digest(stream):
    h = hashlib.sha256()
    while part := stream.read(1024*1024):
        h.update(part)
    return h.hexdigest()
def local(path):
    with path.open('rb') as f:
        return digest(f)
def identity(path):
    s=path.lstat()
    return (s.st_ino,s.st_dev,s.st_size,s.st_mtime_ns,s.st_uid,s.st_mode)
files = sorted(p for p in root.glob('app.jar.before-agent.*') if re.fullmatch(r'app\.jar\.before-agent\.\d{14}',p.name)
               and stat.S_ISREG(p.lstat().st_mode) and p.lstat().st_uid==0)
protected = {local(root/'app.jar')}
for p in reversed(files):
    protected.add(local(p))
    if len(protected) >= 3:
        break
moved=0
for p in files:
    if shutil.disk_usage(root).free >= 1000*1024*1024:
        break
    before=identity(p)
    if p.stat().st_nlink != 1:
        continue
    sha=local(p)
    if sha in protected:
        continue
    url=bucket+'rollback/'+sha+'.jar'
    # Existing deployment artifacts may already hold a verified, immutable copy.
    for commit in sys.argv[2:]:
        candidate=bucket+commit+'/'+sha+'.jar'
        exists=subprocess.run(['aws','s3','ls',candidate],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        if exists.returncode==0:
            url=candidate
            break
    else:
        upload=subprocess.run(['aws','s3','cp','--only-show-errors','--sse','AES256',str(p),url],capture_output=True)
        if upload.returncode:
            # Even when list/put is denied the instance may read a known candidate by exact key.
            for commit in sys.argv[2:]:
                key='codi-staging/pilot/'+commit+'/'+sha+'.jar'
                head=subprocess.run(['aws','s3api','head-object','--bucket',bucket.split('/')[2],'--key',key],capture_output=True)
                if head.returncode==0:
                    url=bucket+commit+'/'+sha+'.jar'
                    break
            else:
                print('archive=put_denied' if b'AccessDenied' in upload.stderr else 'archive=upload_failed')
                continue
    with subprocess.Popen(['aws','s3','cp','--only-show-errors',url,'-'],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL) as get:
        restored=digest(get.stdout)
        if get.wait() or sha!=restored:
            sys.exit('archive=readback_failed')
    if identity(p)!=before or p.stat().st_nlink!=1 or p.samefile(root/'app.jar'):
        sys.exit('archive=backup_changed')
    with tempfile.NamedTemporaryFile(mode='w',dir=root,delete=False) as f:
        f.write(sha+' '+url+'\n')
        f.flush(); os.fsync(f.fileno())
    os.replace(f.name,str(p)+'.s3-restore')
    p.unlink()
    moved+=1
print('archive_moved='+str(moved)+' free_mb='+str(shutil.disk_usage(root).free//1048576),flush=True)
