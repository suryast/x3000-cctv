"""Install APKs on the FDR-X3000 through the updater shell.

The camera refuses the normal app install. This writes each APK to the
camera's Android data partition, after saving a copy of packages.xml here.
Usage: install.py APK...
"""
import io
import os
import sys
import traceback
from xml.dom import minidom

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'Sony-PMCA-RE'))

from pmca.apk import ApkParser
from pmca.commands.usb import updaterShellCommand
from pmca.platform.android import AndroidInterface
from pmca.platform.backend.usb import UsbPlatformBackend
from backup import shell

APKS = [os.path.abspath(p) for p in sys.argv[1:]]


def install_apk(backend, f):
    """Like AndroidInterface.installApk, but overwrite an older copy of the app.

    installApk always adds a new file, which would leave two copies of one
    package on the camera.
    """
    package = ApkParser(f).getPackageName()
    data = backend.mountAndroidData()
    old = None
    for i in range(100):
        path = '%s/app/app-%d.apk' % (data, i)
        buf = io.BytesIO()
        try:
            backend.readFile(path, buf)
        except Exception:
            break
        if ApkParser(buf).getPackageName() == package:
            old = path
    backend.unmountAndroidData(False)
    f.seek(0)
    if old is None:
        AndroidInterface(backend).installApk(f)
        return
    print('Replacing %s' % old, flush=True)
    data = backend.mountAndroidData()
    backend.writeFile(old, f)
    back = io.BytesIO()
    backend.readFile(old, back)
    f.seek(0)
    if back.getvalue() != f.read():
        raise Exception('copy on the camera differs')
    # Android ran a new copy against the code it had cached from the old one,
    # and the app closed at once. The cache is rebuilt when it is missing.
    cache = '%s/dalvik-cache/data@app@%s@classes.dex' % (data, os.path.basename(old))
    print(shell(backend, 'rm -f %s; ls %s/dalvik-cache' % (cache, data)), flush=True)
    backend.unmountAndroidData(True)


def install(device):
    backend = UsbPlatformBackend(device)
    backend.start()
    try:
        data = backend.mountAndroidData()
        xml = io.BytesIO()
        backend.readFile(data + '/system/packages.xml', xml)
        names = [p.getAttribute('name') for p in minidom.parseString(xml.getvalue()).getElementsByTagName('package')]
        os.makedirs(os.path.join(HERE, 'backup'), exist_ok=True)
        keep = os.path.join(HERE, 'backup', 'packages.xml.before')
        if not os.path.exists(keep):
            open(keep, 'wb').write(xml.getvalue())
        backend.unmountAndroidData(False)
        print('%d packages listed, live streaming among them: %s'
              % (len(names), 'com.sony.imaging.app.livestreaming' in names), flush=True)
        for path in APKS:
            print('Installing %s' % os.path.basename(path), flush=True)
            with open(path, 'rb') as f:
                install_apk(backend, f)
            print('Installed %s' % os.path.basename(path), flush=True)
    except Exception:
        traceback.print_exc()
        try:
            backend.unmountAndroidData(False)
        except Exception:
            pass
    finally:
        print('Leaving update mode', flush=True)
        backend.stop()


os.umask(0o077)
updaterShellCommand(complete=install)
