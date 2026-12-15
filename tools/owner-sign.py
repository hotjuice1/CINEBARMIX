"""Offline Windows signing on a trusted workstation. Never invoke in CI."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read(tool, *args):
    return subprocess.check_output([tool, *args], text=True)


def validate(package, version, cert, previous):
    if package != "com.cinebarmix" or not re.fullmatch("[a-f0-9]{64}", cert):
        raise SystemExit("Wrong package or invalid certificate")
    if previous and (cert != previous["certificate"] or version <= previous["versionCode"]):
        raise SystemExit("Certificate mismatch or non-increasing versionCode")


def main():
    if os.environ.get("CI") or os.name != "nt":
        raise SystemExit("Only run on the trusted Windows owner workstation")
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("sha256")
    args = parser.parse_args()
    apk = args.apk.resolve(strict=True)
    if digest(apk) != args.sha256.lower():
        raise SystemExit("Input checksum mismatch")
    home = Path(os.environ["LOCALAPPDATA"]) / "CINEBARMIX" / "test-signing"
    for parent in (home, *home.parents):
        if (parent / ".git").exists() or parent.is_symlink():
            raise SystemExit("Use a private local directory outside Git")
    home.mkdir(parents=True, exist_ok=True)
    key, record = home / "owner.p12", home / "last.json"
    previous = json.loads(record.read_text()) if record.exists() else None
    if previous and not key.exists():
        raise SystemExit("Restore the original key before continuing")
    # Require explicit SDK/JDK roots. Do not search an untrusted checkout for tools.
    sdk = Path(os.environ["ANDROID_HOME"]).resolve(strict=True)
    build = sdk / "build-tools" / "35.0.0"
    java = Path(os.environ["JAVA_HOME"]).resolve(strict=True) / "bin"
    signer = [java / "java.exe", "-jar", build / "lib" / "apksigner.jar"]
    for tool in (build / "aapt.exe", signer[2], signer[0], java / "keytool.exe"):
        if not tool.is_file():
            raise SystemExit(f"Required signing tool missing: {tool}")
    if not key.exists():
        subprocess.run([java / "keytool.exe", "-genkeypair", "-storetype", "PKCS12",
                        "-keystore", key, "-alias", "cinebar-test", "-keyalg", "RSA",
                        "-keysize", "3072", "-validity", "3650", "-dname", "CN=CINEBARMIX Test"], check=True)
    with tempfile.TemporaryDirectory(dir=home) as tmp:
        source, signed = Path(tmp) / "input.apk", Path(tmp) / "signed.apk"
        shutil.copyfile(apk, source)
        if digest(source) != args.sha256.lower():
            raise SystemExit("Input changed")
        info = read(build / "aapt.exe", "dump", "badging", source)
        match = re.search(r"package: name='([^']+)' versionCode='(\d+)'", info)
        if not match or match[1] != "com.cinebarmix":
            raise SystemExit("Expected the owner APK")
        version = int(match[2])
        result = home / f"cinebarmix-{version}.apk"
        if result.exists():
            raise SystemExit("Refusing to overwrite an existing signed APK")
        subprocess.run([*signer, "sign", "--ks", key, "--ks-key-alias", "cinebar-test",
                        "--out", signed, source], check=True)
        proof = read(*signer, "verify", "--print-certs", signed)
        cert, = re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", proof)
        validate(match[1], version, cert, previous)
        evidence = json.dumps(dict(versionCode=version, certificate=cert,
                                   source=digest(source), sha256=digest(signed)), indent=2)
        signed.rename(result)
        result.with_suffix(".json").write_text(evidence)
        temp = Path(tmp) / "proof.json"
        temp.write_text(evidence)
        temp.replace(record)
        print(result.name, evidence)


if __name__ == "__main__":
    main()
