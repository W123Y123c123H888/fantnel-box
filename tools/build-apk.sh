#!/usr/bin/env bash
# 不依赖 Gradle 的构建方式：aapt -> javac -> d8 -> aapt add -> zipalign -> apksigner
#
# 适合：手机上的 Termux/DSH 环境、只有 build-tools 没有 Android Studio 的机器。
# 需要的工具通过环境变量指定（都有默认探测）：
#   JAVA JAVAC ANDROID_JAR AAPT ZIPALIGN APKSIGNER_JAR D8_JAR
# 例：
#   JAVA=$PREFIX/extensions/openjdk-17/lib/jvm/java-17-openjdk/bin/java \
#   JAVAC=$PREFIX/extensions/openjdk-17/lib/jvm/java-17-openjdk/bin/javac \
#   AAPT=$HOME/toolsdk/bin/aapt ./tools/build-apk.sh
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT=$PWD

JAVA=${JAVA:-java}
JAVAC=${JAVAC:-javac}
ANDROID_JAR=${ANDROID_JAR:-$HOME/android.jar}
AAPT=${AAPT:-aapt}
ZIPALIGN=${ZIPALIGN:-zipalign}
APKSIGNER_JAR=${APKSIGNER_JAR:-apksigner.jar}
D8_JAR=${D8_JAR:-d8.jar}
FRAMEWORK_RES=${FRAMEWORK_RES:-/system/framework/framework-res.apk}

OUT=$ROOT/build
rm -rf "$OUT/out" "$OUT/dex" "$OUT/flat"
mkdir -p "$OUT/out" "$OUT/dex" "$OUT/flat"

echo "== 1/6 生成带 package 的清单（AGP 8 版清单本身不带 package）"
sed 's|<manifest |<manifest package="com.fantnel.box" |' \
    app/src/main/AndroidManifest.xml > "$OUT/flat/AndroidManifest.xml"

echo "== 2/6 javac"
"$JAVAC" -nowarn -source 8 -target 8 -classpath "$ANDROID_JAR" -d "$OUT/out" \
    $(find app/src/main/java -name '*.java')

echo "== 3/6 aapt 打包资源"
"$AAPT" package -f \
    -M "$OUT/flat/AndroidManifest.xml" \
    -S app/src/main/res \
    -A app/src/main/assets \
    -I "$FRAMEWORK_RES" \
    -0 dat \
    -F "$OUT/app-unaligned.apk"

echo "== 4/6 d8"
"$JAVA" -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --min-api 24 --lib "$ANDROID_JAR" --output "$OUT/dex" \
    $(find "$OUT/out" -name '*.class')

echo "== 5/6 合并 classes.dex + zipalign"
cp "$OUT/app-unaligned.apk" "$OUT/app-with-dex.apk"
cp "$OUT/dex/classes.dex" "$OUT/classes.dex"
( cd "$OUT" && "$AAPT" add app-with-dex.apk classes.dex >/dev/null )
"$ZIPALIGN" -f 4 "$OUT/app-with-dex.apk" "$OUT/app-aligned.apk"

echo "== 6/6 签名"
KS=${KS:-$ROOT/fantnel.keystore}
KS_PASS=${KS_PASS:-fantnelbox}
if [ ! -f "$KS" ]; then
  KEYTOOL=$(dirname "$JAVAC")/keytool
  "$KEYTOOL" -genkeypair -keystore "$KS" -alias fantnel -keyalg RSA -keysize 2048 \
    -validity 20000 -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -dname "CN=Fantnel Box, OU=Fantnel, O=Fantnel, C=CN" >/dev/null 2>&1
fi
"$JAVA" -jar "$APKSIGNER_JAR" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
    --out "$OUT/FantnelBox.apk" "$OUT/app-aligned.apk"

rm -f "$OUT/app-unaligned.apk" "$OUT/app-with-dex.apk" "$OUT/app-aligned.apk" "$OUT/classes.dex"
ls -lh "$OUT/FantnelBox.apk"
echo "OK"
