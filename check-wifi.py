"""Read-only: show which Wi-Fi config files the camera holds (passwords hidden)."""
import io
import os
import re
import sys
import traceback

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'Sony-PMCA-RE'))

from pmca.commands.usb import updaterShellCommand
from pmca.platform.backend.usb import UsbPlatformBackend

FILES = ['system/wpa_supplicant.conf', 'system/wpa_supplicant_multi_AKR.conf',
         'system/wpa_supplicant_multi_tether.conf', 'misc/wifi/wpa_supplicant.conf']


def check(device):
    backend = UsbPlatformBackend(device)
    backend.start()
    try:
        data = backend.mountAndroidData()
        for name in FILES:
            buf = io.BytesIO()
            try:
                backend.readFile(data + '/' + name, buf)
            except Exception as e:
                print('FILE %s: not read (%s)' % (name, e))
                continue
            text = re.sub(r'(?m)^(\s*(psk|wep_key\d|password)=).*', r'\1***', buf.getvalue().decode('latin1'))
            print('FILE %s\n%s' % (name, text))
        backend.unmountAndroidData(False)
    except Exception:
        traceback.print_exc()
    finally:
        backend.stop()


updaterShellCommand(complete=check)
