"""Run after the final rebuild and signing. The fixture and the real build must be distinct."""
import hashlib
from pathlib import Path
import sys
import zipfile

original, release, fixture = map(Path, sys.argv[1:4])
with zipfile.ZipFile(original) as source, zipfile.ZipFile(release) as app, zipfile.ZipFile(fixture) as mock:
    assert app.testzip() is None
    assert len(set(app.namelist())) == len(app.namelist())
    for item in source.namelist():
        if item.startswith(('lib/','assets/')) and not item.endswith('/'):
            assert source.read(item) == app.read(item), item
    assert app.read('classes2.dex') == mock.read('classes2.dex')
    assert app.read('classes.dex') != mock.read('classes.dex')
    assert b'QuickFixture' in mock.read('classes.dex')
    assert b'Lquick/Shelf;' in app.read('classes.dex')
    assert b'Lquick/Change;' in app.read('classes2.dex')
    for item in ('classes.dex','classes2.dex'):
        for marker in (b'QuickFixture', b'QuickReply',b'Fixture: offline'):
            assert marker not in app.read(item), (item, marker)
    print(release.name,hashlib.sha256(release.read_bytes()).hexdigest())
