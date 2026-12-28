"""Read-only: find crash records and the app's log, on the camera's storage and card."""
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
        script = 'cd %s; ls -l dalvik-cache; echo ---; ls -l app data; echo ---; df .; cat system/packages.list' % data
        print(shell(backend, script))
        backend.unmountAndroidData(False)
    except Exception:
        traceback.print_exc()
    finally:
        backend.stop()


updaterShellCommand(complete=check)
