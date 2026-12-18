"""Verify the JVM-only test classpath. Download only on explicit --fetch."""
import concurrent.futures
import hashlib
import os
from pathlib import Path
import subprocess
import sys
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1] / ".deps" / "jvm-tests"
ROOT.joinpath("jars").mkdir(parents=True, exist_ok=True)
LOCK = HERE.joinpath("deps.lock").read_text().splitlines()
ALLOW = ("https://repo.maven.apache.org/maven2/", "https://dl.google.com/dl/android/maven2/")


def digest(path):
    hasher = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024*1024), b""):
            hasher.update(chunk)
    return hasher.hexdigest()


def verify(row):
    name, expected, url = row.split()
    target = ROOT / name
    if not url.startswith(ALLOW) or target.resolve().parent not in (ROOT, ROOT / "jars"):
        raise ValueError("Unrecognized test dependency")
    if not target.exists():
        if sys.argv[1:] != ["--fetch"]:
            raise SystemExit("Missing test package " + name + ". Prepare with python3 voice/jvm/dependencies.py --fetch")
        partial = target.with_suffix(target.suffix + ".partial")
        subprocess.run(["curl", "--proto", "=https", "-fsS", "--retry", "2", "--max-time", "180",
                        url, "-o", str(partial)], check=True)
        if digest(partial) != expected:
            raise ValueError("Download checksum failed for " + name)
        os.replace(partial, target)
    if digest(target) != expected:
        raise ValueError("Test dependency checksum failed for " + name)
    if target.suffix == ".aar":
        jar = ROOT / "jars" / (target.stem + ".jar")
        with zipfile.ZipFile(target) as archive:
            code = archive.read("classes.jar")
        if not jar.exists():
            jar.write_bytes(code)
        if jar.read_bytes() != code:
            raise ValueError("AndroidX archive does not match " + jar.name)
        return jar
    return target


with concurrent.futures.ThreadPoolExecutor(4) as workers:
    files = set(workers.map(verify, LOCK))
expected_jars = {item for item in files if item.parent == ROOT / "jars"}
if set((ROOT / "jars").glob("*.jar")) != expected_jars:
    raise SystemExit("Unexpected test JAR in the classpath")
print(f"Android test dependencies verified: {len(files)}")
