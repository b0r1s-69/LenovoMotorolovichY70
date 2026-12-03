#!/usr/bin/env python3
"""One command: translate the sources and build the English APK.

  python3 tools/build_en.py               # build build/LenovoMotorolovichY70_v3.4_EN.apk
  python3 tools/build_en.py --no-build    # only check translation coverage

Exit status is non-zero when a string has no English entry, so a half-translated
build can never be produced by accident.
"""
import argparse
import os
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'build' / 'LenovoMotorolovichY70_v3.4_EN.apk'
DEFAULT_KS = os.environ.get('EN_KEYSTORE', os.path.expanduser('~/apk-en/keystore.jks'))


def run(cmd):
    print('+', ' '.join(str(c) for c in cmd))
    return subprocess.run(cmd, cwd=ROOT).returncode


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--no-build', action='store_true')
    ap.add_argument('--out', default=str(OUT))
    ap.add_argument('--keystore', default=DEFAULT_KS)
    ap.add_argument('--ks-pass', default=os.environ.get('EN_KS_PASS', 'android'))
    ap.add_argument('--ks-alias', default=os.environ.get('EN_KS_ALIAS', 'appkey'))
    args = ap.parse_args()

    if run([sys.executable, 'tools/apply_translations.py']) != 0:
        print('\ntranslation coverage is incomplete; nothing was built', file=sys.stderr)
        return 1
    if args.no_build:
        return 0

    keystore = args.keystore if Path(args.keystore).exists() else str(ROOT / 'debug.keystore')
    alias = args.ks_alias if keystore == args.keystore else 'androiddebugkey'
    return run([sys.executable, 'tools/build_apk.py',
                '--app-dir', 'build/en_app', '--out', args.out,
                '--keystore', keystore, '--ks-pass', args.ks_pass, '--ks-alias', alias])


if __name__ == '__main__':
    sys.exit(main())
