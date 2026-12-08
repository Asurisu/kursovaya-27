"""Package the Windows x64 distribution from Gradle's portable output."""

import argparse
import hashlib
import shutil
import tempfile
from pathlib import Path, PurePosixPath
from urllib.request import urlopen
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parents[1]
JRE_NAME = "jdk-17.0.21.1+2-jre"
JRE_URL = ("https://github.com/adoptium/temurin17-binaries/releases/download/"
           "jdk-17.0.21.1%2B2/OpenJDK17U-jre_x64_windows_hotspot_17.0.21.1_2.zip")
JRE_SHA256 = "739d8f2fd286dc2736d55cc8c9260980baefd275ad48cda242335bb0f08e0795"
ZIP_NAME = "FileRecovery_27_Windows_x64.zip"
APP_NAME = "file-extension-recovery.jar"
FX_JARS = [f"javafx-{module}-17.0.21-win.jar" for module in ("base", "graphics", "controls")]


def verify_runtime(jre):
    with jre.open("rb") as source:
        actual = hashlib.file_digest(source, "sha256").hexdigest()
    if actual != JRE_SHA256:
        raise ValueError("The Temurin ZIP does not match the published SHA-256.")


def add_bytes(archive, path, data):
    entry = ZipInfo(path, (2026, 12, 8, 0, 0, 0))
    entry.compress_type = ZIP_DEFLATED
    archive.writestr(entry, data)


def copy_runtime(jre, target):
    with ZipFile(jre) as runtime:
        names = {path for path in runtime.namelist() if not path.endswith("/")}
        for required in ("bin/javaw.exe", "bin/java.exe", "lib/modules", "legal/java.base/LICENSE"):
            if f"{JRE_NAME}/{required}" not in names:
                raise ValueError(f"The runtime is missing {required}.")
        for entry in sorted(names):
            name = PurePosixPath(entry)
            if name.parts[0] != JRE_NAME or ".." in name.parts:
                raise ValueError(f"Unexpected runtime path: {entry}")
            path = PurePosixPath("runtime", *name.parts[1:]).as_posix()
            with runtime.open(entry) as src:
                dest = ZipInfo(path, (2026, 12, 8, 0, 0, 0))
                dest.compress_type = ZIP_DEFLATED
                with target.open(dest, "w") as out:
                    shutil.copyfileobj(src, out)


def add_project(root, archive):
    portable = root / "build" / "portable"
    add_bytes(archive, "start.bat",
              b"\r\n".join((root / "start.bat").read_bytes().splitlines()) + b"\r\n")
    add_bytes(archive, "README.txt",
              b"\r\n".join((root / "README-WINDOWS.txt").read_bytes().splitlines()) + b"\r\n")
    add_bytes(archive, "THIRD_PARTY.md", (root / "THIRD_PARTY.md").read_bytes())
    add_bytes(archive, "run/" + APP_NAME, (portable / APP_NAME).read_bytes())
    for name in FX_JARS:
        add_bytes(archive, "run/lib/win/" + name, (portable / "lib" / "win" / name).read_bytes())
    for folder in ("demo/files", "licenses"):
        for path in sorted((root / folder).rglob("*")):
            if path.is_file():
                add_bytes(archive, path.relative_to(root).as_posix(), path.read_bytes())


def package(root, jre, output):
    if output.exists():
        raise FileExistsError(f"Refusing to overwrite {output}")
    verify_runtime(jre)
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        staged = Path(tmp) / ZIP_NAME
        with ZipFile(staged, "w", compression=ZIP_DEFLATED) as archive:
            add_project(root, archive)
            copy_runtime(jre, archive)
        with ZipFile(staged) as archive:
            damaged = archive.testzip()
            if damaged:
                raise ValueError(f"Invalid ZIP entry: {damaged}")
        staged.rename(output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jre", type=Path, help="Local Temurin JRE ZIP (optional)")
    parser.add_argument("--output", type=Path, default=ROOT / "build" / "release" / ZIP_NAME)
    args = parser.parse_args()
    if args.jre:
        package(ROOT, args.jre, args.output)
    else:
        with tempfile.TemporaryDirectory() as tmp:
            jre = Path(tmp) / "temurin-windows.zip"
            with urlopen(JRE_URL, timeout=60) as source, jre.open("wb") as target:
                shutil.copyfileobj(source, target)
            package(ROOT, jre, args.output)
    print(args.output)


if __name__ == "__main__":
    main()
