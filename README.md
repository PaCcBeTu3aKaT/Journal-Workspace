# Орбита 0.7.0 Alpha Refinement VIII

Локальная учебная рабочая среда. Текущая версия: Integration Settings Fix.

- Рабочий план, задания и календарь
- Заметки с форматированием и списками
- Директории, редактор кода и предпросмотр учебных материалов
- Локальные Git-операции через JGit
- Профили, облачные хранилища и резервирование

## Запуск

Требуются JDK 27 и JavaFX 27. Gradle Wrapper использует Gradle 9.9.4. Локальные библиотеки находятся в `libs/`. PDFBox хранится в сжатом виде (`.jar.gz`); Gradle при первом запуске автоматически восстановит оригинальный JAR с проверкой SHA-256.

Windows: запустите `RUN_WINDOWS.bat`. Для сборки, тестов и создания автономной папки предназначены `BUILD_WINDOWS.bat`, `TEST_WINDOWS.bat` и `PACKAGE_WINDOWS.bat`.

Linux и macOS: `./gradlew run`; тесты: `./gradlew test`. Укажите `JAVA_HOME` и `JAVAFX_HOME`, если SDK не найдены автоматически. Для автономной сборки переносите весь каталог приложения. Подробнее о пакетах: [docs/RELEASE_PACKAGES.md](docs/RELEASE_PACKAGES.md).

## OAuth

Публичный репозиторий не содержит секретов OAuth. Для входа Google/Диска через свою desktop-регистрацию укажите одновременно `ORBITA_GOOGLE_CLIENT_ID` и `ORBITA_GOOGLE_CLIENT_SECRET` в окружении. Для Яндекс ID используйте `ORBITA_YANDEX_CLIENT_ID` и при необходимости `ORBITA_YANDEX_CLIENT_SECRET`. Отдельные регистрации Диска можно указать с префиксами `ORBITA_GOOGLE_DRIVE_` и `ORBITA_YANDEX_DRIVE_`.

Google: Desktop app, Drive API и scopes `openid profile email`, `https://www.googleapis.com/auth/drive`. Callback: `http://127.0.0.1:<свободный порт>/orbita/oauth`. Яндекс: callback `http://127.0.0.1:53682/orbita/oauth`, PKCE. Не добавляйте секреты, токены и профили пользователей в коммиты.

## Integration Settings Fix

Исправлено открытие настроек при привязанном дополнительном аккаунте. Восстановлены прежние стили директорий, карточек и пользовательских тем. Сохранены функции предыдущей интеграционной сборки.
