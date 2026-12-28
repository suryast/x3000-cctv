"""The USB helpers, against a camera held in memory."""
import gzip
import os
import tempfile
import unittest

from support import FakeCamera, apk, run

PACKAGES = (b'<packages>'
            b'<package name="home.cctv.test" codePath="/data/app/app-0.apk" version="9"/>'
            b'<package name="com.sony.imaging.app.livestreaming" codePath="/x" version="1"/>'
            b'<package name="other" codePath="/y" version="1"/>'
            b'</packages>')


class UsbTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = tmp.name
        self.old_umask = os.umask(0o022)
        self.addCleanup(os.umask, self.old_umask)
        self.camera = FakeCamera({'/data/system/packages.xml': PACKAGES})

    def script(self, name, *argv):
        return run(name, self.folder, argv, self.camera.modules())[1]

    def path(self, *parts):
        return os.path.join(self.folder, *parts)

    def read(self, *parts):
        with open(self.path(*parts), 'rb') as f:
            return f.read()

    def new_apk(self, package='home.cctv.test'):
        path = self.path('new.apk')
        with open(path, 'wb') as f:
            f.write(apk(package, b'new build'))
        return path


class InstallTest(UsbTest):
    def setUp(self):
        super().setUp()
        os.mkdir(self.path('backup'))

    def test_first_install(self):
        path = self.new_apk()
        out = self.script('install.py', path)
        self.assertEqual(self.camera.installed, [self.read('new.apk')])
        self.assertEqual(self.read('backup', 'packages.xml.before'), PACKAGES)
        self.assertIn('3 packages listed, live streaming among them: True', out)
        self.assertTrue(self.camera.stopped)

    def test_install_without_an_earlier_backup(self):
        os.rmdir(self.path('backup'))
        self.script('install.py', self.new_apk())
        self.assertEqual(self.camera.installed, [self.read('new.apk')])
        self.assertEqual(self.read('backup', 'packages.xml.before'), PACKAGES)

    def test_update_replaces_the_old_copy_and_clears_its_cache(self):
        self.camera.files['/data/app/app-0.apk'] = apk('other')
        self.camera.files['/data/app/app-1.apk'] = apk('home.cctv.test', b'old build')
        self.script('install.py', self.new_apk())
        self.assertEqual(self.camera.installed, [])
        self.assertEqual(self.camera.files['/data/app/app-1.apk'], self.read('new.apk'))
        self.assertEqual(self.camera.files['/data/app/app-0.apk'], apk('other'))
        self.assertIn('rm -f /data/dalvik-cache/data@app@app-1.apk@classes.dex', self.camera.commands[0])
        self.assertIs(self.camera.mounts[-1], True)

    def test_keeps_the_first_package_list(self):
        with open(self.path('backup', 'packages.xml.before'), 'wb') as f:
            f.write(b'the first one')
        self.script('install.py', self.new_apk())
        self.assertEqual(self.read('backup', 'packages.xml.before'), b'the first one')

    def test_notices_a_bad_copy(self):
        self.camera.files['/data/app/app-0.apk'] = apk('home.cctv.test', b'old build')
        modules = self.camera.modules()
        backend = modules['pmca.platform.backend.usb'].UsbPlatformBackend
        backend.writeFile = lambda b, path, f: self.camera.files.__setitem__(path, apk('home.cctv.test', b'half'))
        out = run('install.py', self.folder, [self.new_apk()], modules)[1]
        self.assertIn('copy on the camera differs', out)
        self.assertNotIn('Installed new.apk', out)
        self.assertTrue(self.camera.stopped)

    def test_leaves_update_mode_when_usb_fails(self):
        self.camera.fail.add('mount')
        out = self.script('install.py', self.new_apk())
        self.assertIn('made-up USB fault', out)
        self.assertTrue(self.camera.stopped)

    def test_leaves_update_mode_when_the_unmount_fails_too(self):
        self.camera.fail.add('/data/system/packages.xml')
        modules = self.camera.modules()

        def broken(backend, commit):
            raise IOError('unmount failed')

        modules['pmca.platform.backend.usb'].UsbPlatformBackend.unmountAndroidData = broken
        run('install.py', self.folder, [self.new_apk()], modules)
        self.assertTrue(self.camera.stopped)


class BackupTest(UsbTest):
    def setUp(self):
        super().setUp()
        self.camera.files['/dev/nflasha'] = b'made-up flash'

    def test_copies_everything(self):
        self.camera.shell_reply = 'made-up partitions\n'
        out = self.script('backup.py')
        self.assertEqual(self.read('backup', 'layout.txt'), b'made-up partitions\n')
        self.assertEqual(self.read('backup', 'settings-Backup.bin'), b'made-up settings')
        self.assertEqual(self.read('backup', 'boot1') + self.read('backup', 'boot2'), b'firstsecond')
        self.assertEqual(self.read('backup', 'nflasha.img'), b'made-up flash')
        self.assertEqual(os.stat(self.path('backup', 'boot1')).st_mode & 0o077, 0)
        self.assertIn('13 of 13 bytes copied', out)
        self.assertTrue(self.camera.stopped)

    def test_reports_progress_on_a_large_copy(self):
        self.camera.files['/dev/nflasha'] = bytes(26 << 20)
        self.assertIn('26 of 26 MB', self.script('backup.py'))

    def test_one_failed_step_does_not_stop_the_rest(self):
        self.camera.fail.add('settings')
        out = self.script('backup.py')
        self.assertIn('made-up USB fault', out)
        self.assertEqual(self.read('backup', 'nflasha.img'), b'made-up flash')


class CheckTest(UsbTest):
    def test_check_apps(self):
        os.mkdir(self.path('backup'))
        self.camera.files['/data/app/app-0.apk'] = apk('home.cctv.test')
        out = self.script('check-apps.py')
        self.assertIn('registered: home.cctv.test /data/app/app-0.apk version 9', out)
        self.assertNotIn('registered: other', out)
        self.assertIn('app-0.apk home.cctv.test', out)
        self.assertEqual(self.read('backup', 'packages.xml.now'), PACKAGES)

    def test_check_crash(self):
        self.camera.shell_reply = 'data_app_crash@1.txt.gz\ncrash.txt\ntombstone_00\nnotes\n'
        self.camera.files['/data/system/dropbox/data_app_crash@1.txt.gz'] = gzip.compress(b'made-up zipped trace')
        self.camera.files['/data/data/home.cctv.test/files/crash.txt'] = b'made-up app trace'
        out = self.script('check-crash.py')
        self.assertIn('made-up zipped trace', out)
        self.assertIn('made-up app trace', out)

    def test_check_crash2(self):
        self.camera.shell_reply = 'made-up listing\n'
        self.assertIn('made-up listing', self.script('check-crash2.py'))
        self.assertTrue(self.camera.commands[0].startswith('cd /data;'))

    def test_check_wifi_hides_passwords(self):
        self.camera.files['/data/system/wpa_supplicant.conf'] = (
            b'network={\n  ssid="Made-up"\n  psk="secret-one"\n  wep_key0=secret-two\n  password="secret-three"\n}\n')
        out = self.script('check-wifi.py')
        self.assertIn('ssid="Made-up"', out)
        self.assertNotIn('secret-', out)
        self.assertIn('not read', out)

    def test_usb_faults_are_reported_and_update_mode_is_left(self):
        for name in ('check-apps.py', 'check-crash.py', 'check-crash2.py', 'check-wifi.py'):
            with self.subTest(name):
                self.camera.fail = {'mount'}
                self.camera.stopped = False
                self.assertIn('made-up USB fault', self.script(name))
                self.assertTrue(self.camera.stopped)
