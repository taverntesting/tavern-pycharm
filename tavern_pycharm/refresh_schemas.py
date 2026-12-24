"""Run with: bazel run //tavern_pycharm:refresh_schemas"""

import json
import os
import re
import tempfile
from pathlib import Path
from zipfile import ZipFile

import yaml
from packaging.version import Version
from pypi_simple import DistributionPackage, PyPISimple

# Path in the Tavern wheel -> path in this repo
SCHEMAS = {
    "tavern/_core/schema/tests.jsonschema.yaml": "core/src/main/resources/tavern/core.schema.json",
    "tavern/_plugins/rest/jsonschema.yaml": "backends/http/src/main/resources/tavern/http.schema.json",
}


def latest_wheel(client: PyPISimple) -> DistributionPackage:
    wheels = [
        package
        for package in client.get_project_page("tavern").packages
        if package.package_type == "wheel"
        and not package.is_yanked
        and not Version(package.version).is_prerelease
    ]
    return max(wheels, key=lambda package: Version(package.version))


def main() -> None:
    repo = Path(os.environ["BUILD_WORKSPACE_DIRECTORY"])

    # Convert everything before writing, so that a failure leaves the repo unchanged
    outputs = {}
    with tempfile.TemporaryDirectory() as tmp, PyPISimple() as client:
        wheel = latest_wheel(client)
        wheel_path = Path(tmp, wheel.filename)
        client.download_package(wheel, wheel_path)
        with ZipFile(wheel_path) as archive:
            for source, target in SCHEMAS.items():
                schema = yaml.safe_load(archive.read(source))
                outputs[target] = (
                    json.dumps(schema, indent=2, ensure_ascii=False) + "\n"
                )

    outputs["README.md"], replaced = re.subn(
        r"(?<=currently from Tavern )[\d.]*\d",
        wheel.version,
        (repo / "README.md").read_text(encoding="utf-8"),
    )
    if replaced != 1:
        raise SystemExit(
            "README.md must say 'currently from Tavern <version>' exactly once"
        )

    for target, text in outputs.items():
        (repo / target).write_text(text, encoding="utf-8")

    print(f"The schemas are now from Tavern {wheel.version}")


if __name__ == "__main__":
    main()
