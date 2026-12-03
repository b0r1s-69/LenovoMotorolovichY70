> **English build:** this fork adds an English localization layer on top of the upstream sources.
> Downloads and build instructions: [EN_BUILD.md](EN_BUILD.md) · releases on the
> [fork's Releases page](https://github.com/b0r1s-69/LenovoMotorolovichY70/releases).
> The app sources below are untouched upstream code.

<p align="center">
  <img src="logo.png" width="128" height="128" alt="LenovoMotorolovichY70 Logo">
</p>

<h1 align="center">LenovoMotorolovichY70 v3.4</h1>

<p align="center">
  <a href="https://github.com/f1rzen-n"><img src="https://img.shields.io/badge/Author-nik.reneyj%20(@f1rzen--n)-blueviolet.svg" alt="Author"></a>
  <a href="#"><img src="https://img.shields.io/badge/Version-v3.4-purple.svg" alt="Version"></a>
  <a href="#"><img src="https://img.shields.io/badge/Platform-Android%2012%2B-green.svg" alt="Platform"></a>
  <a href="#"><img src="https://img.shields.io/badge/Device-Lenovo%20Legion%20Y70%20%7C%20Moto%20Edge%2070%20Max-blue.svg" alt="Device"></a>
  <a href="#"><img src="https://img.shields.io/badge/SoC-Snapdragon%208%2B%20Gen%201-orange.svg" alt="SoC"></a>
  <a href="#"><img src="https://img.shields.io/badge/Access-Shizuku%20(No%20Root)%20%7C%20Root-red.svg" alt="Access"></a>
  <a href="#"><img src="https://img.shields.io/badge/APK%20Size-~1060%20KB-brightgreen.svg" alt="APK Size"></a>
  <a href="#"><img src="https://img.shields.io/badge/Telemetry-None%20%2F%20No%20Ads-success.svg" alt="Telemetry"></a>
  <a href="https://4pda.to/forum/index.php?showtopic=1121132"><img src="https://img.shields.io/badge/Forum-4PDA-blue.svg" alt="4PDA"></a>
</p>

<p align="center">
  Набор системных твиков и утилит для смартфонов <b>Lenovo Legion Y70</b> и <b>Motorola Edge 70 Max</b> (Android 12+).<br>
  Работает через <b>Shizuku</b> (без Root) или с правами <b>Root</b> (Magisk / KernelSU / APatch). Без рекламы и аналитики.
</p>

---

## Возможности

### 1. Дисплей, шрифт и DPI
* **Разрешение:** переключение между QHD+ (1440p), FHD+ (1080p) и HD+ (720p).
* **Тонкий масштаб шрифта и UI:** плавная настройка `font_scale` (`0.70×–1.50×`, шаг `0.01×`) и текущего `DPI` (шаг `1 DPI`) без Root.
* **Плотность (DPI):** ручная регулировка ползунком или готовые пресеты под каждое разрешение.
* **Частота обновления:** фиксация 144 / 120 / 90 / 60 Гц или авто.
* **Защита от сбоев:** автоматический откат разрешения через 15 секунд при отсутствии подтверждения.
* **Плитки шторки:** динамические тайлы переключения герцовки и разрешения из быстрых настроек.

### 2. Умное затухание Always On Display
* Главный тумблер полного отключения AOD (`doze_always_on`) и 6 системных AOD-переключателей без Root.
* Настраиваемый таймер гашения AOD (5с / 10с / 15с / 30с / 60с) и сохранение AOD на зарядке.

### 3. Экран, защита глаз и калибровка OLED RGB
* **DC Dimming:** переключение аппаратного режима без мерцания через `/sys/class/drm/card0-DSI-1/panelDC` (Root).
* **Анти-шлейф OLED (Black Floor Lift):** программное смещение чёрного (`#000000 → #030303–#060606`) через ColorMatrix / HWC-оверлей с кнопкой паузы в уведомлении и предупреждением о `FLAG_WINDOW_IS_OBSCURED` на Android 12+.
* **Калибровка RGB (`global_color_rgb`):** ползунки R/G/B и готовые пресеты без Root через Shizuku.

### 4. Звук и тихий режим по расписанию
* Отключение абсолютной громкости Bluetooth и обход ограничителя безопасной громкости без Root + модуль `ksu_bt_audio` (20 шагов громкости под Root, совместно с [serega0001](https://4pda.to/forum/index.php?showuser=3535306)).
* **Тихий режим по расписанию (без Root):** пользовательские профили (`Без звука`, `Вибрация`, `Не беспокоить DND`), ночные интервалы через полночь, дни недели Пн–Вс и опция приглушения мультимедиа.
* Быстрый вызов Motorola Multi-Volume и Dolby Atmos.

### 5. Питание, телеметрия АКБ и Bypass Charging
* Переключение контроллера питания в режим обхода батареи (Bypass Charging) через прямой вызов `IMotoExtendService` и реальные узлы PMIC Glink (`direct_power_supply`, `force_charging_disable`, `force_charger_suspend`) под Root (`KernelSU / KSU Next`).
* Подробная телеметрия АКБ без Root: ток (мА), мощность (Вт), `SoH`, циклы, ёмкость, `SoT`, потребители.

### 6. Скорость сети в статус-баре
* Прозрачный оверлей скорости приёма/отдачи с компенсацией выреза камеры и автоскрытием при нулевом трафике / выключенном экране.

### 7. Твики SystemUI, скрытые разделы RETEU и Клонатор
* Отключение иконок статус-бара (`icon_blacklist`), секунды на часах (`clock_seconds`), скрытие полосы жестов (Root), доступ к скрытым активити RETEU.
* **Клонатор приложений (без Root):** клонирование любых приложений в профиль Android `CLONE`, ярлыки `×2` на рабочий стол, автоочистка и ручное удаление пустого профиля клона.

### 8. Игровой Downscale, Отклик сенсора 300/360 Гц и VoLTE / VoWiFi (IMS)
* **Игровой Downscale (без Root):** масштаб рендера `0.30–0.90` для выбранных приложений через `am compat` + `moto_perf`.
* **Отклик сенсора 300/360 Гц:** фикс `swipe_responsiveness` (`3→4`) от [killoe](https://4pda.to/forum/index.php?showuser=130853) под Root + встроенный Live-тестер частоты касаний без Root.
* **VoLTE / VoWiFi / 5G SA (IMS) (без Root, идея — [ДмитрийF](https://4pda.to/forum/index.php?showuser=1341625)):** разблокировка скрытых флагов `CarrierConfigManager` / `ImsMmTelManager` через `Instrumentation` + Shizuku/Root, создание `ims` APN при отсутствии и автоприменение после ребута (`ImsBootJobService`).

### 9. Отключение приложений (Debloater)
* Отключение предустановленных пакетов по сценариям: «Минимальный», «Баланс», «Чистый», «Авторский».
* Изоляция приложений через AppOps без Root и откат в один клик.

### 10. Фикс NFC
* Маршрутизация NFC на процессор хоста (DH 0x00) для 100% терминалов РФ по методу [stepchansky на 4PDA](https://4pda.to/forum/index.php?showtopic=1121132&view=findpost&p=146040708).

---

## Ссылки на 4PDA
* **Основная тема устройства:** [Lenovo Legion Y70 — Прошивки на 4PDA](https://4pda.to/forum/index.php?showtopic=1121132)
* **Пост автора и разработчика приложения:** [nik.reneyj (Пост #145909028)](https://4pda.to/forum/index.php?showtopic=1121132&view=findpost&p=145909028)
* **Пост автора алгоритма фикса NFC:** [stepchansky (Пост #146040708)](https://4pda.to/forum/index.php?showtopic=1121132&view=findpost&p=146040708)

---

## Сборка

Проект компилируется автономным скриптом на Python (требуется установленный JDK 17+):

```bash
python build_apk.py
```

Готовый файл: `LenovoMotorolovichY70_v3.4.apk`.

---

## Требования
* Смартфон: Lenovo Legion Y70 или Motorola Edge 70 Max.
* Доступ: Shizuku (через беспроводную отладку) или Root.

---

## Автор
* **Разработчик:** **nik.reneyj** ([GitHub: @f1rzen-n](https://github.com/f1rzen-n) | [4PDA: nik.reneyj](https://4pda.to/forum/index.php?showtopic=1121132&view=findpost&p=145909028))

---

## Лицензия и отказ от ответственности

### Условия использования (MIT License)
**Copyright (c) 2026 nik.reneyj ([@f1rzen-n](https://github.com/f1rzen-n))**

Исходный код приложения распространяется под свободной лицензией **MIT**. Разрешается свободное использование, изучение, модификация, распространение и создание форков как для личных, так и для открытых проектов при обязательном сохранении упоминания оригинального автора (**nik.reneyj**) и ссылки на репозиторий.
