"""Extract result counts and test names without XML system properties or console logs."""

import argparse
import hashlib
import json
from pathlib import Path
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("baseline", type=Path, help="isolated app source archive")
parser.add_argument("output", type=Path)
args = parser.parse_args()
directory = args.baseline / "app/build/test-results/testDebugUnitTest"
classes = [
    "com.into.websoso.ui.splash.SplashViewModelTest",
    "com.into.websoso.ui.main.home.HomeStartupRequestTest",
    "com.into.websoso.ui.main.home.HomeViewModelTest",
    "com.into.websoso.ui.main.home.HomeSectionReleaseTest",
    "com.into.websoso.ui.main.home.HomeSectionLoaderTest",
]
suites = []
totals = dict.fromkeys(["tests", "failures", "errors", "skipped"], 0)
for classname in classes:
    path = directory / f"TEST-{classname}.xml"
    raw = path.read_bytes()
    root = ET.fromstring(raw)
    if root.attrib["name"] != classname:
        raise ValueError(f"unexpected suite in {path.name}")
    counts = {field: int(root.attrib[field]) for field in totals}
    cases = [test.attrib["name"] for test in root.findall("testcase")]
    if not cases or len(cases) != counts["tests"]:
        raise ValueError(f"missing test results in {path.name}")
    suites.append({
        "class": classname,
        **counts,
        "xml_sha256": hashlib.sha256(raw).hexdigest(),
        "cases": cases,
    })
    for field in totals:
        totals[field] += counts[field]
report = {"gradle_task": ":app:testDebugUnitTest", "totals": totals, "suites": suites}
args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n")
