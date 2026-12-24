"""Sanity checks for the production package before publishing."""
import hashlib
from pathlib import Path
import sys
import zipfile

release = Path(sys.argv[1])
with zipfile.ZipFile(release) as app:
    if app.testzip() or len(set(app.namelist())) != len(app.namelist()):
        raise ValueError("Invalid archive")
    if any('fixture' in n.lower() or n.endswith('.apk') for n in app.namelist()):
        raise ValueError("Test assets present")
    main = app.read('classes.dex')
    quick = app.read('classes2.dex')
    if not all(name in main for name in (b'Lquick/Shelf;', b'Lquick/Ota;')):
        raise ValueError("Missing TV hooks")
    if not all(name in quick for name in (b'Lquick/Change;', b'AndroidKeyStore',
            b'https://api.github.com/repos/nefedovnd/hdrezka-tv/releases/')):
        raise ValueError("Unexpected update client")
    if any(marker in quick for marker in (b'Lquick/Access;', b'Authorization', b'Bearer ', b'github_pat_')):
        raise ValueError("Public updater must not request credentials")
    if any(marker in main or marker in quick for marker in
           (b'QuickFixture', b'QuickReply', b'Fixture: offline', b'fixture.apk', b'fixture.json')):
        raise ValueError("Test code present")
    if len(sys.argv) > 2:
        with zipfile.ZipFile(sys.argv[2]) as source:
            for name in source.namelist():
                if name.startswith(('lib/','assets/')) and not name.endswith('/'):
                    if source.read(name) != app.read(name):
                        raise ValueError("Changed original " + name)
print(release.name, hashlib.sha256(release.read_bytes()).hexdigest())
