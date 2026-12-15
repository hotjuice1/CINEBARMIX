"""Fail CI if the deliverable contains emulator-only injection markers."""
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as apk:
    dex = [name for name in apk.namelist() if name.endswith('.dex')]
    assert dex
    for name in dex:
        data = apk.read(name)
        for marker in (b"com.cinebarmix.probe", b"CI simulated disconnect", b"ci-legacy", b"DB_CHECK"):
            if marker in data:
                raise SystemExit(f"Test marker {marker!r} in {name}")
print("No known probe markers in", sys.argv[1])
