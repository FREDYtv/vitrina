#!/usr/bin/env bash
# Запуск тестов Витрины на обычной JVM (без устройства):
#   ANDROID_JAR=/путь/android.jar [JSON_JAR=/путь/json.jar] ./tests/run.sh
# StoreBackupTest требует библиотеку org.json (https://github.com/stleary/JSON-java); без JSON_JAR он пропускается.
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
V="$ROOT/src/app/vitrina"
T="$ROOT/tests"
: "${ANDROID_JAR:?Укажите ANDROID_JAR — путь к android.jar}"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
CP="$ANDROID_JAR${JSON_JAR:+:$JSON_JAR}"
RUNCP="${JSON_JAR:+$JSON_JAR:}$ANDROID_JAR"
run() {
    local name="$1"; shift
    local out="$WORK/$name"; mkdir -p "$out"
    javac -encoding UTF-8 -nowarn -cp "$CP" -d "$out" "$@"
    java -Dfile.encoding=UTF-8 -cp "$out:$RUNCP" "app.vitrina.$name"
}
run UpdateMathTest "$V/UpdateMath.java" "$T/UpdateMathTest.java"
run ImgCacheTest "$V/ImgMath.java" "$V/CacheTrim.java" "$T/ImgCacheTest.java"
run RootInstallerTest "$V/RootInstaller.java" "$T/RootInstallerTest.java"
run LinksTest "$V/Links.java" "$T/LinksTest.java"
if [ -n "$JSON_JAR" ]; then
    run StoreBackupTest "$V/Prefs.java" "$V/Backup.java" "$V/Favs.java" "$V/Recent.java" "$V/BriefStore.java" \
        "$V/Models.java" "$V/TvSignals.java" "$V/T.java" "$T/StoreBackupTest.java"
else
    echo "StoreBackupTest пропущен: задайте JSON_JAR (библиотека org.json)"
fi
