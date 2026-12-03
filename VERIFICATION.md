# Verification — English build from source

Artifact: `apk/LenovoMotorolovichY70_v3.4_EN.apk`
SHA-256: `fe5c3bccb051a969b53e789a1de2524a2f00876dc8475feb68e015c72ec95600`
Size: 1,060,800 bytes
Built from: upstream commit `b48a476` plus `translation/en.json` (1,422 entries)
Package: `com.moto.resolutionmaster`, versionCode 34, versionName 3.4, minSdk 26 / target 34
Certificate: SHA-256 `49f8ec5349ea1098be287ba9470c90bca702af7987b8017a474da1a8e35c5844`

## Build

```
$ python3 tools/build_en.py --keystore ~/apk-en/keystore.jks
(note: 25 source lines carry Russian only in comments, which stay as upstream)
applied 1174 java literals, 74 <string> values, 320 layout attributes
1. aapt2 compile … 7. sign
built build/LenovoMotorolovichY70_v3.4_EN.apk (1060800 bytes)
```

Control build of the **untranslated** sources with the same pipeline produced a working APK of the
same structure, so a failure in the English build can be attributed to the translation and not to
the toolchain.

## Text coverage

```
applied 1174 java literals, 74 <string> values, 320 layout attributes
untranslated: 0
Cyrillic left in visible output: 0   (25 Russian comment lines remain, by design)
```

Independent checks on the packaged artifact:

```
parsed dex string table    5,869 entries, 0 contain Cyrillic
                           control (untranslated) build: 823 of 5,875 contain Cyrillic
aapt2 dump resources       0 values with Cyrillic
```

A naive scan that decodes the whole `.dex` as UTF-8 reports 108 Cyrillic code points; they sit in
code and offset data, not in string-table entries, and the same scan reports 21,878 on the
untranslated build. The parsed string table is the authoritative check.

## On-device audit

Android 14 (x86_64) emulator `en34`, 1080×2340 @440 dpi, `WRITE_SECURE_SETTINGS` granted:

```
$ adb install -r apk/LenovoMotorolovichY70_v3.4_EN.apk
Install command complete in 4819 ms
$ adb shell am start -W -n com.moto.resolutionmaster/.MainMenuActivity
Status: ok   TotalTime: 3452

$ python3 tools/verify_screens.py v34src
(menu)        32   cyrillic=0
display      109   cyrillic=0
eyecare       82   cyrillic=0
aod           72   cyrillic=0
power         61   cyrillic=0
netspeed      60   cyrillic=0
audio         62   cyrillic=0
debloat      111   cyrillic=0
nfc           40   cyrillic=0
ims           89   cyrillic=0
tweaks        77   cyrillic=0
game          52   cyrillic=0
touch         68   cyrillic=0
clone         56   cyrillic=0
TOTAL text nodes: 971; CYRILLIC: 0
CRASH/EXCEPTION LINES: 0
```

Node counts vary by a few between runs (scroll position, lazily filled lists); the pass/fail
signal is the Cyrillic and crash count, and the tool exits non-zero when a screen cannot be
captured.

## Differences from the upstream build

Only text. The fork does not edit `ResolutionMasterApp/`; `tools/apply_translations.py` writes a
translated copy to `build/en_app/` and the build compiles that copy. Comparing the two builds:

- same package, version, permissions, components and manifest content
- 452 / 452 resource IDs; the 74 changed entries are all of type `string`
- one `classes.dex` in both, 455 app class-name references in each; `assets/nfc-fix.dex` is
  byte-identical

## Known limitations

- Root/Shizuku-gated paths (refresh-rate switching, AppOps freezing, bypass charging, IMS flags,
  Goodix node writes, NFC routing) render correctly and run, but a stock emulator cannot grant the
  privileges, so they were not exercised end-to-end.
- Emulator panels do not implement the Moto display manager, so resolution/refresh-rate writes were
  verified for behaviour (dialog, countdown, rollback), not for a real 1440p↔1080p panel change.
