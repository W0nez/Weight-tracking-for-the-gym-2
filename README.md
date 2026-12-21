# Дневник зала 2 (Kotlin, Jetpack Compose)

Package ID: `com.example.gymweights`. Версия: `2.0.N`, versionCode `100 + N` (N — номер запуска workflow).
Не переименовывайте и не пересоздавайте `build-apk.yml`: счётчик N начнётся заново.

## Первая настройка
1. Settings → Secrets and variables → Actions: добавьте ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD.
2. Actions → Build APK → Run workflow. APK появится в Releases и Artifacts.
3. Для проверки обновлений из приложения репозиторий должен быть публичным.

## Перенос из старой версии
1. В старом приложении: Настройки → Экспорт (с фотографиями). Убедитесь, что файл есть в «Документы/GymTracker».
2. Только после этого удалите старое приложение и установите новое.
3. Настройки → Импорт копии.
