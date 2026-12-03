# English build — how this fork works

This is a **fork of [f1rzen-n/LenovoMotorolovichY70](https://github.com/f1rzen-n/LenovoMotorolovichY70)**,
the upstream source repository for the app (author: **nik.reneyj**). The fork adds an English
localization layer and nothing else. The upstream tree stays exactly as its author wrote it, so
`git merge upstream/main` is normally a fast-forward with no conflicts.

## Why it is done this way

The previous English repository patched a *decoded APK*: every upstream release had to be
disassembled, re-signed and re-verified, and the translation lived in smali offsets. This fork
works on the **source**: the translation is a key/value map applied to a copy of the tree at build
time, so an upstream update is:

```bash
tools/update_from_upstream.sh          # merge + report untranslated strings
tools/update_from_upstream.sh --build  # ... and build the APK when coverage is complete
```

It fetches `upstream/main`, merges it, then runs the translator in check mode: if upstream added or
reworded a string you get the exact list to paste into `translation/en.json` and a non-zero exit;
when everything is covered it says so and (with `--build`) produces the APK.

Only genuinely new strings need translating; everything already covered keeps working.

## Layout

```
translation/en.json        ru → en map (1,422 entries) — the only file you edit to fix wording
tools/apply_translations.py  copies ResolutionMasterApp → build/en_app and translates the copy
tools/build_apk.py         aapt2 → javac → d8 → zip → zipalign → apksigner (upstream's pipeline)
tools/build_en.py          apply + build in one command (the normal entry point)
tools/verify_screens.py    opens every screen on a device, dumps its text, flags Cyrillic/crashes
ResolutionMasterApp/       upstream sources — untouched
```

## Build

Requirements: JDK 17+, Android SDK build-tools (`aapt2`, `d8`, `zipalign`, `apksigner`) and
`platforms/android-34/android.jar`; the Shizuku jars are already in `shizuku_libs/`.

```bash
export ANDROID_SDK_ROOT=~/android-sdk
python3 tools/build_en.py --keystore ~/apk-en/keystore.jks
```

Output: `build/LenovoMotorolovichY70_v3.4_EN.apk`, signed with your key.

The keystore is required: if it is missing the build stops with exit status 2 and tells you what to
pass. A build signed with the repository's `debug.keystore` produces a *different* signature and
cannot update over a published APK, so that path is opt-in only — add `--allow-debug-key` and it
prints a warning before proceeding. Nothing falls back silently.

## What the map covers

| Layer | Count | Where |
|---|---|---|
| Java string literals | 1,174 replacements | every `putExtra`/`setText`/`Toast`/dialog string, including fragments the app concatenates at runtime |
| `<string>` resources | 74 | `res/values/strings.xml` |
| Layout attributes | 320 | `android:text` / `hint` / `contentDescription` in `res/layout/*.xml` |

Rules the tool enforces:

- **Placeholders are checked** — a translated string must keep the same `%s`, `%1$s`, `%d`, `%.0f`
  tokens as the source.
- **Comments are left alone** — Russian code comments stay as upstream; they are not user-visible.
- **Fail closed** — one untranslated string, or one Cyrillic character in a visible value, makes the
  build exit non-zero with the list of what is missing.

## Verification

`tools/verify_screens.py` (needs `adb` and a device/emulator) taps every menu card, dumps the
accessibility tree three times per screen, and fails on any Cyrillic or crash line:

```
$ python3 tools/verify_screens.py v34
display     nodes=109 cyrillic=0
...
TOTAL text nodes: 971; CYRILLIC: 0
CRASH/EXCEPTION LINES: 0
```

See [VERIFICATION.md](VERIFICATION.md) for the recorded run of the current artifact.

## Signing

Published English builds are signed with the same key as the earlier English releases
(certificate SHA-256 `49f8ec5349ea1098be287ba9470c90bca702af7987b8017a474da1a8e35c5844`), so they
update over the 3.1/3.2 English builds without an uninstall. The key itself is not in the
repository. They will **not** install over a build signed by the upstream author.

## Credits

Application, design and every feature: **nik.reneyj (f1rzen-n)**; NFC routing fix: **stepchansky**.
This fork only replaces text strings and is not affiliated with, endorsed by, or supported by them.
