#!/usr/bin/env bash
# Compila JARVIS Simple sin Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Descarga la cadena oficial (Temurin JDK 17 y Android SDK) solo si falta.
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TOOLCHAIN="$PROJECT_DIR/toolchain"
SDK="$TOOLCHAIN/sdk"
BUILD_TOOLS="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT_DIR="$PROJECT_DIR/build"
FINAL_APK="${OUTPUT_APK:-$PROJECT_DIR/../your_files/jarvis-simple.apk}"
KEYSTORE="$PROJECT_DIR/debug.keystore"

mkdir -p "$TOOLCHAIN" "$OUT_DIR" "$(dirname "$FINAL_APK")"

if command -v java >/dev/null 2>&1 && command -v javac >/dev/null 2>&1; then
  echo "Usando el JDK del sistema: $(java -version 2>&1 | head -1)"
elif [ ! -x "$TOOLCHAIN/jdk/bin/java" ]; then
  echo "Descargando Temurin JDK 17..."
  curl -fsSL -o "$TOOLCHAIN/jdk.tar.gz" \
    "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse"
  mkdir -p "$TOOLCHAIN/jdk"
  tar xzf "$TOOLCHAIN/jdk.tar.gz" -C "$TOOLCHAIN/jdk" --strip-components=1
fi
if [ -x "$TOOLCHAIN/jdk/bin/java" ] && ! command -v javac >/dev/null 2>&1; then
  export JAVA_HOME="$TOOLCHAIN/jdk"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
# SDK del sistema (CI) si existe
for sdk_candidate in "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}"; do
  if [ -n "$sdk_candidate" ] && [ -f "$sdk_candidate/platforms/android-34/android.jar" ]; then
    SDK="$sdk_candidate"
    ANDROID_JAR="$SDK/platforms/android-34/android.jar"
    latest_bt="$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)"
    if [ -n "$latest_bt" ]; then BUILD_TOOLS="${latest_bt%/}"; fi
    echo "Usando el Android SDK del sistema: $SDK (build-tools: $BUILD_TOOLS)"
    break
  fi
done

if [ ! -f "$ANDROID_JAR" ]; then
  echo "Descargando plataforma Android 34 oficial..."
  curl -fsSL -o "$TOOLCHAIN/platform34.zip" \
    "https://dl.google.com/android/repository/platform-34-ext7_r03.zip"
  rm -rf /tmp/jarvis-plat34 && mkdir -p /tmp/jarvis-plat34 "$SDK/platforms"
  unzip -q "$TOOLCHAIN/platform34.zip" -d /tmp/jarvis-plat34
  cp -r /tmp/jarvis-plat34/android-34 "$SDK/platforms/android-34"
fi

if [ ! -x "$BUILD_TOOLS/aapt2" ]; then
  echo "Descargando build-tools 34.0.0 oficiales..."
  curl -fsSL -o "$TOOLCHAIN/buildtools34.zip" \
    "https://dl.google.com/android/repository/build-tools_r34-linux.zip"
  rm -rf /tmp/jarvis-bt34 && mkdir -p /tmp/jarvis-bt34 "$SDK/build-tools"
  unzip -q "$TOOLCHAIN/buildtools34.zip" -d /tmp/jarvis-bt34
  cp -r /tmp/jarvis-bt34/android-14 "$BUILD_TOOLS"
  chmod +x "$BUILD_TOOLS"/*
fi

echo "Generando iconos..."
python3 "$PROJECT_DIR/make_icons.py"

echo "Compilando recursos..."
rm -rf "$OUT_DIR/compiled" "$OUT_DIR/classes" "$OUT_DIR/dex"
mkdir -p "$OUT_DIR/compiled" "$OUT_DIR/classes" "$OUT_DIR/dex"
"$BUILD_TOOLS/aapt2" compile --dir "$PROJECT_DIR/res" -o "$OUT_DIR/compiled/res.zip"
"$BUILD_TOOLS/aapt2" link -o "$OUT_DIR/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 2 --version-name 1.1 \
  "$OUT_DIR/compiled/res.zip"

echo "Compilando Java..."
find "$PROJECT_DIR/src" -name '*.java' > "$OUT_DIR/sources.txt"
javac -source 8 -target 8 -encoding UTF-8 -nowarn \
  -classpath "$ANDROID_JAR" \
  -d "$OUT_DIR/classes" @"$OUT_DIR/sources.txt"

echo "Generando DEX..."
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 26 \
  --output "$OUT_DIR/dex" $(find "$OUT_DIR/classes" -name '*.class')

echo "Empaquetando..."
cp "$OUT_DIR/unsigned.apk" "$OUT_DIR/with-dex.apk"
(cd "$OUT_DIR/dex" && zip -q "$OUT_DIR/with-dex.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$OUT_DIR/with-dex.apk" "$OUT_DIR/aligned.apk"

# Firma: 1) secretos de CI, 2) keystore.properties local (clave de publicación),
# 3) clave de depuración solo para desarrollo local sin clave de publicación.
SIGN_KS=""; SIGN_PASS=""; SIGN_ALIAS=""
if [ -n "${JARVIS_KEYSTORE_BASE64:-}" ]; then
  if [ -z "${JARVIS_KEYSTORE_PASSWORD:-}" ]; then
    echo "ERROR: falta el secreto JARVIS_KEYSTORE_PASSWORD." >&2; exit 1
  fi
  echo "$JARVIS_KEYSTORE_BASE64" | base64 -d > "$OUT_DIR/ci-release.keystore"
  SIGN_KS="$OUT_DIR/ci-release.keystore"
  SIGN_PASS="$JARVIS_KEYSTORE_PASSWORD"
  SIGN_ALIAS="${JARVIS_KEY_ALIAS:-jarvis}"
  echo "Firmando con la clave de publicación (secretos de CI)..."
elif [ -f "$PROJECT_DIR/keystore.properties" ]; then
  get_prop() { grep -E "^$1=" "$PROJECT_DIR/keystore.properties" | head -1 | cut -d= -f2-; }
  SIGN_KS="$PROJECT_DIR/$(get_prop storeFile)"
  SIGN_PASS="$(get_prop storePassword)"
  SIGN_ALIAS="$(get_prop keyAlias)"
  echo "Firmando con la clave de publicación local..."
else
  if [ ! -f "$KEYSTORE" ]; then
    echo "Generando clave de depuración local..."
    keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android -keypass android \
      -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=JARVIS Simple Debug,O=Jose Lugo,C=CO" >/dev/null
  fi
  SIGN_KS="$KEYSTORE"; SIGN_PASS="android"; SIGN_ALIAS="androiddebugkey"
  echo "AVISO: firmando con clave de depuración (solo desarrollo local)." >&2
fi

"$BUILD_TOOLS/apksigner" sign --ks "$SIGN_KS" --ks-pass "pass:$SIGN_PASS" \
  --ks-key-alias "$SIGN_ALIAS" --key-pass "pass:$SIGN_PASS" \
  --out "$FINAL_APK" "$OUT_DIR/aligned.apk"
rm -f "$OUT_DIR/ci-release.keystore"

echo "Verificando firma..."
"$BUILD_TOOLS/apksigner" verify --verbose "$FINAL_APK"
echo "Datos del APK:"
"$BUILD_TOOLS/aapt2" dump badging "$FINAL_APK" | sed -n '1,8p'
echo "Permisos:"
"$BUILD_TOOLS/aapt2" dump permissions "$FINAL_APK" || true
ls -lh "$FINAL_APK"
echo "APK_LISTO: $FINAL_APK"
