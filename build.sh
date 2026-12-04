#!/usr/bin/env bash
set -euo pipefail

echo "--- Starting Android Build ---"

# Restore keystore
echo "Restoring keystore..."
echo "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" | base64 -d > release.keystore

BUILD_APP() {
    local APP_NAME=$1
    local SRC_DIR=$2
    local RES_DIR=$3
    local MANIFEST=$4
    local PACKAGE_PATH=$5
    
    echo "Building $APP_NAME..."
    local GEN_DIR="gen_$APP_NAME"
    local CLASSES_DIR="classes_$APP_NAME"
    
    rm -rf "$GEN_DIR" "$CLASSES_DIR"
    mkdir -p "$GEN_DIR" "$CLASSES_DIR"
    
    aapt2 compile --dir "$RES_DIR" -o "$GEN_DIR/res.zip"
    aapt2 link -o "$GEN_DIR/base.apk" -I android.jar --manifest "$MANIFEST" --java "$GEN_DIR" --auto-add-overlay "$GEN_DIR/res.zip"
    
    javac -source 8 -target 8 -bootclasspath android.jar -d "$CLASSES_DIR" -classpath "$CLASSES_DIR" \
      "$GEN_DIR/$PACKAGE_PATH/R.java" \
      $(find "$SRC_DIR" -name "*.java")
      
    d8 --lib android.jar --output "$CLASSES_DIR" $(find "$CLASSES_DIR" -name "*.class")
    
    cp "$GEN_DIR/base.apk" "$APK_DIR/${APP_NAME}_unsigned.apk"
    cd "$CLASSES_DIR"
    zip -q -r "../$APK_DIR/${APP_NAME}_unsigned.apk" classes.dex
    cd ..
    
    zipalign -f 4 "$APK_DIR/${APP_NAME}_unsigned.apk" "$APK_DIR/${APP_NAME}_aligned.apk"
    
    apksigner sign --ks release.keystore --ks-key-alias apptv_m92 --ks-pass "pass:m92pass" --key-pass "pass:m92pass" \
      --out "$APK_DIR/${APP_NAME}_signed.apk" "$APK_DIR/${APP_NAME}_aligned.apk"
}

APK_DIR="apk"
rm -rf "$APK_DIR"
mkdir -p "$APK_DIR"

BUILD_APP "AppTV_Link" "tv-app/src" "tv-app/res" "tv-app/AndroidManifest.xml" "com/apptv/m92"
BUILD_APP "AppTV_Remote" "phone-app/src" "phone-app/res" "phone-app/AndroidManifest.xml" "com/apptv/remote"

echo "--- Build Finished Successfully ---"
ls -lh "$APK_DIR"
