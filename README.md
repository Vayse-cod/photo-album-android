# ФотоАльбом

Локальный Android-сортировщик фото по альбомам (Kotlin, Jetpack Compose, Room).
Приложение видит все изображения из галереи (камера, скриншоты, загрузки, папки мессенджеров),
показывает их в очереди «Разобрать» и переносит в папки-альбомы `Pictures/ФотоАльбомы/...`,
которые системная галерея показывает как альбомы.

## Возможности

- Очередь «Разобрать»: все фото и скриншоты, фильтр по источнику, поштучный разбор и мультивыбор.
- Виды очереди (переключатель в шапке, выбор сохраняется): «Список» (крупное превью 120dp),
  «Плитка» (сетка 2 колонки с большими обложками) и «Таблица» (компактные строки).
- Лист «Куда?»: выбор альбома (поиск, частые, создание нового) → уточнение «объект/место»
  (чипы шаблонов, «Без уточнения», «Своё название» с сохранением в шаблоны).
- Физический перенос: папка `Работа — Офис` или `Работа`; если объект не указан.
  Сначала `RELATIVE_PATH` через MediaStore, при отказе — копирование + удаление; имена уникализируются.
- «Оставить как есть» (скрыть из очереди) и «Удалить» (с подтверждением).
- Альбомы: обложки, счётчики, объекты, фильтры, переименование (переименовывает и папки),
  управление шаблонами объектов, удаление с выбором «вернуть фото в очередь / удалить навсегда».
- Фоновая служба (`MediaWatchService`, foreground `specialUse`) + уведомления о новых фото.
- Fallback-проверка через WorkManager (раз в 15 минут), автозапуск после перезагрузки.
- Настройки: фоновая служба, пересканирование, исключённые папки, доступы, оптимизация батареи.
- Встроенные обновления: раздел «Обновления» в настройках (и автопроверка при запуске) сверяет
  версию с последним релизом GitHub, показывает список изменений, скачивает APK с прогрессом
  и передаёт системному установщику. `INTERNET` используется только для этих запросов.
- Умное распознавание скриншотов (офлайн): Tesseract OCR (русский + английский, модели встроены
  в APK) находит на скриншотах название фильма или сериала, отбрасывает UI-шум и предлагает перенести
  в альбом «Посмотреть» → «Фильмы»/«Сериалы»: плашкой на карточке (перенос в один тап) или
  предвыбором в листе «Куда?». Альбом «Посмотреть» с объектами «Фильмы»/«Сериалы» создаётся
  автоматически; переключатель — «Умное распознавание» в настройках. Интернет для OCR не нужен.
- Первый запуск: доступ ко всем файлам, уведомления, «Разобрать существующие (N)» / «Только новые фото».

## Оформление (CachyOS × морозное стекло)

- Глубокий сине-бирюзовый фон `#04121D` с мягкими ледяными свечениями (циан `#00CCFF`,
  бирюза `#00AA88`, мятный `#66FFE7`); полупрозрачные стеклянные карточки и панели
  (`surfaceContainerLowest` = `#B3091B29` и т.д.) с тонкой ледяной рамкой `GlassStroke`
  (`#3DC7EEFF`), плавающая стеклянная нижняя навигация (`GlassBar`), плотное стекло
  листа выбора (`GlassSheet`) и закреплённая шапка настроек (`GlassHeader`).
- Шрифт Inter (SIL OFL 1.1): `app/src/main/res/font/inter_{regular,medium,semibold,bold}.ttf`,
  лицензия — `licenses/Inter-LICENSE.txt`.
- Тёмные системные бары edge-to-edge (светлые иконки), адаптивная гранёная иконка приложения
  в палитре CachyOS, акцент уведомлений `#00CCFF`.
- Онбординг с градиентной плиткой teal→cyan на стеклянной подложке, моноширинный путь назначения
  в листе выбора.

## Сборка

Требуется JDK 17 и Android SDK 35 (в этом окружении установлены в `C:\Users\Evil\Tools\jdk-17`
и `C:\Users\Evil\Android\Sdk`).

```powershell
$env:JAVA_HOME = 'C:\Users\Evil\Tools\jdk-17'
$env:ANDROID_HOME = 'C:\Users\Evil\Android\Sdk'
Set-Location C:\Users\Evil\PhotoAlbum
.\gradlew.bat assembleDebug
```

APK: `app\build\outputs\apk\debug\app-debug.apk`

Unit-тесты: `.\gradlew.bat testDebugUnitTest`

## Эмулятор

AVD: `PhotoAlbum_API_35` (Pixel 7, Android 15 / API 35).
Запуск: `C:\Users\Evil\Android\Sdk\emulator\emulator.exe -avd PhotoAlbum_API_35`

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell appops set com.evil.photoalbum MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant com.evil.photoalbum android.permission.POST_NOTIFICATIONS
adb shell am start -n com.evil.photoalbum/.MainActivity
```

## Структура

- `data/` — Room (`AlbumEntity`, `ObjectEntity`, `ProcessedMediaEntity`), `MediaRepository`
  (MediaStore, перенос, альбомы), `SettingsStore`.
- `service/` — `MediaWatchService` (foreground + ContentObserver), `BootReceiver`, `WatchWorker`.
- `notify/Notifications.kt` — каналы и уведомления.
- `update/UpdateRepository.kt` — встроенные обновления: GitHub Releases API, скачивание APK, FileProvider.
- `recognition/TesseractOcr.kt` — офлайн-OCR (Tesseract, модели `assets/tessdata/rus|eng.traineddata`).
- `util/` — `FolderNames`, `QueueViewMode`, `AppVersion`, `UiFormat`, `ScreenshotTextAnalyzer`
  (эвристики заголовков и «фильм/сериал»); кэш OCR — `data/RecognitionCache.kt`.
- `ui/` — Compose-экраны и тема «морозное стекло» (`ui/theme`): онбординг, очередь, лист, альбомы, настройки.
- `AppViewModel.kt` — единое состояние UI и операции.

## Ограничения

- Только основное хранилище (`EXTERNAL_CONTENT_URI`); SD-карты не сканируются.
- В Google Photos папки видны как «Папки на устройстве», а не облачные альбомы.
- Распознавание фильмов/сериалов работает по тексту на скриншоте (название и слова вроде
  «сериал/сезон/серия/трейлер»); по одному кадру или постеру без текста фильм не определяется.
- minSdk 30 (Android 11) — нужен для `MANAGE_EXTERNAL_STORAGE` и переноса через `RELATIVE_PATH`.
