"""Populate a fresh git-archive copy with public dummy debug build inputs."""

import argparse
import json
import os
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("mode", choices=["baseline", "bench"])
parser.add_argument("archive", type=Path)
parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME"))
args = parser.parse_args()
root = args.archive.resolve()
if not args.sdk or not (args.sdk / "platforms/android-36/android.jar").is_file():
    parser.error("--sdk must point to an Android SDK containing platform 36")
if (root / ".git").exists() or not (root / "app/build.gradle.kts").is_file():
    parser.error("use a fresh git-archive copy outside the checkout")
paths = [root / "local.properties", root / "app/google-services.json"]
if any(path.exists() for path in paths):
    parser.error("existing machine-local inputs detected; use a fresh archive")

package = "com.into.websoso.debug"
if args.mode == "bench":
    package = "com.into.websoso.bench1018"
    gradle = root / "app/build.gradle.kts"
    source = gradle.read_text()
    original = 'applicationIdSuffix = ".debug"'
    if source.count(original) != 1:
        parser.error("expected exactly one debug suffix")
    gradle.write_text(source.replace(original, 'applicationIdSuffix = ".bench1018"'))

paths[0].write_text(
    f"sdk.dir={args.sdk.resolve()}\n"
    "debug.base.url=http://127.0.0.1:1/\n"
    "release.base.url=http://127.0.0.1:1/\n"
    "s3.url=http://127.0.0.1:1/\n"
    "kakao.app.key=bench1018fixture\n"
    "amplitude.key=bench1018fixture\n"
)
google = {
    "project_info": {
        "project_number": "101800000000",
        "project_id": "wss-bench1018-fixture",
    },
    "client": [{
        "client_info": {
            "mobilesdk_app_id": "1:101800000000:android:0000000000000000",
            "android_client_info": {"package_name": package},
        },
        "api_key": [{"current_key": "AIza" + "0" * 35}],
    }],
    "configuration_version": "1",
}
paths[1].write_text(json.dumps(google, indent=2) + "\n")
