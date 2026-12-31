# Тесты (обычная JVM, без устройства)

| Тест | Что проверяет | Что нужно |
|---|---|---|
| `UpdateMathTest` | сравнение версий, SHA-256 из релиза, текст «что нового» (`UpdateMath`) | ничего |
| `ImgCacheTest` | расчёт размеров картинок и очистка кеша (`ImgMath`, `CacheTrim`) | ничего |
| `RootInstallerTest` | сборка команд `pm` для root-установки, разбор ответа, объяснения ошибок (`RootInstaller`) | ничего |
| `LinksTest` | разбор ссылок RuStore `catalog/app`, `apps.rustore.ru/app`, `instruction?utm_campaign` (`Links.parseUrl`) | `android.jar` для компиляции (`Links` содержит метод с `Uri`) |
| `StoreBackupTest` | избранное, «недавние», резервная копия и восстановление (`Favs`, `Recent`, `BriefStore`, `Backup`, `Prefs`) | `android.jar` для компиляции и библиотека [org.json](https://github.com/stleary/JSON-java) в classpath раньше `android.jar` |

## Запуск

Windows (PowerShell):

    .\tests\run.ps1 -AndroidJar C:\путь\android.jar -JsonJar C:\путь\json.jar

Linux/macOS:

    ANDROID_JAR=/путь/android.jar JSON_JAR=/путь/json.jar ./tests/run.sh

Без `-JsonJar`/`JSON_JAR` тест `StoreBackupTest` пропускается. Скрипты не трогают исходники: копируют нужные
классы во временную папку, компилируют `javac` и запускают тест.

Вручную: скопируйте классы из `src/app/vitrina` и файл теста в каталог `app/vitrina`, скомпилируйте `javac`
с `android.jar` в classpath (для `StoreBackupTest` — ещё и с `org.json`) и запустите класс теста, например
`java app.vitrina.UpdateMathTest`.
