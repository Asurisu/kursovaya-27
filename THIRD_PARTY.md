# Сторонние компоненты

- **Apache Log4j API/Core 2.25.6** — Apache License 2.0, Apache Software Foundation: https://logging.apache.org/log4j/2.x/.
- **Gson 2.13.2** и его зависимость **Error Prone Annotations 2.41.0** — Apache License 2.0, Google: https://github.com/google/gson, https://errorprone.info/.
- **OpenJFX 17.0.21** (base, graphics, controls) — GPLv2 with Classpath Exception: https://openjfx.io/. Условия соответствующих бинарных модулей поставляются внутри оригинальных JAR в `run/lib`.
- **Gradle Wrapper 8.14.4** — Apache License 2.0: https://gradle.org/.
- **JUnit Jupiter 5.13.4** — EPL 2.0: https://junit.org/ (зависимость только для тестов, не включена в рабочий JAR).
- **TestFX OpenJFX Monocle 17.0.10** — GPLv2 with Classpath Exception: https://github.com/TestFX/Monocle (используется только в опциональной проверке интерфейса без рабочего стола).

Тексты и уведомления из исходных JAR консольных зависимостей приведены дополнительно в `licenses/`.
В разработке использована документация перечисленных технологий и спецификации форматов; исходный код сторонних приложений не заимствовался.

Для готовой сборки Windows используется **Eclipse Temurin JRE 17.0.21.1+2 для Windows x64** (OpenJDK). Среда находится в `runtime/` без изменений; лицензии и уведомления — в `runtime/legal/`.

- [Официальный выпуск Temurin и контрольные суммы](https://github.com/adoptium/temurin17-binaries/releases/tag/jdk-17.0.21.1%2B2).
- [Соответствующий архив исходного кода OpenJDK](https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.21.1%2B2/OpenJDK17U-jdk-sources_17.0.21.1_2.tar.gz).
