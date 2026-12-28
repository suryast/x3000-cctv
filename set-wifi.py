"""Ask for the home Wi-Fi name and password and save them on the Pi only."""
import getpass
import json
import os

path = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'wifi.json')
ssid = input('Wi-Fi name (2.4 GHz network): ').strip()
password = getpass.getpass('Wi-Fi password (not shown): ')
with open(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), 'w') as f:
    json.dump({'ssid': ssid, 'password': password}, f)
print('Saved to %s' % path)
