"""Read-only: print Android's crash records and the app's own crash file."""
import gzip
import io
import os
import sys
import traceback

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'Sony-PMCA-RE'))

from pmca.commands.usb import updaterShellCommand
from pmca.platform.backend.usb import UsbPlatformBackend
from backup import shell


def check(device):
    backend = UsbPlatformBackend(device)
    backend.start()
    try:
        data = backend.mountAndroidData()
        listing = shell(backend, 'ls %s/system/dropbox %s/tombstones %s/data/home.cctv.test/files' % (data, data, data))
        print(listing)
        names = [w for w in listing.split() if 'crash' in w or w.startswith(('data_app', 'system_app', 'SYSTEM_TOMB', 'tombstone'))]
        for name in sorted(names)[-6:]:
            for folder in ('system/dropbox', 'tombstones', 'data/home.cctv.test/files'):
                buf = io.BytesIO()
                try:
                    backend.readFile('%s/%s/%s' % (data, folder, name), buf)
                except Exception:
                    continue
                raw = buf.getvalue()
                if name.endswith('.gz'):
                    raw = gzip.decompress(raw)
                print('FILE %s\n%s' % (name, raw.decode('latin1')[:3000]))
        backend.unmountAndroidData(False)
    except Exception:
        traceback.print_exc()
    finally:
        backend.stop()


updaterShellCommand(complete=check)
