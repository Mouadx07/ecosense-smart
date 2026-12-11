"""Download the Jena Climate and UCI Air Quality datasets into data/."""

import io
import sys
import urllib.request
import zipfile
from pathlib import Path

DATA_DIR = Path(__file__).resolve().parent.parent / "data"

DATASETS = [
    (
        "https://storage.googleapis.com/tensorflow/tf-keras-datasets/jena_climate_2009_2016.csv.zip",
        "jena_climate_2009_2016.csv",
    ),
    (
        "https://archive.ics.uci.edu/static/public/360/air+quality.zip",
        "AirQualityUCI.csv",
    ),
]


def fetch(url: str, filename: str) -> None:
    target = DATA_DIR / filename
    if target.exists():
        print(f"{filename}: already present")
        return
    print(f"{filename}: downloading {url}")
    with urllib.request.urlopen(url, timeout=120) as response:
        archive = zipfile.ZipFile(io.BytesIO(response.read()))
    # Archives may hold extra files (xlsx, macOS metadata); keep only the CSV.
    member = next(
        (m for m in archive.namelist()
         if Path(m).name == filename and not m.startswith("__MACOSX")),
        None,
    )
    if member is None:
        raise RuntimeError(f"{filename} not found in {url}")
    target.write_bytes(archive.read(member))
    print(f"{filename}: saved to {target}")


def main() -> int:
    DATA_DIR.mkdir(exist_ok=True)
    for url, filename in DATASETS:
        fetch(url, filename)
    return 0


if __name__ == "__main__":
    sys.exit(main())
