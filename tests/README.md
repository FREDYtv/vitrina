# Тесты (обычная JVM, без устройства)
- ImgCacheTest — расчёт размеров картинок и очистка кэша (ImgMath, CacheTrim).
- StoreBackupTest — избранное, «недавние», резервная копия. Нужна библиотека org.json
  (https://github.com/stleary/JSON-java) в classpath раньше android.jar.
Запуск: скопируйте нужные классы из src/app/vitrina и тест в каталог app/vitrina, скомпилируйте javac и запустите класс теста.
