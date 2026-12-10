#!/bin/bash
# Builds the Adaa Android app (thin app around adaa-flax.vercel.app) with Ubuntu's Android tools.
set -euo pipefail
S=/home/claude/adaa/shell
SDKJAR=/home/claude/sdk/ap/android-34/android.jar
OUT=$S/build
VERSION_CODE=${VERSION_CODE:-3}
VERSION_NAME=${VERSION_NAME:-2.0}
rm -rf $OUT && mkdir -p $OUT/classes $OUT/gen
aapt2 compile --dir $S/res -o $OUT/res.zip
aapt2 link -o $OUT/unsigned.apk -I $SDKJAR --manifest $S/AndroidManifest.xml --min-sdk-version 29 --target-sdk-version 34 \
  --version-code $VERSION_CODE --version-name $VERSION_NAME --java $OUT/gen $OUT/res.zip
javac -source 8 -target 8 -Xlint:-options -nowarn -encoding UTF-8 -bootclasspath $SDKJAR -d $OUT/classes $(find $S/src $OUT/gen -name '*.java') 2>&1 | grep -v -E "Picked up|^Note:" || true
test -f $OUT/classes/com/adaa/studio/MainActivity.class
if javap -c -p $(find $OUT/classes -name '*.class') | grep -q invokedynamic; then echo "lambdas are not supported by dx"; exit 1; fi
dalvik-exchange --dex --min-sdk-version=26 --output=$OUT/classes.dex $OUT/classes
(cd $OUT && zip -q unsigned.apk classes.dex)
zipalign -p -f 4 $OUT/unsigned.apk $OUT/aligned.apk
apksigner sign --ks /home/claude/adaa/release.keystore --ks-pass pass:adaa-local --key-pass pass:adaa-local --ks-key-alias adaa \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out $OUT/Adaa.apk $OUT/aligned.apk
apksigner verify $OUT/Adaa.apk
echo "built $OUT/Adaa.apk ($(du -h $OUT/Adaa.apk | cut -f1))"
