# TorrServer Control

Android-приложение для локального управления TorrServer на rooted Pixel 6a через Magisk `su`.

## Возможности

- Статус root и процесса конкретного бинарника `/data/adb/torrserver/TorrServer`.
- Запуск, штатная остановка (SIGTERM с SIGKILL только после 10-секундного тайм-аута), перезапуск.
- Настраиваемый порт (по умолчанию `8090`).
- Переключатель SOCKS5: включён — передаются `--proxyurl socks5://127.0.0.1:10808 --proxymode tracker`; выключен — параметры прокси не передаются.
- Установка/отключение отдельного Magisk `service.d` hook для автозапуска.
- Кнопка открытия веб-админки TorrServer во внешнем браузере по адресу `http://127.0.0.1:<порт>/`.
- Бинарник TorrServer и каталог данных не изменяются.

## Конфигурация Pixel

- Бинарник: `/data/adb/torrserver/TorrServer`
- Данные: `/data/adb/torrserver/data`
- Bind IP: `192.168.1.50`
- Порт по умолчанию: `8090`
- SOCKS5: `127.0.0.1:10808`, режим `tracker`

Magisk `service.d` hook запускает TorrServer напрямую при загрузке, без привязки к имени сетевого интерфейса и без ожидания IP или SOCKS5. Сервер сам выполняет привязку к заданному адресу.

## Сборка на macOS

Требуется JDK 17, Android SDK (platform 35), ADB и Gradle Wrapper 8.9. Android Studio не требуется.

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Debug package: `com.ttanga.torrservercontrol.debug`.

## Публикация APK

Обычный push в `main` не запускает сборку и не публикует релиз.

Для публикации:
1. Откройте **Actions → Publish Android APK → Run workflow**.
2. Укажите версию в формате `MAJOR.MINOR.PATCH`, например `1.0.0`.
3. Запустите workflow.

Workflow собирает APK из текущего `main`, задаёт указанную версию внутри APK, создаёт тег `v1.0.0` и GitHub Release с APK во вложении. Версию, тег которой уже существует, повторно опубликовать нельзя. Собранный APK также доступен как Actions artifact в течение 30 дней.

Release APK пока подписывается временным debug keystore runner'а. Для постоянных обновлений поверх установленного release APK настройте постоянный приватный keystore через GitHub Secrets. Не коммитьте keystore или пароли.

## Безопасность

- Управляются только процессы, у которых первый аргумент cmdline точно равен `/data/adb/torrserver/TorrServer`.
- Остановка сначала SIGTERM; SIGKILL только после тайм-аута.
- Скрипт и конфиг хранятся отдельно в `/data/adb/torrserver-control`.
- Используется уникальный hook `torrserver-control-service.sh`; существующие сторонние скрипты не меняются.
