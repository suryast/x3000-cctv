import json
import os
import stat
import tempfile
import unittest
from unittest import mock

from support import run


class SetWifiTest(unittest.TestCase):
    def test_saves_the_details_privately(self):
        with tempfile.TemporaryDirectory() as folder, \
                mock.patch('builtins.input', return_value='  Made-up Network  '), \
                mock.patch('getpass.getpass', return_value='made-up password'):
            _, out = run('set-wifi.py', folder)
            path = os.path.join(folder, 'wifi.json')
            with open(path) as f:
                self.assertEqual(json.load(f), {'ssid': 'Made-up Network', 'password': 'made-up password'})
            self.assertEqual(stat.S_IMODE(os.stat(path).st_mode), 0o600)
            self.assertNotIn('made-up password', out)
