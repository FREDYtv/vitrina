#!/bin/bash
# Сборка Витрины. Запускать из любой папки: ./build.sh [версия] [versionCode]
#   ANDROID_JAR  — путь к android.jar API 33 (обязательно)
#   KS, KS_ALIAS, KS_PASS — свой ключ подписи (пароль только через переменную, не аргументом).
#   Без KS собирается ОТЛАДОЧНАЯ сборка с одноразовым ключом (не для публикации).
#   DEX — команда dex-компилятора: dalvik-exchange (по умолчанию) или d8
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT="$ROOT/build"
J="${ANDROID_JAR:?Укажите путь к android.jar (API 33): ANDROID_JAR=/путь/android.jar ./build.sh}"
[ -f "$J" ] || { echo "Нет файла $J"; exit 1; }
VER=${1:-1.0.0}; CODE=${2:-10}
for t in aapt zipalign apksigner javac; do command -v $t >/dev/null || { echo "Не найдена команда $t"; exit 1; }; done

rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes"
aapt package -f -m -J "$OUT/gen" -M "$ROOT/AndroidManifest.xml" -S "$ROOT/res" -I "$J" \
  --min-sdk-version 19 --target-sdk-version 33 --version-code "$CODE" --version-name "$VER" -F "$OUT/unsigned.apk"
javac --release 8 -Xlint:-options -nowarn -encoding UTF-8 -cp "$J" -d "$OUT/classes" $(find "$ROOT/src" "$OUT/gen" -name '*.java')

if [ "${DEX:-dalvik-exchange}" = "d8" ]; then
  d8 --min-api 19 --lib "$J" --output "$OUT" $(find "$OUT/classes" -name '*.class')
else
  dalvik-exchange --dex --min-sdk-version=19 --output="$OUT/classes.dex" "$OUT/classes"
fi
(cd "$OUT" && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ -n "$KS" ]; then
  : "${KS_PASS:?Задайте KS_PASS (пароль ключа)}"
  export KS_PASS
  apksigner sign --ks "$KS" ${KS_ALIAS:+--ks-key-alias "$KS_ALIAS"} --ks-pass env:KS_PASS --out "$OUT/Vitrina-$VER.apk" "$OUT/aligned.apk"
else
  echo ">>> ОТЛАДОЧНАЯ сборка: подпись одноразовым ключом, публиковать нельзя."
  keytool -genkeypair -keystore "$OUT/debug.jks" -storetype PKCS12 -alias debug -keyalg RSA -keysize 2048 \
    -validity 3650 -dname "CN=Vitrina Debug" -storepass android -keypass android >/dev/null 2>&1
  apksigner sign --ks "$OUT/debug.jks" --ks-pass pass:android --key-pass pass:android --out "$OUT/Vitrina-$VER-debug.apk" "$OUT/aligned.apk"
  VER="$VER-debug"
fi
apksigner verify --print-certs "$OUT/Vitrina-$VER.apk" | grep -E "Signer #1 certificate (SHA-256|SHA-1)"
ls -la "$OUT/Vitrina-$VER.apk"
