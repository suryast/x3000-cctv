"""Read-only backup of the FDR-X3000 through Sony-PMCA-RE's updater shell.

Restarts the camera into update mode, copies settings, boot loader and flash
to backup/, then leaves update mode. It writes nothing to the camera's storage.
"""
import io
import os
import socket
import sys
import threading
import time
import traceback

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'Sony-PMCA-RE'))

from pmca.commands.usb import updaterShellCommand
from pmca.platform.backend.usb import UsbPlatformBackend

OUT = os.path.join(HERE, 'backup')


def shell(backend, script):
    """Run shell commands on the camera and return their output."""
    ours, theirs = socket.socketpair()
    chunks = []

    def reader():
        while True:
            d = ours.recv(4096)
            if not d:
                break
            chunks.append(d)

    t = threading.Thread(target=reader, daemon=True)
    t.start()
    ours.sendall((script + '\nexit\n').encode())
    backend.interactiveShell(theirs)
    theirs.close()
    t.join(10)
    ours.close()
    return b''.join(chunks).decode('latin1')


def step(name, fn):
    print('== %s' % name, flush=True)
    start = time.time()
    try:
        fn()
        print('   done in %ds' % (time.time() - start), flush=True)
    except Exception:
        traceback.print_exc()


def backup(device):
    backend = UsbPlatformBackend(device)
    backend.start()
    print('Updater shell connected', flush=True)

    def layout():
        text = shell(backend, 'cat /proc/partitions; echo ---; cat /proc/mtd; echo ---; '
                     'cat /proc/mounts; echo ---; ls -l /dev/nflash*; echo ---; ls -la /setting')
        open(os.path.join(OUT, 'layout.txt'), 'w').write(text)
        print(text, flush=True)

    def settings():
        data = backend.getBackupData()
        open(os.path.join(OUT, 'settings-Backup.bin'), 'wb').write(data)
        print('   %d bytes' % len(data))

    def bootloader():
        for i, data in enumerate(backend.readBootloader()):
            open(os.path.join(OUT, 'boot%d' % (i + 1)), 'wb').write(data)

    def flash():
        path = os.path.join(OUT, 'nflasha.img')
        total = [0]
        with open(path, 'wb') as f:
            class Progress(io.RawIOBase):
                done = 0
                shown = 0

                def write(self, b):
                    f.write(b)
                    self.done += len(b)
                    if self.done - self.shown >= 25 << 20:
                        self.shown = self.done
                        print('   %d of %d MB' % (self.done >> 20, total[0] >> 20), flush=True)
                    return len(b)

            backend.readFile('/dev/nflasha', Progress(), lambda n: total.__setitem__(0, n))
        print('   %d of %d bytes copied' % (os.path.getsize(path), total[0]))

    try:
        step('partition layout', layout)
        step('settings', settings)
        step('boot loader', bootloader)
        step('flash', flash)
    finally:
        print('Leaving update mode', flush=True)
        backend.stop()


if __name__ == '__main__':
    os.umask(0o077)
    os.makedirs(OUT, exist_ok=True)
    updaterShellCommand(complete=backup)
