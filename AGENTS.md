# Guide for coding agents

Mini CCTV turns a Sony FDR-X3000 action camera into a local home CCTV. It is
unofficial and not affiliated with Sony. See `README.md` for credits.

## Layout

| Path | What it is |
| --- | --- |
| `testapp/src/home/cctv/test/` | The camera app. `MainActivity` handles Wi-Fi and the web server, `Video` the camera. |
| `testapp/stubs/` | Compile-time stand-ins for Sony's classes. Never pack them into the app. |
| `testapp/build.sh` | Builds `testapp/testapp.apk`. |
| `install.py` | Installs an APK on the camera over USB, in update mode. |
| `set-wifi.py` | Saves the Wi-Fi name and password to `wifi.json` for the build. |
| `backup.py`, `check-*.py` | Read the camera's state over USB. |
| `60-sony-camera.rules` | udev rule that lets the `plugdev` group use the camera over USB. |

`.gitignore` ignores everything and lists what is tracked. Add a new file there,
or git will not see it.

## Not in the repository

You need these beside the tracked files. Never commit them.

- `Sony-PMCA-RE/` ([ma1co/Sony-PMCA-RE](https://github.com/ma1co/Sony-PMCA-RE)
  at a82f5ba), with its Python requirements.
- `deps/platform/android-4.1.2/android.jar` and `deps/r8-8.13.25.jar`.
- A JDK, plus `aapt`, `zipalign` and `apksigner` on `PATH`.
- `camera-login`: one line, `name:password`, for viewing. It is built into the
  app, and the build stops without it.
- `wifi.json`: written by `set-wifi.py`.

## Build and install the camera app

The full first-time setup, with its warnings, is in `README.md`.

```sh
python3 set-wifi.py        # once
echo "viewer:$(openssl rand -base64 18)" > camera-login    # once
testapp/build.sh           # writes testapp/testapp.apk
python3 backup.py          # once, before the first install
python3 install.py testapp/testapp.apk
```

`install.py` saves a copy of the camera's package list in `backup/`, which
`backup.py` creates. Raise `android:versionCode` in the manifest for each new
build you install, so you can tell which one is on the camera.

The app does not add a Wi-Fi network. The camera must already have the same
network saved.

## View the camera

Open the app on the camera. It shows its address. On port 8080, `/` is the live
view, `/stream` is the MJPEG video and any other path is the app's log. The log
is also written to `CCTVTEST.TXT` on the card.

Every path needs HTTP Basic auth: the name and password in `camera-login`. It is
plain HTTP, so keep it on the home network. Never log or print the password.

## Recording

This repository ends at the camera's video stream. The recorder and web viewer
are in [x3000-cctv-server](https://github.com/suryast/x3000-cctv-server); use that
first, and follow its own instructions. It takes the same `camera-login` file.

If the owner needs a different recorder, this is a suggested design, not a
tested recipe:

1. Run it on an always-on computer on the same network as the camera. Give the
   camera a fixed address in the router, or make the address a setting.
2. Read `http://CAMERA_IP:8080/stream`. It is `multipart/x-mixed-replace`, and
   each JPEG follows a `Content-Length` header. Send the name and password with
   HTTP Basic auth, read from a file git ignores. Use a read timeout, reconnect
   after any dropout, and log each gap.
3. Save short files, a few minutes each, so that a crash or power cut loses
   little. Convert each finished file to MP4 with `ffmpeg`. Set the input frame
   rate to what actually arrived (frames divided by seconds), or playback runs
   at the wrong speed. Remove the MJPEG only after the MP4 is complete.
4. For clips of people, check for motion first, which is cheap, and only then
   run a person-detection model on the computer itself. Choose one whose code
   and weights both have a permissive licence. Keep a few seconds before and
   after each detection, and join detections that are close together.
5. Delete old files by age, and also when free space runs low.
6. If recordings go to an external drive, check that it is mounted and stop if
   not, so the system disk does not fill up.
7. Keep it on the home network. Do not expose the camera or the recordings to
   the internet. Recordings of people are private, and local law may apply.

Test it against a small local server that sends made-up frames, then check it on
the real camera: run it for at least an hour and read the gaps in its log.

## Tests

Run `tests/run.sh` before you commit. It needs no camera.

- `tests/python/`: the scripts, run against a fake camera held in memory.
- `tests/java/`: the camera app on a desktop JVM, with fake Android and Sony
  classes in `tests/java/fake/`. It uses port 8080, so that must be free.

Keep test data made up. Passing tests, or a successful build, do not show that
the camera behaves, so say what you checked on real hardware and what you did
not.

## Pitfalls already found

- The camera refuses the normal Android app install. Use `install.py`.
- Android's usual installer path leaves a second copy of the package on an
  update, and a stale dalvik cache makes the new app close at once.
  `install.py` handles both, so keep that handling.
- The camera never calls Android's preview callback. Frames come from Sony's
  `CameraSequence`, already compressed as JPEG.
- The current setting is 640x360, about 10 frames a second. A 320x180 request
  is ignored and gives 640x360. Width 320 with height 0 gives 320x184.
- Both picture flips are on by default, which gives an upside-down picture.
- Rewriting the camera's Wi-Fi configuration made it lose the network. The app
  only reconnects a saved network and never saves or removes one.
- `Video` is loaded by name only when a viewer connects, so that a fault in it
  cannot stop the app from opening. Do not reference it directly.
- Make camera calls on the main thread, and release every preview frame.
- The app turns auto power off while it is on screen and turns it back on when
  it pauses.
- Target Android API 10.

## Care with the camera and the install machine

- Ask the owner before installing on the camera, sending code to it or running
  `backup.py` or `check-*.py`. These restart or change the camera.
- Do not interrupt a recording that is running.
- The install machine may run other home services, so keep work light and leave
  its network settings alone.

## Privacy and security

This repository is meant to be public.

- Never commit `wifi*.json`, `camera-login`, keystores, built APKs, `backup/`,
  recordings, camera logs, Sony firmware, home addresses, device names or
  personal email addresses. Use a GitHub noreply address for commits.
- The built APK contains the Wi-Fi password and the viewing login. Do not share it.
- The viewing password goes over plain HTTP, unencrypted. The app is for a
  trusted home network only.
- The app takes no code over the network. Do not add that back.

## Licence

GPL-3.0-only. Do not copy code from a project with no declared licence, or with
one that does not allow use under GPL-3.0.
