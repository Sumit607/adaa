#!/bin/bash
# Builds Adaa.apk with the Android SDK tools packaged by Ubuntu (aapt2, dx, zipalign, apksigner).
set -euo pipefail
ROOT=/home/claude/adaa
SDKJAR=/home/claude/sdk/ap/android-34/android.jar
OUT=$ROOT/build
VERSION_CODE=${VERSION_CODE:-1}
VERSION_NAME=${VERSION_NAME:-1.0}
rm -rf $OUT && mkdir -p $OUT/classes $OUT/gen
M=$ROOT/app/src/main

# 1. resources
aapt2 compile --dir $M/res -o $OUT/res.zip
sed 's#<manifest xmlns:android="http://schemas.android.com/apk/res/android">#<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.adaa.studio">#' $M/AndroidManifest.xml > $OUT/AndroidManifest.xml
aapt2 link -o $OUT/unsigned.apk -I $SDKJAR --manifest $OUT/AndroidManifest.xml -A $M/assets \
  --min-sdk-version 29 --target-sdk-version 34 --version-code $VERSION_CODE --version-name $VERSION_NAME \
  --java $OUT/gen $OUT/res.zip

# 2. java -> class (Java 8 bytecode, no lambdas) -> dex
javac -source 8 -target 8 -Xlint:-options -nowarn -encoding UTF-8 -bootclasspath $SDKJAR -d $OUT/classes \
  $(find $M/java $OUT/gen -name '*.java') 2>&1 | grep -v -E "Picked up|^Note:" || true
test -f $OUT/classes/com/adaa/studio/ui/MainActivity.class
dalvik-exchange --dex --min-sdk-version=26 --output=$OUT/classes.dex $OUT/classes
(cd $OUT && zip -q unsigned.apk classes.dex)

# 3. align + sign (v1 + v2 + v3)
zipalign -p -f 4 $OUT/unsigned.apk $OUT/aligned.apk
KS=$ROOT/release.keystore
if [ ! -f $KS ]; then
  keytool -genkeypair -keystore $KS -storepass adaa-local -keypass adaa-local -alias adaa \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Adaa, O=Adaa, C=IN" 2>&1 | grep -v Picked || true
fi
apksigner sign --ks $KS --ks-pass pass:adaa-local --key-pass pass:adaa-local --ks-key-alias adaa \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out $OUT/Adaa.apk $OUT/aligned.apk
echo "built $OUT/Adaa.apk ($(du -h $OUT/Adaa.apk | cut -f1))"
