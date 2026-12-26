#!/usr/bin/env bash
# Builds duskdial.apk, in Termux or with the Android SDK (ANDROID_HOME).
# Termux needs: openjdk-17 aapt2 d8 apksigner
#   PLAY=1    store build: without the permissions the updater needs, so it is off
#   BUNDLE=1  also make duskdial.aab; needs BUNDLETOOL=/path/to/bundletool.jar
#   KEYSTORE, KEYSTORE_PASS  signing key (default debug.keystore / android)
set -euo pipefail
cd "$(dirname "$0")"
if [ -n "${ANDROID_HOME:-}" ]; then
    tools=$ANDROID_HOME/build-tools/$(ls "$ANDROID_HOME/build-tools" | sort -V | tail -1)
    export PATH=$tools:$PATH
    JAR=$ANDROID_HOME/platforms/$(ls "$ANDROID_HOME/platforms" | sort -V | tail -1)/android.jar
    RES=$JAR
else
    JAR=$PREFIX/share/java/android.jar
    # Termux's android.jar only has classes; resources come from the phone itself.
    RES=/system/framework/framework-res.apk
fi
KEYSTORE=${KEYSTORE:-debug.keystore}
KEYSTORE_PASS=${KEYSTORE_PASS:-android}

rm -rf build && mkdir -p build/classes build/dex
cp AndroidManifest.xml build/AndroidManifest.xml
if [ "${PLAY:-}" = 1 ]; then
    sed -i -e '/android.permission.INTERNET/d' -e '/android.permission.REQUEST_INSTALL_PACKAGES/d' build/AndroidManifest.xml
fi
aapt2 compile --dir res -o build/res.zip
link=(aapt2 link -I "$RES" --manifest build/AndroidManifest.xml -A assets build/res.zip)
"${link[@]}" --java build/gen -o build/base.apk
javac --release 8 -nowarn -cp "$JAR" -d build/classes $(find src build/gen -name '*.java')
d8 --release --min-api 28 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && jar uf ../base.apk classes.dex)
if command -v zipalign >/dev/null; then
    zipalign -f 4 build/base.apk build/aligned.apk
    mv build/aligned.apk build/base.apk
fi

# Keep the key: Android only installs updates signed with the same one.
[ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" \
    -keypass "$KEYSTORE_PASS" -alias duskdial -keyalg RSA -validity 10000 -dname CN=Duskdial
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KEYSTORE_PASS" --out duskdial.apk build/base.apk
rm -f duskdial.apk.idsig
apksigner verify duskdial.apk && ls -l duskdial.apk

if [ "${BUNDLE:-}" = 1 ]; then
    "${link[@]}" --proto-format -o build/proto.apk
    mkdir -p build/module && (cd build/module && unzip -q ../proto.apk && mkdir -p manifest dex &&
        mv AndroidManifest.xml manifest/ && cp ../dex/classes.dex dex/ && zip -q -r ../module.zip .)
    java -jar "$BUNDLETOOL" build-bundle --modules=build/module.zip --output=duskdial.aab --overwrite
    jarsigner -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" duskdial.aab duskdial >/dev/null
    ls -l duskdial.aab
fi
