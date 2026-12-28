"""Runs the repository's scripts against a fake camera.

The scripts do their work at import time and write beside themselves. run()
executes the real source, so that coverage counts it, but answers the script's
"where am I?" with a temporary folder, so that nothing in the repository is read
or written. Coverage goes by the file's own path, so that stays unchanged.
"""
import contextlib
import io
import os
import sys
import types
from unittest import mock

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def run(script, folder, argv=(), modules=None, name='__main__'):
    """Execute a script and return its globals and what it printed."""
    path = os.path.join(ROOT, script)
    with open(path) as f:
        # Same line, so the line numbers coverage reports stay right.
        source = f.read().replace('os.path.abspath(__file__)', repr(os.path.join(folder, script)))
    code = compile(source, path, 'exec')
    g = {'__name__': name, '__file__': path}
    out = io.StringIO()
    abspath = os.path.abspath

    def moved(p):
        return os.path.join(folder, script) if p == path else abspath(p)

    with mock.patch.dict(sys.modules, modules or {}), \
            mock.patch.object(sys, 'argv', [script, *argv]), \
            mock.patch.object(sys, 'path', [ROOT, *sys.path]), \
            contextlib.redirect_stdout(out), contextlib.redirect_stderr(out):
        sys.modules.pop('backup', None)
        exec(code, g)
    return g, out.getvalue()


def apk(package, extra=b''):
    """A made-up APK: only the package name matters to the fake parser."""
    return b'APK:' + package.encode() + b'\n' + extra


class FakeCamera:
    """The camera's files and shell, held in memory."""

    def __init__(self, files=None):
        self.files = dict(files or {})
        self.commands = []
        self.installed = []
        self.stopped = False
        self.mounts = []
        self.shell_reply = 'ok\n'
        self.fail = set()

    def modules(self):
        """Stand-ins for the parts of Sony-PMCA-RE that the scripts import."""
        camera = self

        class Backend:
            def __init__(self, device):
                pass

            def start(self):
                pass

            def stop(self):
                camera.stopped = True

            def mountAndroidData(self):
                camera.check('mount')
                camera.mounts.append('mount')
                return '/data'

            def unmountAndroidData(self, commit):
                camera.mounts.append(commit)

            def readFile(self, path, out, progress=None):
                camera.check(path)
                if path not in camera.files:
                    raise IOError('no such file: ' + path)
                data = camera.files[path]
                if progress:
                    progress(len(data))
                out.write(data)

            def writeFile(self, path, f):
                camera.files[path] = f.read()

            def interactiveShell(self, sock):
                received = b''
                while not received.endswith(b'\nexit\n'):
                    received += sock.recv(4096)
                camera.commands.append(received.decode()[:-len('\nexit\n')])
                sock.sendall(camera.shell_reply.encode())

            def getBackupData(self):
                camera.check('settings')
                return b'made-up settings'

            def readBootloader(self):
                return [b'first', b'second']

        class AndroidInterface:
            def __init__(self, backend):
                pass

            def installApk(self, f):
                camera.installed.append(f.read())

        class ApkParser:
            def __init__(self, f):
                f.seek(0)
                self.data = f.read()

            def getPackageName(self):
                return self.data.split(b'\n')[0][len(b'APK:'):].decode()

        fakes = {
            'pmca': {},
            'pmca.apk': {'ApkParser': ApkParser},
            'pmca.commands': {},
            'pmca.commands.usb': {'updaterShellCommand': lambda complete: complete(object())},
            'pmca.platform': {},
            'pmca.platform.android': {'AndroidInterface': AndroidInterface},
            'pmca.platform.backend': {},
            'pmca.platform.backend.usb': {'UsbPlatformBackend': Backend},
        }
        out = {}
        for module, members in fakes.items():
            out[module] = types.ModuleType(module)
            out[module].__dict__.update(members)
        return out

    def check(self, what):
        if what in self.fail:
            raise IOError('made-up USB fault at ' + what)
