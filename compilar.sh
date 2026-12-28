#!/bin/sh
# Requer (Ubuntu/Debian): aapt dalvik-exchange zipalign apksigner android-sdk-platform-23 android-framework-res openjdk
set -e
: "${AUDIX_KS_PASS:?defina AUDIX_KS_PASS com a senha do keystore}"
export AUDIX_KS_PASS
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/classes build/gen
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I /usr/share/android-framework-res/framework-res.apk
javac -nowarn -encoding utf-8 --release 8 -cp /usr/lib/android-sdk/platforms/android-23/android.jar -d build/classes src/com/audix/*.java build/gen/com/audix/R.java
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -A assets -I /usr/share/android-framework-res/framework-res.apk -F build/base.apk
(cd build && aapt add base.apk classes.dex >/dev/null)
zipalign -f -p 4 build/base.apk build/alinhado.apk
[ -f audix.keystore ] || keytool -genkeypair -keystore audix.keystore -storepass:env AUDIX_KS_PASS -keypass:env AUDIX_KS_PASS -alias audix -keyalg RSA -keysize 2048 -validity 10000 -dname CN=audix
apksigner sign --ks audix.keystore --ks-pass env:AUDIX_KS_PASS --out audix.apk build/alinhado.apk
