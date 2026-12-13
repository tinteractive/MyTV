#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""
Finishes android/gradle/verification-metadata.xml after Gradle wrote new checksums
(`./gradlew --write-verification-metadata sha256 ...`):

- aapt2 is downloaded per operating system, so a build on one system only records its own jar. For every aapt2
  version the jars of the other systems (linux, osx, windows) are added: downloaded from Google's Maven repository,
  checked against the SHA-1 Google publishes next to it, then recorded as SHA-256.
- Gradle drops the file's comments when it rewrites it; the known ones are put back.

Only adds; never removes or changes an existing checksum. Prints what it added. Usage:
    python tools/verification_metadata.py [path/to/verification-metadata.xml]
"""
import hashlib
import re
import sys
import urllib.request
from pathlib import Path

GOOGLE = "https://dl.google.com/android/maven2/com/android/tools/build/aapt2"
SYSTEMS = ("linux", "osx", "windows")
TRUST_NOTE = "      <!-- Sources and javadoc are only fetched by an IDE for reading; they never end up in the app. -->\n"
AAPT2_NOTE = "         <!-- aapt2 is downloaded per operating system: all three, so CI (Linux) and macOS builds verify too. -->\n"


def fetch(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "MyTV build tools"})
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read()


def aapt2_artifact(version: str, system: str) -> str:
    """The checksum element for one aapt2 jar, after its SHA-1 matched the one Google publishes."""
    name = f"aapt2-{version}-{system}.jar"
    data = fetch(f"{GOOGLE}/{version}/{name}")
    published = fetch(f"{GOOGLE}/{version}/{name}.sha1").decode().split()[0].strip().lower()
    if hashlib.sha1(data).hexdigest() != published:
        sys.exit(f"SHA-1 of {name} does not match the one published by Google: not added")
    sha256 = hashlib.sha256(data).hexdigest()
    print(f"added {name} (sha1 checked)")
    return (f'         <artifact name="{name}">\n'
            f'            <sha256 value="{sha256}" origin="dl.google.com, sha1 checked"/>\n'
            f'         </artifact>\n')


def finish(text: str) -> str:
    if TRUST_NOTE not in text:
        text = text.replace("      <trusted-artifacts>\n", TRUST_NOTE + "      <trusted-artifacts>\n", 1)
    pattern = re.compile(r'(      <component group="com\.android\.tools\.build" name="aapt2" version="([^"]+)">\n)(.*?)(      </component>\n)', re.S)

    def fix(m: re.Match) -> str:
        head, version, body, tail = m.group(1), m.group(2), m.group(3), m.group(4)
        artifacts = re.findall(r'         <artifact name="[^"]+">\n.*?         </artifact>\n', body, re.S)
        if "".join(artifacts) != body.replace(AAPT2_NOTE, ""):
            sys.exit(f"aapt2 {version}: unexpected layout in the file, left alone")
        artifacts += [aapt2_artifact(version, s) for s in SYSTEMS if f'name="aapt2-{version}-{s}.jar"' not in body]
        # Sorted by file name, as Gradle writes them.
        artifacts.sort(key=lambda a: re.search(r'name="([^"]+)"', a).group(1))
        return head + AAPT2_NOTE + "".join(artifacts) + tail

    return pattern.sub(fix, text)


def main() -> None:
    path = Path(sys.argv[1] if len(sys.argv) > 1 else "android/gradle/verification-metadata.xml")
    before = path.read_text(encoding="utf-8")
    after = finish(before)
    if after != before:
        path.write_text(after, encoding="utf-8", newline="")
        print(f"{path}: updated")
    else:
        print(f"{path}: nothing to add")


if __name__ == "__main__":
    main()
