#!/usr/bin/env python3
"""Per-screen verification: open every screen the way a user does, dump its text.

Since 3.2 every sub-activity is `exported="false"`, so `am start` is refused by the
platform; this tool taps the menu cards instead. It records text nodes across the
initial dump plus three scrolls, flags Cyrillic, and scans logcat for crashes.

Usage: python3 tools/verify_screens.py [tag]
"""
import json
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get('ADB', os.path.expanduser('~/android-sdk/platform-tools/adb'))
PKG = 'com.moto.resolutionmaster'
TAG = sys.argv[1] if len(sys.argv) > 1 else 'en'
OUT = f'/tmp/y70-screens/{TAG}'
os.makedirs(OUT, exist_ok=True)
CYR = re.compile('[\u0400-\u04FF]')

# (tag, text of the menu card that opens it)
CARDS = [
    ('display', 'Display and resolution'),
    ('eyecare', 'Eye care'),
    ('aod', 'Smart Always On Display'),
    ('power', 'Power and Bypass Charging'),
    ('netspeed', 'Network speed'),
    ('audio', 'Sound and Dolby'),
    ('debloat', 'App cleanup'),
    ('nfc', 'NFC fix'),
    ('ims', 'VoLTE'),
    ('tweaks', 'SystemUI tweaks'),
    ('game', 'Game downscale'),
    ('touch', 'Touch response'),
]


def sh(*args):
    return subprocess.run([ADB, *args], capture_output=True, text=True, timeout=120).stdout


def dump(tag, tries=3):
    local = f'/tmp/v_{tag}.xml'
    for _ in range(tries):
        if os.path.exists(local):
            os.remove(local)
        out = sh('shell', 'uiautomator', 'dump', '/sdcard/v.xml')
        if 'dumped' in out:
            sh('pull', '/sdcard/v.xml', local)
            if os.path.exists(local):
                break
        time.sleep(1)
    else:
        raise RuntimeError(f'uiautomator dump failed for {tag}')
    xml = open(local, encoding='utf-8', errors='replace').read()
    png = subprocess.run([ADB, 'exec-out', 'screencap', '-p'], capture_output=True).stdout
    open(f'{OUT}/{tag}.png', 'wb').write(png)
    return xml


def texts(xml):
    return [t for t in re.findall(r'text="([^"]*)"', xml) if t.strip()]


def find(xml, needle):
    for node in re.findall(r'<node [^>]*/?>', xml):
        t = re.search(r'text="([^"]*)"', node)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if t and b and needle in t.group(1):
            x1, y1, x2, y2 = map(int, b.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def to_top():
    for _ in range(4):
        sh('shell', 'input', 'swipe', '540', '700', '540', '1900', '180')
        time.sleep(0.35)


def open_card(needle, tries=6):
    """Scroll the menu until the card is on screen, then tap it."""
    to_top()
    for _ in range(tries):
        xml = dump('probe')
        point = find(xml, needle)
        if point:
            sh('shell', 'input', 'tap', str(point[0]), str(point[1]))
            return True
        sh('shell', 'input', 'swipe', '540', '1700', '540', '900', '250')
        time.sleep(0.5)
    return False


def scroll_three_times(tag):
    collected = []
    for i in range(3):
        sh('shell', 'input', 'swipe', '540', '1700', '540', '900', '280')
        time.sleep(0.7)
        collected += texts(dump(f'{tag}_s{i}'))
    return collected


def main():
    sh('shell', 'am', 'force-stop', PKG)
    sh('logcat', '-c')
    sh('shell', 'am', 'start', '-n', f'{PKG}/.MainMenuActivity')
    time.sleep(3)
    results = {'menu': texts(dump('menu'))}

    missing = []
    for tag, card in CARDS:
        if not open_card(card):
            print(f'{tag:11s} CARD NOT FOUND ({card})')
            missing.append(tag)
            continue
        time.sleep(2.2)
        nodes = texts(dump(tag))
        collected = list(nodes) + scroll_three_times(tag)
        results[tag] = collected
        cyr = [t for t in collected if CYR.search(t)]
        print(f'{tag:11s} nodes={len(collected):3d} cyrillic={len(cyr)} '
              f'first={nodes[0][:38] if nodes else "-"}')
        if cyr:
            print('   CYR:', cyr[:3])
        sh('shell', 'input', 'keyevent', '4')
        time.sleep(1.4)

    # the clone screen is not a menu card: it opens from the "Clone any app" row
    if open_card('SystemUI tweaks'):
        time.sleep(2.0)
        point = None
        for _ in range(4):
            point = find(dump('tweaks_probe'), 'Clone any app')
            if point:
                break
            sh('shell', 'input', 'swipe', '540', '1700', '540', '900', '250')
            time.sleep(0.6)
        if point:
            sh('shell', 'input', 'tap', str(point[0]), str(point[1]))
            time.sleep(2.2)
            results['clone'] = texts(dump('clone')) + scroll_three_times('clone')
            print(f"{'clone':11s} nodes={len(results['clone']):3d} "
                  f"cyrillic={len([t for t in results['clone'] if CYR.search(t)])}")
        else:
            print('clone       ROW NOT FOUND (Clone any app)')
            missing.append('clone')
        sh('shell', 'input', 'keyevent', '4')

    total = sum(len(v) for v in results.values())
    cyr_all = [(k, t) for k, v in results.items() for t in v if CYR.search(t)]
    print(f'\nTOTAL text nodes: {total}; CYRILLIC: {len(cyr_all)}')
    for k, t in cyr_all[:10]:
        print('  ', k, t[:60])

    log = subprocess.run([ADB, 'logcat', '-d', '-v', 'brief'], capture_output=True, text=True).stdout
    bad = [l for l in log.splitlines()
           if re.search(r'FATAL|AndroidRuntime: .*com\.moto|com\.moto.*(Exception|NotFoundException|InflateException)', l)]
    print('CRASH/EXCEPTION LINES:', len(bad))
    for l in bad[:10]:
        print('  ', l[:170])

    json.dump(results, open(f'{OUT}/texts.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(f'screens + dumps in {OUT}')
    if missing:
        print('SCREENS NOT CAPTURED:', ', '.join(missing))
    return 0 if not cyr_all and not bad and not missing else 1


if __name__ == '__main__':
    sys.exit(main())
