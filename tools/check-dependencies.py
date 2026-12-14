"""Check public Maven coordinates from the strict Gradle graph, including transitives."""
import json
import time
import urllib.request
import xml.etree.ElementTree as ET


def query(batch):
    payload = {"queries": [{"package": {"ecosystem": "Maven", "name": name},
                            "version": version} for name, version in batch]}
    req = urllib.request.Request("https://api.osv.dev/v1/querybatch",
                                 data=json.dumps(payload).encode(),
                                 headers={"Content-Type": "application/json"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=60) as response:
                results = json.load(response)["results"]
            if len(results) != len(batch):
                raise ValueError("Incomplete OSV response")
            return results
        except OSError:
            if attempt == 2:
                raise
            time.sleep(3 * (attempt + 1))


def main():
    root = ET.parse("gradle/verification-metadata.xml")
    packages = sorted({(f"{item.attrib['group']}:{item.attrib['name']}", item.attrib["version"])
                       for item in root.findall(".//{*}component")})
    if not packages:
        raise SystemExit("Empty dependency graph")
    found = set()
    for offset in range(0, len(packages), 100):
        batch = packages[offset:offset + 100]
        for (name, version), result in zip(batch, query(batch)):
            for advisory in result.get("vulns", []):
                found.add((name, version, advisory["id"]))
    print(f"OSV Maven packages={len(packages)} findings={len(found)}")
    for item in sorted(found):
        print(*item)
    if found:
        raise SystemExit("Review findings before integration")


if __name__ == "__main__":
    main()
