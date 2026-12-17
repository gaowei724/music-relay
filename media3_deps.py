"""Fetch pinned Android libraries for the SDK-only build."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import subprocess
import zipfile

cache = Path(".media3-cache")
cache.mkdir(exist_ok=True)
deps = """
androidx.media3 media3-session 1.5.1 aar
androidx.media3 media3-common 1.5.1 aar
androidx.media3 media3-datasource 1.5.1 aar
androidx.media media 1.7.0 aar
androidx.core core 1.8.0 aar
androidx.collection collection 1.2.0 jar
androidx.versionedparcelable versionedparcelable 1.1.1 aar
androidx.annotation annotation 1.3.0 jar
androidx.concurrent concurrent-futures 1.1.0 jar
androidx.lifecycle lifecycle-common 2.4.1 jar
androidx.lifecycle lifecycle-runtime 2.4.1 aar
androidx.arch.core core-common 2.1.0 jar
androidx.arch.core core-runtime 2.1.0 aar
com.google.guava guava 33.3.1-android jar
com.google.guava failureaccess 1.0.2 jar
org.jetbrains.kotlin kotlin-stdlib 1.8.22 jar
""".strip().splitlines()

def fetch(line):
    group, name, version, ext = line.split()
    root = "https://dl.google.com/dl/android/maven2" if group.startswith("androidx") else "https://repo.maven.apache.org/maven2"
    path = f"{group.replace('.', '/')}/{name}/{version}/{name}-{version}.{ext}"
    file = cache / path.split("/")[-1]
    if not file.exists():
        temp = file.with_suffix(".part")
        subprocess.run(["curl", "-fsSL", "--retry", "2", "--max-time", "60", "-o", str(temp), root+"/"+path], check=True)
        temp.replace(file)
    if ext == "aar":
        with zipfile.ZipFile(file) as archive:
            file.with_suffix(".jar").write_bytes(archive.read("classes.jar"))

with ThreadPoolExecutor(8) as pool:
    list(pool.map(fetch, deps))
