"""Read only the public builds folder. Never run code from a release."""
import json
import re
import subprocess
import time
import urllib.request
from pathlib import Path

FOLDER = '1enVYbezxhtj5m4LG7N8U2f8cgTxbRXzR'
VERSION = r'[0-9]{2}(?:\.(?:0|[1-9][0-9]{0,4})){3}'


def check(condition, reason):
    if not condition:
        raise ValueError(reason)


def git(*args):
    return subprocess.check_output(['git', *args]).decode().strip()


def fetch(url, limit):
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=35) as response:
                data = response.read(limit + 1)
                check(len(data) <= limit, 'Oversize response')
                return data
        except OSError:
            if attempt == 2:
                raise
            time.sleep(3 * (attempt + 1))


def key(version):
    check(re.fullmatch(VERSION, version), 'Unexpected version')
    return tuple(map(int, version.split('.')))


def releases():
    page = fetch('https://drive.google.com/drive/folders/' + FOLDER, 8000000)
    match = re.search(rb"_DRIVE_ivd'\]\s*=\s*'([^']+)'", page)
    check(match, 'Public Drive folder unavailable or format changed')
    raw = re.sub(rb'\\x([0-9a-fA-F]{2})', lambda m: bytes.fromhex(m[1].decode()), match[1])
    rows, token, *_ = json.loads(raw)
    check(rows and not token and len(rows) < 50, 'Check Drive pagination before syncing')
    files = {}
    for row in rows:
        m = re.fullmatch(r'Dahlia-(' + VERSION + r')(\.apk|-source\.zip)', row[2])
        if not m:
            continue
        check(row[1] == [FOLDER] and re.fullmatch('[a-zA-Z0-9_-]{15,100}', row[0]), 'Invalid Drive record')
        pair = files.setdefault(m[1], {})
        kind = 'apk' if m[2] == '.apk' else 'source'
        check(kind not in pair, 'Ambiguous Drive release ' + m[1])
        pair[kind] = (row[0], int(row[13] or 0))
    result = {v: files[v] for v in sorted(files, key=key)
              if len(files[v]) == 2 and all(size > 0 for _, size in files[v].values())}
    check(result, 'No complete numeric releases')
    return result

import io
import stat
import zipfile

BUILD = 'app/build.gradle'
BASE = 'v26.0.15.2'
DOCS = {'LICENSE', 'Apache-2.0.txt', 'CONTRIBUTING.md', 'BRANDING.md', 'THIRD_PARTY_NOTICES.md'}
LEGACY = '26.0.16.0'
SAFE = r'(?:README\.md|app/build\.gradle|app/src/(?:(?:main|test)/java/dev/dahlia/editor/[A-Za-z0-9_]+\.java|main/(?:AndroidManifest\.xml|res/[a-z0-9-]+/[a-z0-9_]+\.(?:xml|png|webp|ttf|mp4|txt))))'
SECRET = rb'-----BEGIN [A-Z ]*PRIVATE KEY|discord(?:app)?\.com/api/webhooks/\d+|gh[pousr]_[a-zA-Z0-9]{30}|github_pat_|AIza[\w-]{35}|AKIA[A-Z0-9]{16}|(?i:(?:password|api[_-]?key|token|secret)\s*[:=]\s*["\x27][^"\x27]{8,})'


def build(data):
    names = re.findall(rb"(?m)^\s*versionName '([^']+)'\s*$", data)
    codes = re.findall(rb'(?m)^\s*versionCode (\d+)\s*$', data)
    check(len(names) == len(codes) == 1 and b"applicationId 'dev.dahlia.editor'" in data, 'Invalid Android project')
    return names[0].decode(), int(codes[0])


