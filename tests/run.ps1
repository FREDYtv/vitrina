# Запуск тестов Витрины на обычной JVM (без устройства).
#   .\tests\run.ps1 -AndroidJar C:\путь\android.jar [-JsonJar C:\путь\json.jar]
# StoreBackupTest требует библиотеку org.json (https://github.com/stleary/JSON-java); без -JsonJar он пропускается.
param(
    [Parameter(Mandatory = $true)][string]$AndroidJar,
    [string]$JsonJar = ""
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$v = Join-Path $root "src\app\vitrina"
$t = $PSScriptRoot
$javac = "javac"; $java = "java"
if ($env:JAVA_HOME) { $javac = Join-Path $env:JAVA_HOME "bin\javac.exe"; $java = Join-Path $env:JAVA_HOME "bin\java.exe" }
$work = Join-Path ([System.IO.Path]::GetTempPath()) ("vitrina-tests-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Force $work | Out-Null
$cp = $AndroidJar + $(if ($JsonJar) { ";" + $JsonJar } else { "" })
$runCp = $(if ($JsonJar) { $JsonJar + ";" } else { "" }) + $AndroidJar

function Run-Test([string]$name, [string[]]$files) {
    $out = Join-Path $work ($name + "-out")
    New-Item -ItemType Directory -Force $out | Out-Null
    & $javac -encoding UTF-8 -nowarn -cp $cp -d $out $files
    if ($LASTEXITCODE -ne 0) { throw "ошибка компиляции: $name" }
    & $java "-Dfile.encoding=UTF-8" -cp ($out + ";" + $runCp) ("app.vitrina." + $name)
    if ($LASTEXITCODE -ne 0) { throw "тест не прошёл: $name" }
}

Run-Test "UpdateMathTest" @((Join-Path $v "UpdateMath.java"), (Join-Path $t "UpdateMathTest.java"))
Run-Test "ImgCacheTest" @((Join-Path $v "ImgMath.java"), (Join-Path $v "CacheTrim.java"), (Join-Path $t "ImgCacheTest.java"))
Run-Test "RootInstallerTest" @((Join-Path $v "RootInstaller.java"), (Join-Path $t "RootInstallerTest.java"))
Run-Test "LinksTest" @((Join-Path $v "Links.java"), (Join-Path $t "LinksTest.java"))
if ($JsonJar) {
    Run-Test "StoreBackupTest" @(
        (Join-Path $v "Prefs.java"), (Join-Path $v "Backup.java"), (Join-Path $v "Favs.java"), (Join-Path $v "Recent.java"),
        (Join-Path $v "BriefStore.java"), (Join-Path $v "Models.java"), (Join-Path $v "TvSignals.java"), (Join-Path $v "T.java"),
        (Join-Path $t "StoreBackupTest.java"))
} else {
    Write-Host "StoreBackupTest пропущен: укажите -JsonJar путь\json.jar (нужна библиотека org.json)"
}
Remove-Item -Recurse -Force $work
