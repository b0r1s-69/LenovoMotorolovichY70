#!/usr/bin/env python3
"""Build LenovoMotorolovichY70 from source on Linux/macOS.

Mirrors the upstream build_apk.py pipeline (aapt2 -> javac -> d8 -> zip -> apksigner)
but uses tools from PATH or ANDROID_SDK_ROOT instead of the Windows build-tools folder.

  python3 tools/build_apk.py --out out/app.apk [--keystore ks.jks --ks-pass ...]

Environment:
  ANDROID_SDK_ROOT   Android SDK root (default ~/android-sdk)
  ANDROID_JAR        platform android.jar (default <sdk>/platforms/android-34/android.jar)
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP = ROOT / 'ResolutionMasterApp'  # overridden by --app-dir
SHIZUKU = sorted((ROOT / 'shizuku_libs').glob('*.jar'))


def find(name):
    path = shutil.which(name)
    if path:
        return path
    sdk = os.environ.get('ANDROID_SDK_ROOT', os.path.expanduser('~/android-sdk'))
    hits = sorted(glob.glob(f'{sdk}/build-tools/*/{name}'))
    if hits:
        return hits[-1]
    sys.exit(f'{name} not found on PATH or under {sdk}/build-tools')


def run(cmd, **kw):
    result = subprocess.run(cmd, capture_output=True, text=True, **kw)
    if result.returncode != 0:
        print(''.join(cmd[:4]), '... failed')
        print(result.stdout[-4000:])
        print(result.stderr[-4000:])
        sys.exit(result.returncode)
    return result


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--out', required=True)
    ap.add_argument('--app-dir', default=None)
    ap.add_argument('--keystore')
    ap.add_argument('--ks-pass', default='android')
    ap.add_argument('--ks-alias', default='androiddebugkey')
    args = ap.parse_args()

    app = Path(args.app_dir) if args.app_dir else APP
    app = Path(args.app_dir) if args.app_dir else APP
    sdk = os.environ.get('ANDROID_SDK_ROOT', os.path.expanduser('~/android-sdk'))
    android_jar = os.environ.get('ANDROID_JAR', f'{sdk}/platforms/android-34/android.jar')
    aapt2, javac, java, apksigner = find('aapt2'), find('javac'), find('java'), find('apksigner')

    work = ROOT / 'build' / 'tmp'
    shutil.rmtree(work, ignore_errors=True)
    (work / 'classes').mkdir(parents=True)
    compiled = work / 'compiled_res.zip'
    unsigned = work / 'unsigned.apk'

    print('1. aapt2 compile')
    run([aapt2, 'compile', '--dir', str(app / 'res'), '-o', str(compiled)])

    print('2. aapt2 link (+ R.java)')
    run([aapt2, 'link', '-I', android_jar, '--manifest', str(app / 'AndroidManifest.xml'),
         '-o', str(unsigned), '--java', str(app / 'src'), '--auto-add-overlay', str(compiled)])

    print('3. javac')
    sources = sorted((app / 'src' / 'com' / 'moto' / 'resolutionmaster').glob('*.java'))
    classpath = os.pathsep.join([android_jar] + [str(j) for j in SHIZUKU])
    run([javac, '-encoding', 'UTF-8', '-nowarn', '-cp', classpath,
         '-d', str(work / 'classes')] + [str(s) for s in sources])

    print('4. d8')
    classes_jar = work / 'classes.jar'
    with zipfile.ZipFile(classes_jar, 'w', zipfile.ZIP_DEFLATED) as zf:
        for path in (work / 'classes').rglob('*.class'):
            zf.write(path, path.relative_to(work / 'classes').as_posix())
    run([find('d8'), '--min-api', '26', '--lib', android_jar,
         '--output', str(work), str(classes_jar)] + [str(j) for j in SHIZUKU])

    print('5. package')
    with zipfile.ZipFile(unsigned, 'a') as apk:
        apk.write(work / 'classes.dex', 'classes.dex')
        assets = app / 'assets'
        if assets.exists():
            for path in assets.rglob('*'):
                if path.is_file():
                    apk.write(path, path.relative_to(app).as_posix())

    print('6. zipalign')
    aligned = work / 'aligned.apk'
    run([find('zipalign'), '-p', '-f', '4', str(unsigned), str(aligned)])

    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    keystore = args.keystore or str(ROOT / 'debug.keystore')
    print('7. sign')
    run([apksigner, 'sign', '--ks', keystore, '--ks-pass', f'pass:{args.ks_pass}',
         '--key-pass', f'pass:{args.ks_pass}', '--ks-key-alias', args.ks_alias,
         '--v1-signing-enabled', 'true', '--v2-signing-enabled', 'true',
         '--v3-signing-enabled', 'true', '--out', str(out), str(aligned)])
    run([apksigner, 'verify', str(out)])
    print(f'built {out} ({out.stat().st_size} bytes)')
    return 0


if __name__ == '__main__':
    sys.exit(main())
