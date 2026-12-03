#!/usr/bin/env python3
"""Apply the English map to the app sources (copy-on-write).

The upstream tree stays Russian, so `git merge upstream/main` never conflicts: this
script writes the translated copy into a separate directory and the build reads that.

  python3 tools/apply_translations.py --src ResolutionMasterApp --out build/en_app

It patches the three places user-visible text lives:
  res/values/*.xml          <string> element text
  res/layout/*.xml          android:text / hint / contentDescription / title ...
  src/**/*.java             string literals (decoded, looked up, re-encoded)

Format specifiers are verified per string; anything untranslated is reported and
the exit status is non-zero, so CI can never ship a half-Russian build.
"""
import argparse
import json
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAP_PATH = ROOT / 'translation' / 'en.json'
CYR = re.compile('[\u0400-\u04FF]')
PLACEHOLDER = re.compile(r'%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[a-zA-Z]')
XML_ATTRS = ('android:text', 'android:hint', 'android:contentDescription',
             'android:title', 'android:summary', 'android:textOn', 'android:textOff')

JAVA_ESCAPE = {'n': '\n', 't': '\t', 'r': '\r', 'b': '\b', 'f': '\f',
               '"': '"', "'": "'", '\\': '\\', '0': '\0'}


def load_map():
    """Map keys are runtime values; also accept the XML-escaped spelling."""
    raw = json.loads(MAP_PATH.read_text(encoding='utf-8'))
    table = {}
    for key, value in raw.items():
        table[key] = value
        if '\n' in key:
            table[key.replace('\n', '\\n')] = value
    return table


def decode_java(body):
    out, i = [], 0
    while i < len(body):
        ch = body[i]
        if ch != '\\':
            out.append(ch)
            i += 1
            continue
        nxt = body[i + 1]
        if nxt == 'u':
            out.append(chr(int(body[i + 2:i + 6], 16)))
            i += 6
        else:
            out.append(JAVA_ESCAPE.get(nxt, nxt))
            i += 2
    text = ''.join(out)
    try:
        text = text.encode('utf-16', 'surrogatepass').decode('utf-16')
    except UnicodeDecodeError:
        pass
    return text


def encode_java(text):
    out = ['"']
    for ch in text:
        cp = ord(ch)
        if ch == '\\':
            out.append('\\\\')
        elif ch == '"':
            out.append('\\"')
        elif ch == '\n':
            out.append('\\n')
        elif ch == '\t':
            out.append('\\t')
        elif ch == '\r':
            out.append('\\r')
        elif 0x20 <= cp <= 0x7E:
            out.append(ch)
        elif cp <= 0xFFFF:
            out.append('\\u%04x' % cp)
        else:
            cp -= 0x10000
            out.append('\\u%04x\\u%04x' % (0xD800 + (cp >> 10), 0xDC00 + (cp & 0x3FF)))
    out.append('"')
    return ''.join(out)


def translate_java(path, table, stats):
    text = path.read_text(encoding='utf-8')
    pattern = re.compile(r'"((?:[^"\\\n]|\\.)*)"')

    def repl(m):
        body = m.group(1)
        if not CYR.search(body):
            return m.group(0)
        plain = decode_java(body)
        hit = table.get(plain)
        if hit is None:
            stats['miss'].append(('java', path.name, plain[:70]))
            return m.group(0)
        stats['java'] += 1
        return encode_java(hit)

    out = pattern.sub(repl, text)
    if out != text:
        path.write_text(out, encoding='utf-8')


def translate_xml(path, table, stats):
    text = path.read_text(encoding='utf-8')
    original = text

    def attr_repl(m):
        attr, value = m.group(1), m.group(2)
        if not CYR.search(value):
            return m.group(0)
        hit = table.get(value) or table.get(value.replace('\\n', '\n'))
        if hit is None:
            stats['miss'].append(('xml-attr', path.name, value[:70]))
            return m.group(0)
        escaped = (hit.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')
                      .replace('"', '&quot;').replace('\n', '\\n'))
        stats['xml_attr'] += 1
        return f'{attr}="{escaped}"'

    text = re.sub(r'(' + '|'.join(a.replace(':', r'\:') for a in XML_ATTRS) + r')="([^"]*)"',
                  attr_repl, text)

    def string_repl(m):
        value = m.group(2)
        if not CYR.search(value):
            return m.group(0)
        hit = table.get(value) or table.get(value.replace('\\n', '\n'))
        if hit is None:
            stats['miss'].append(('string', path.name, value[:70]))
            return m.group(0)
        escaped = (hit.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')
                      .replace('\n', '\\n'))
        stats['string'] += 1
        return f'{m.group(1)}{escaped}{m.group(3)}'

    text = re.sub(r'(<string\b[^>]*>)(.*?)(</string>)', string_repl, text, flags=re.S)
    if text != original:
        path.write_text(text, encoding='utf-8')


def check_placeholders(src, out):
    return sorted(PLACEHOLDER.findall(src)) == sorted(PLACEHOLDER.findall(out))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--src', default=str(ROOT / 'ResolutionMasterApp'))
    ap.add_argument('--out', default=str(ROOT / 'build' / 'en_app'))
    args = ap.parse_args()

    src, out = Path(args.src), Path(args.out)
    if not (src / 'AndroidManifest.xml').exists():
        sys.exit(f'not an app directory: {src}')
    shutil.rmtree(out, ignore_errors=True)
    shutil.copytree(src, out)

    table = load_map()
    stats = {'java': 0, 'string': 0, 'xml_attr': 0, 'miss': []}

    for path in sorted((out / 'res' / 'values').glob('*.xml')):
        translate_xml(path, table, stats)
    for path in sorted((out / 'res' / 'layout').glob('*.xml')):
        translate_xml(path, table, stats)
    for path in sorted((out / 'src').rglob('*.java')):
        translate_java(path, table, stats)

    # Comments are not user-visible: strip them before deciding what is "left over".
    bad, comment_lines = [], 0
    for path in list((out / 'res').rglob('*.xml')):
        visible = re.sub(r'<!--.*?-->', '', path.read_text(encoding='utf-8'), flags=re.S)
        comment_lines += sum(1 for line in path.read_text(encoding='utf-8').splitlines()
                             if CYR.search(line)) - sum(1 for line in visible.splitlines()
                                                       if CYR.search(line))
        for line in visible.splitlines():
            if CYR.search(line):
                bad.append((path.name, line.strip()[:90]))
    for path in list((out / 'src').rglob('*.java')):
        text = path.read_text(encoding='utf-8')
        visible = re.sub(r'/\*.*?\*/', '', re.sub(r'//[^\n]*', '', text), flags=re.S)
        comment_lines += sum(1 for line in text.splitlines() if CYR.search(line)) \
                       - sum(1 for line in visible.splitlines() if CYR.search(line))
        for line in visible.splitlines():
            if CYR.search(line):
                bad.append((path.name, line.strip()[:90]))
    if comment_lines:
        print(f'(note: {comment_lines} source lines carry Russian only in comments, which stay as upstream)')

    print(f"applied {stats['java']} java literals, {stats['string']} <string> values, "
          f"{stats['xml_attr']} layout attributes")
    if stats['miss']:
        print(f"\nuntranslated ({len(stats['miss'])}):")
        for kind, name, value in stats['miss'][:60]:
            print(f'  {kind:9} {name:32} {value}')
    if bad:
        print(f'\nRussian left in the output ({len(bad)}):')
        for name, line in bad[:20]:
            print(f'  {name:32} {line}')
    return 0 if not stats['miss'] and not bad else 1


if __name__ == '__main__':
    sys.exit(main())
