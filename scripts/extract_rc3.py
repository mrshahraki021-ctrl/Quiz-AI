from pathlib import Path, PurePosixPath
from zipfile import ZipFile
import shutil
import stat

archive = Path("QuizAI-v0.7.0-rc3-source.zip")
if not archive.is_file():
    raise SystemExit("RC3 source archive not found")

with ZipFile(archive) as zf:
    entries = zf.infolist()
    if not entries:
        raise SystemExit("RC3 source archive is empty")

    for item in entries:
        rel = PurePosixPath(item.filename)
        mode = item.external_attr >> 16
        if rel.is_absolute() or ".." in rel.parts or not rel.parts:
            raise SystemExit(f"Unsafe archive path: {item.filename}")
        if stat.S_ISLNK(mode):
            raise SystemExit(f"Symbolic links are not allowed: {item.filename}")

    extracted = 0
    for item in entries:
        if item.is_dir():
            continue
        rel = PurePosixPath(item.filename)
        # Keep repository automation under review; do not replace branch CI workflows from the archive.
        if rel.parts[:2] == (".github", "workflows"):
            continue
        destination = Path(*rel.parts)
        destination.parent.mkdir(parents=True, exist_ok=True)
        with zf.open(item) as source, destination.open("wb") as target:
            shutil.copyfileobj(source, target)
        extracted += 1

print(f"Extracted {extracted} source files from {len(entries)} archive entries.")
