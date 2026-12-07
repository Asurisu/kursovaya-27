# Курсовая 27

Программа на Java определяет тип файла по его содержимому. При восстановлении создаётся копия с подходящим расширением. Исходный файл не меняется.

## Как запустить

Нужен JDK 17. При первой сборке Gradle скачает зависимости. Из папки проекта запустите:

```bash
./gradlew runGui
```

На Windows в PowerShell используйте `./gradlew.bat runGui`. Для проверки выберите папку `demo/files`, нажмите «Определить», затем «Восстановить копии».

## Сборка и тесты

```bash
./gradlew test javadoc jar
java -jar build/libs/file-extension-recovery.jar detect demo/files
java -jar build/libs/file-extension-recovery.jar restore demo/files -o recovered
```

На Windows вместо `./gradlew` используйте `./gradlew.bat`. JavaDoc находится в `build/docs/javadoc/index.html`, результаты тестов — в `build/reports/tests/test/index.html`.

Задача `portable` собирает файлы для запуска без Gradle. Для скриптов `start-gui.bat` (Windows x64) и `start-gui.sh` (Linux x64) скопируйте содержимое `build/portable` в папку `run` в корне проекта.

Список зависимостей и лицензий — в [THIRD_PARTY.md](THIRD_PARTY.md).
