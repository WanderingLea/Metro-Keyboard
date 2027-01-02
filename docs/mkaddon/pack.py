"""Package a single v3 manifest. The installed host validates the component contract."""
import argparse
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

def pack(source, output):
    data = json.loads(source.read_text(encoding="utf-8"))
    if data.get("format_version") != 3 or output.suffix != ".mkaddon":
        raise ValueError("Expected a v3 manifest and a .mkaddon destination")
    payload = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode()
    if len(payload) > 1024 * 1024:
        raise ValueError("Manifest exceeds 1 MiB")
    with ZipFile(output, "w", ZIP_DEFLATED) as archive:
        archive.writestr("addon.json", payload)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    pack(args.source, args.output)
