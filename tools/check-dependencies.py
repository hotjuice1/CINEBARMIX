"""Check public Maven coordinates from the strict Gradle graph, including transitives."""
import json
from collections import defaultdict, deque
from pathlib import Path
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


def scope(config):
    name = config.split(":")[-1].lower()
    if name == "debugruntimeclasspath":
        return "runtime"
    if "test" in name:
        return "test"
    if name == "classpath":
        return "plugin"
    return "build"


def paths(graphs):
    selected = defaultdict(dict)
    incomplete = set()
    for graph in graphs:
        config = graph["config"]
        domain = scope(config)
        incomplete.update((config, item) for item in graph["unresolved"])
        edges = defaultdict(set)
        for parent, child in graph["edges"]:
            edges[parent].add(child)
        todo = deque([(graph["root"], [])])
        seen = set()
        while todo:
            parent, chain = todo.popleft()
            if parent in seen:
                continue
            seen.add(parent)
            for child in sorted(edges[parent]):
                route = chain + [child]
                todo.append((child, route))
                if child.count(":") == 2 and not child.startswith("project "):
                    trace = config + " > " + " > ".join(route)
                    previous = selected[child].get(domain)
                    if previous is None or len(trace) < len(previous):
                        selected[child][domain] = trace
    return selected, incomplete


def main():
    directory = Path("dependency-evidence")
    metadata = {":".join(item.attrib[key] for key in ("group", "name", "version"))
                for item in ET.parse("gradle/verification-metadata.xml").findall(".//{*}component")}
    with (directory / "graphs.jsonl").open() as graphs:
        selected, incomplete = paths(map(json.loads, graphs))
    modules = sorted(metadata | selected.keys())
    if not metadata or not selected:
        raise SystemExit("Missing verification data or actual graph")
    runtime = set((directory / "debug-runtime.txt").read_text().splitlines())
    problems = []
    for domain, marker in [("runtime", "androidx.media3:media3-exoplayer:"),
                           ("plugin", "com.android.tools.build:gradle:"),
                           ("test", "junit:junit:"), ("build", "org.jetbrains.kotlin:")]:
        group = {key for key, traces in selected.items() if domain in traces}
        print(f"SCOPE {domain} modules={len(group)}")
        if not any(k.startswith(marker) for k in group) or (domain == "runtime" and group != runtime):
            problems.append(domain)
    if incomplete:
        problems.append(f"unresolved={sorted(incomplete)[:10]}")
    if selected.keys() - metadata:
        print("Resolved coordinates without separate verification records", sorted(selected.keys() - metadata))
    hits = defaultdict(set)
    for offset in range(0, len(modules), 100):
        batch = modules[offset:offset + 100]
        for key, result in zip(batch, query([x.rsplit(":", 1) for x in batch])):
            if not isinstance(result, dict) or set(result) - {"vulns", "next_page_token"} or result.get("next_page_token"):
                raise SystemExit("Incomplete or unexpected OSV result")
            for finding in result.get("vulns", []):
                hits[key].add(finding["id"])
    with (directory / "scope.tsv").open("w") as report:
        print("module", "scope", "advisories", "shortest path", sep="\t", file=report)
        for key in modules:
            domains = selected.get(key) or {"metadata-only": "unconfirmed, review required"}
            ids = ",".join(sorted(hits.get(key, ())))
            for domain, trace in sorted(domains.items()):
                print(key, domain, ids, trace, sep="\t", file=report)
                if ids:
                    print("OSV_PATH", domain, trace, key, ids)
    print(f"OSV modules={len(modules)} findings={sum(map(len, hits.values()))} "
          f"metadataOnly={len(metadata - selected.keys())} coverageErrors={problems}")
    # Missing paths cannot authorize an exclusion.
    if problems or hits:
        raise SystemExit("Incomplete graph or OSV findings require review")


if __name__ == "__main__":
    main()
