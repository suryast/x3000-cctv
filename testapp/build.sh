#!/bin/sh
# Builds testapp.apk with the home Wi-Fi details from ../wifi.json and the
# viewing login from ../camera-login baked in.
set -e
cd "$(dirname "$0")"
umask 077
if ! head -n 1 ../camera-login 2>/dev/null | tr -d '\r' | grep -q '^[^:][^:]*:.'; then
    echo "No viewing login. Put one line, name:password, in camera-login beside README.md." >&2
    exit 1
fi
D=../deps
JAR=$D/platform/android-4.1.2/android.jar
rm -rf build && mkdir -p build/classes build/assets build/dex
python3 -I -c 'import json;d=json.load(open("../wifi.json"));open("build/assets/wifi.txt","w").write(d["ssid"]+"\n"+d["password"]+"\n")'
head -n 1 ../camera-login | tr -d '\r\n' > build/assets/login.txt
mkdir -p build/stubs
javac -nowarn -source 8 -target 8 -bootclasspath $JAR -d build/stubs $(find stubs -name '*.java')
javac -nowarn -source 8 -target 8 -bootclasspath $JAR -classpath build/stubs -d build/classes src/home/cctv/test/*.java
java -cp $D/r8-8.13.25.jar com.android.tools.r8.D8 --min-api 10 --lib $JAR --classpath build/stubs --output build/dex $(find build/classes -name '*.class')
aapt package -f -M AndroidManifest.xml -I $JAR -A build/assets -F build/unsigned.apk
(cd build/dex && aapt add ../unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname CN=debug
apksigner sign --ks debug.keystore --ks-pass pass:android --v1-signing-enabled true --out testapp.apk build/aligned.apk
rm -rf build
