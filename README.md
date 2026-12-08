# Курсовая 27

Программа на Java определяет тип файла по содержимому. При восстановлении создаётся копия с подходящим расширением, исходный файл не меняется.

## Запуск на Windows

[Скачать FileRecovery_27_Windows_x64.zip](https://github.com/Asurisu/kursovaya-27/releases/download/v2.0.0-windows/FileRecovery_27_Windows_x64.zip) — готовая сборка для Windows 10/11 x64. Распакуйте весь архив и запустите `start.bat`. Java 17 уже внутри; устанавливать Java и подключаться к интернету не нужно.

Для проверки выберите папку `demo/files`, нажмите «Определить», затем «Восстановить копии». Копии сохраняются отдельно от исходников.

## Сборка из исходников

Для сборки нужен JDK 17. При первом запуске Gradle скачает зависимости.

```bash
./gradlew test javadoc jar
java -jar build/libs/file-extension-recovery.jar detect demo/files
./gradlew runGui
```

На Windows вместо `./gradlew` используется `./gradlew.bat`. JavaDoc открывается в `build/docs/javadoc/index.html`, отчёт тестов — в `build/reports/tests/test/index.html`.

Чтобы собрать ZIP для Windows, выполните `./gradlew portable`, затем `python3 tools/package_windows.py`. При упаковке загружается официальный архив Temurin, если он не указан локально через `--jre`.

Условия лицензирования — в [THIRD_PARTY.md](THIRD_PARTY.md).
