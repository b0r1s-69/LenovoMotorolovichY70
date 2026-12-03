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
    ap.add_argument('--allow-debug-key', action='store_true',
                    help='sign with the repository debug key when no release keystore is available '
                         '(the result cannot update over a published build)')
    args = ap.parse_args()

    if run([sys.executable, 'tools/apply_translations.py']) != 0:
        print('\ntranslation coverage is incomplete; nothing was built', file=sys.stderr)
        return 1
    if args.no_build:
        return 0

    keystore, alias = Path(args.keystore), args.ks_alias
    if not keystore.exists():
        if not args.allow_debug_key:
            print(f'\nrelease keystore not found: {keystore}\n'
                  'Pass --keystore /path/to/keystore.jks with the key your published builds use.\n'
                  'For a throwaway test build only, add --allow-debug-key: it signs with the\n'
                  "repository's debug key, and that APK cannot update over a published build.",
                  file=sys.stderr)
            return 2
        keystore, alias = ROOT / 'debug.keystore', 'androiddebugkey'
        print('\n!! signing with the DEBUG key — this build cannot update over a published one !!\n',
              file=sys.stderr)

    return run([sys.executable, 'tools/build_apk.py',
                '--app-dir', 'build/en_app', '--out', args.out,
                '--keystore', str(keystore), '--ks-pass', args.ks_pass, '--ks-alias', alias])


if __name__ == '__main__':
    sys.exit(main())
