#!/usr/bin/env bash
set -euo pipefail

echo "--- Starting Android Build ---"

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