def archive(version, blob):
    result = {}
    fixed = set(git('ls-tree', '-r', '--name-only', BASE).splitlines())
    with zipfile.ZipFile(io.BytesIO(blob)) as z:
        check(len(z.infolist()) <= 1000 and sum(i.file_size for i in z.infolist()) <= 64000000, 'Archive limits')
        seen = set()
        for i in z.infolist():
            name = i.filename
            mode = i.external_attr >> 16
            check(name == i.orig_filename and name.lower() not in seen and
                  stat.S_IFMT(mode) in (0, stat.S_IFREG) and not mode & 0o7000 and
                  (name in fixed or name in DOCS or re.fullmatch(SAFE, name)), 'Unsafe or unexpected file')
            seen.add(name.lower())
            data = z.read(i)
            executable = bool(mode & 0o111)
            check(executable == (name == 'gradlew'), 'Unexpected file mode')
            if name in DOCS:
                check(data == subprocess.check_output(['git', 'show', 'HEAD:' + name]),
                      'Review license or documentation changes in Git first')
                continue
            if not re.fullmatch(SAFE, name):
                check(data == subprocess.check_output(['git', 'show', BASE + ':' + name]), 'Review build tooling changes')
            elif name.endswith(('.png', '.ttf', '.webp', '.mp4')):
                check(name in fixed and data == subprocess.check_output(['git', 'show', BASE + ':' + name]), 'Review changed binary asset')
            else:
                check(b'\0' not in data and not re.search(SECRET, data) and data.decode('utf8'), 'Review source or possible secret')
            result[name] = data
    if key(version) > key(LEGACY):
        check({n.lower() for n in DOCS} <= seen, 'Missing license or documentation')
        check(b'GPL-3.0-only' in result.get('README.md', b''), 'Missing README license notice')
    check(fixed <= result.keys(), 'Review missing project files')
    check(build(result[BUILD])[0] == version, 'ZIP version mismatch')
    return result


def download(version, pairs):
    file_id, size = pairs[version]['source']
    data = fetch('https://drive.usercontent.google.com/download?id=' + file_id + '&export=download', 16000000)
    check(len(data) == size, 'Source size mismatch')
    return archive(version, data)


def normalized(data):
    return re.sub(rb"(?m)^\s*version(?:Code \d+|Name '[^']+')\s*$", b'', data)


def sync(pairs):
    tags = [t[1:] for t in git('tag').splitlines() if re.fullmatch('v' + VERSION, t)]
    previous = max(tags, key=key)
    git('merge-base', '--is-ancestor', 'v' + previous, 'HEAD')
    check(build(Path(BUILD).read_bytes())[0] == previous, 'Unexpected main version')
    print('Android', previous, 'Drive', max(pairs, key=key))
    old = None
    for version in sorted(pairs, key=key):
        if key(version) <= key(previous):
            continue
        if old is None:
            old = download(previous, pairs)
        new = download(version, pairs)
        # The last pre-license archive lacks the notice added on main.
        if previous == LEGACY:
            readme = Path('README.md').read_bytes()
            if readme.startswith(old['README.md'] + b'\n## License\n') and new['README.md'].endswith(readme[len(old['README.md']):]):
                old['README.md'] = readme
        check(normalized(old[BUILD]) == normalized(new[BUILD]) and build(old[BUILD])[1] < build(new[BUILD])[1],
              'Review build script or version code')
        changed = []
        for name in sorted(old.keys() | new.keys()):
            if old.get(name) == new.get(name):
                continue
            p = Path(name)
            check(not any(q.is_symlink() for q in (p, *p.parents)), 'Symlink conflict')
            current = p.read_bytes() if p.exists() else None
            if current == new.get(name):
                continue
            check(current == old.get(name) and (current is None or not p.stat().st_mode & 0o111),
                  'Community changes overlap this release')
            changed.append(name)
        check(BUILD in changed, 'Unexpected release state')
        for name in changed:
            p = Path(name)
            if name in new:
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_bytes(new[name])
            else:
                p.unlink()
        git('add', '--', *changed)
        check(set(git('diff', '--cached', '--no-renames', '--name-only').splitlines()) == set(changed), 'Unexpected staged files')
        tag = 'v' + version
        git('commit', '-m', 'Release Dahlia ' + version)
        git('tag', tag)
        git('push', '--atomic', 'origin', 'HEAD:refs/heads/main', 'refs/tags/' + tag)
        refs = git('ls-remote', 'origin', 'refs/heads/main', 'refs/tags/' + tag).splitlines()
        check(len(refs) == 2 and all(r.split()[0] == git('rev-parse', 'HEAD') for r in refs), 'Verify remote main and tag')
        old, previous = new, version


if __name__ == '__main__':
    check(not git('status', '--porcelain'), 'Dirty checkout')
    sync(releases())
