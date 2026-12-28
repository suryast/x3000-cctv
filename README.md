# <img src="docs/logo.svg" alt="Mini CCTV" width="360">

Turn a Sony FDR-X3000 action camera into a local home CCTV, with no cloud or
internet needed. This repository holds the software for the camera and the
tools that install it and back it up.

This is an unofficial project. It is not affiliated with or endorsed by Sony.
Installing your own software on a camera is at your own risk.

## How it works

![How Mini CCTV works](docs/how-it-works.svg)

A computer installs the camera app over USB. The camera, running on its
battery, streams video over home Wi-Fi, and a browser on the same network
watches it live. The recorder, in
[x3000-cctv-server](https://github.com/suryast/x3000-cctv-server), saves the video,
makes clips of people and has a web page for watching them.

Version 11 of the app has run on a real FDR-X3000, with the recorder logging in
to it.

## What is here

- `testapp/`: the camera app. `testapp/build.sh` builds it.
- `install.py`: installs an APK through the camera's update mode.
- `set-wifi.py`: saves the Wi-Fi details on this machine.
- `check-*.py`, `backup.py`: read the camera's state and back it up.

Not tracked: `backup/`, `wifi*.json`, keys, built apps, and third-party tools
(`Sony-PMCA-RE` at a82f5ba, `fwtool.py` at cdba742, `deps/`, `venv/`).

## Setup

> **Warning: this can brick your camera.** These steps use the camera's update
> mode and change its settings. Nothing here is supported by Sony, restoring the
> flash backup has never been tried, and there is no tested way to uninstall the
> app. Carry on only if you can afford to lose the camera.

These commands were rebuilt from notes of one working setup: an FDR-X3000 with
firmware 1.00 and a Raspberry Pi (arm64). **They have not been retried from
start to finish**, and no other camera, firmware or computer has been tried. Run
them from the repository's root.

### 1. Get the tools

On Raspberry Pi OS or another Debian-based system:

```sh
sudo apt install default-jdk-headless aapt apksigner zipalign libusb-1.0-0 git python3-venv unzip curl

git clone https://github.com/ma1co/Sony-PMCA-RE
git -C Sony-PMCA-RE checkout a82f5ba
python3 -m venv venv
venv/bin/pip install pyusb pyyaml tlslite-ng pycryptodomex asn1crypto axmlparserpy==0.0.4 certifi

mkdir -p deps/platform
curl -fLo deps/platform.zip https://dl.google.com/android/repository/android-16_r05.zip
unzip deps/platform.zip 'android-4.1.2/android.jar' -d deps/platform
curl -fLo deps/r8-8.13.25.jar https://dl.google.com/android/maven2/com/android/tools/r8/8.13.25/r8-8.13.25.jar
curl -fLo deps/launcher.apk https://github.com/ma1co/OpenMemories-Launcher/releases/download/2.0/OpenMemories-Launcher-release-2.0.apk
echo '6811c3c36c9be0f98c217016f4e9907e55fb4fcad69863f4a0fc91118af7e1e8  deps/launcher.apk' | sha256sum -c
```

[OpenMemories-Launcher](https://github.com/ma1co/OpenMemories-Launcher) is what
starts Mini CCTV from the camera's menu. It had no declared licence when we
checked, so download it yourself and do not redistribute it.

To use USB without root, add yourself to the `plugdev` group, then:

```sh
sudo cp 60-sony-camera.rules /etc/udev/rules.d/
sudo udevadm control --reload
```

### 2. Back up the camera

Connect the camera over USB, outside any app, and replug it if you just added
the rule. If it does not show up, turn it off and on.

```sh
pmca() { venv/bin/python Sony-PMCA-RE/pmca-console.py "$@"; }
pmca info
venv/bin/python backup.py
pmca wifi -f backup/wifi-before.json
pmca wifi -m -f backup/wifi-before-m.json
pmca stream -f backup/stream-before.json
```

`backup/` now holds your camera's settings, including passwords. Keep a copy
somewhere safe and never commit it.

### 3. Save your Wi-Fi network on the camera

The app does not add networks itself. Use a 2.4 GHz network. Create
`wifi-camera.json`, where the key type is 0 for open, 1 for WEP and 2 for
WPA-PSK:

```json
[["keyType", 2], ["sid", "<WIFI_NAME>"], ["key", "<WIFI_PASSWORD>"]]
```

This **replaces** the networks saved on the camera:

```sh
pmca wifi -w wifi-camera.json
pmca wifi -m -w wifi-camera.json
```

### 4. Make your secrets, build and install

```sh
python3 set-wifi.py                  # the same network as in step 3
echo "viewer:$(openssl rand -base64 18)" > camera-login   # or write your own name:password
chmod 600 camera-login
testapp/build.sh
venv/bin/python install.py deps/launcher.apk testapp/testapp.apk
```

The build stops if `camera-login` is missing. It is one line, `name:password`. The built app contains your Wi-Fi
password and viewing login, so do not share it. To change either, build and install
again.

### 5. Make the "Live" menu appear

The launcher is reached through the camera's live streaming menu, which only
appears once a streaming account is set. Copy `backup/stream-before.json` to
`placeholder-stream.json`. It is a list of `[name, value]` pairs. Keep their
order, and change only these values, which are all dummies:

| Name | Value |
| --- | --- |
| `twitterConsumerKey` | `A` 21 times |
| `twitterConsumerSecret` | `A` 40 times |
| `macId` | `a` 40 times |
| `macSecret` | `b` 40 times |
| `macIssueTime` | `"dbeaaaaa00000000"` |
| `channels` | `[12345678]` |
| `shortURL` | `"http://www.ustream.tv/channel/asdf"` |
| `videoFormat` | `3` |
| `enableRecordMode` | `0` |

This replaces any real streaming account on the camera. If your file lacks some
of these names, stop: that case has not been worked out.

```sh
pmca stream -w placeholder-stream.json
```

### 6. Open the app

On the camera, choose **Live**, press REC/ENTER, scroll the launcher's list and
pick **Mini CCTV**. It shows its address. Open that address on port 8080 in a
browser on the same network. When it asks, give the name and password from
`camera-login`. The password is not encrypted on the network, so this is for home use
only. To save the video, set up the
[recorder](https://github.com/suryast/x3000-cctv-server) and give it a copy of
`camera-login`.

### Undoing the settings

These have **not been tried**:

```sh
pmca stream -w backup/stream-before.json
pmca wifi -w backup/wifi-before.json
pmca wifi -m -w backup/wifi-before-m.json
```

If the camera loses its network, check what it has saved with `pmca wifi -f`
followed by a file name. The app must never edit the camera's Wi-Fi settings:
an early version probably wiped the saved network that way.

## Tests

`tests/run.sh` runs every test with a coverage report. It needs Python 3.9 or
later and a JDK 11 or later, and no camera: the camera, its USB connection and
Android are all faked. The first run downloads coverage.py and JaCoCo. GitHub
runs the same script on each push.

The tests do not show that anything works on a real camera. They do not cover
`testapp/build.sh`, the Sony class stubs or Sony-PMCA-RE.

## Third-party tools

Fetch these yourself. None of their files are in this repository.

- [Sony-PMCA-RE](https://github.com/ma1co/Sony-PMCA-RE) (MIT), used by `install.py`, `backup.py` and `check-*.py`.
- [fwtool.py](https://github.com/ma1co/fwtool.py) (MIT), to look inside firmware.

## Credits

The app takes its pictures from Sony's preview sequence. We learned that method,
and the option values it uses, from
[sony-remote-reboot](https://github.com/gabrielpinheiro01-ship-it/sony-remote-reboot),
a fork of [Oein's original](https://github.com/Oein/sony-remote-reboot). In
`testapp/src/home/cctv/test/Video.java`, the setup of the frame sequence and the
reading of its frames closely follow `LiveView.java` there. Neither project had a
declared licence when we checked (December 2026), so the GPL licence here cannot
grant rights to what follows their code. Do not copy more of their code into this
project.

## Before you use it

The camera app asks for a name and password on everything it serves. The connection is
plain HTTP, so the password and the video are **not encrypted**: anyone who can
listen on your network can read both. Use it on your home network only, never
open it to the internet, and pick a password you use nowhere else. There is no
limit on wrong guesses, so make it a long one.

## Licence

Copyright (C) 2026 suryast

This program is free software: you can redistribute it and/or modify it under
the terms of version 3 of the GNU General Public License, as published by the
Free Software Foundation. It comes with no warranty. See [LICENSE](LICENSE).
