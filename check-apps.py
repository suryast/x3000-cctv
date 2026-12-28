"""Read-only look at the camera's Android data partition through the updater shell."""
import io
import os
import sys
import traceback
from xml.dom import minidom

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'Sony-PMCA-RE'))

from pmca.apk import ApkParser
from pmca.commands.usb import updaterShellCommand
from pmca.platform.backend.usb import UsbPlatformBackend


def inspect(device):
    backend = UsbPlatformBackend(device)
    backend.start()
    try:
        data = backend.mountAndroidData()
        xml = io.BytesIO()
        backend.readFile(data + '/system/packages.xml', xml)
        open(os.path.join(HERE, 'backup', 'packages.xml.now'), 'wb').write(xml.getvalue())
        for p in minidom.parseString(xml.getvalue()).getElementsByTagName('package'):
            name = p.getAttribute('name')
            if 'livestream' in name or 'cctv' in name:
                print('registered:', name, p.getAttribute('codePath'), 'version', p.getAttribute('version'))
        for i in range(100):
            buf = io.BytesIO()
            try:
                backend.readFile('%s/app/app-%d.apk' % (data, i), buf)
            except Exception:
                break
            print('app-%d.apk' % i, ApkParser(buf).getPackageName(), len(buf.getvalue()))
        backend.unmountAndroidData(False)
    except Exception:
        traceback.print_exc()
    finally:
        backend.stop()


updaterShellCommand(complete=inspect)
