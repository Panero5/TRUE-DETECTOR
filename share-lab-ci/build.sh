#!/usr/bin/env bash
set -euo pipefail
sdk="${ANDROID_HOME:?SDK path required}"
JAVAC="$(command -v javac)"
"$JAVAC" -version
bt="$sdk/build-tools/35.0.0"
android="$sdk/platforms/android-35/android.jar"
mkdir -p out
if ! test -s out/debug.jks; then
  keytool -genkeypair -keystore out/debug.jks -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 365 -dname 'CN=True Detector isolated CI' >/dev/null 2>&1
fi
build_apk() {
 local name="$1" out="out/$1"
 mkdir -p "$out/classes" "$out/dex"
 mapfile -t sources < <(find "$name/src" -name '*.java' -type f | sort)
 "$JAVAC" -Xlint:-options -source 8 -target 8 -proc:none -bootclasspath "$android" -d "$out/classes" "${sources[@]}"
 mapfile -t classes < <(find "$out/classes" -name '*.class' -type f | sort)
 "$bt/d8" --min-api 29 --lib "$android" --output "$out/dex" "${classes[@]}"
 "$bt/aapt2" link -I "$android" --manifest "$name/AndroidManifest.xml" -A "$name/assets" -0 onnx -0 opus -o "$out/raw.apk"
 (cd "$out/dex" && zip -0q ../raw.apk classes.dex)
 "$bt/zipalign" -f 4 "$out/raw.apk" "$out/aligned.apk"
 "$bt/apksigner" sign --ks out/debug.jks --ks-pass pass:android --key-pass pass:android --out "out/$name.apk" "$out/aligned.apk"
 "$bt/apksigner" verify "out/$name.apk"
 rm "$out/raw.apk" "$out/aligned.apk"
}
build_apk receiver
build_apk fixture
for f in out/receiver.apk out/fixture.apk; do
 if "$bt/aapt2" dump permissions "$f" | grep -q 'android.permission.INTERNET'; then echo 'Unexpected Internet permission'; exit 1; fi
done
