#!/usr/bin/env bash
# Run with: bazel run //:refresh_schemas
set -euo pipefail

cd "$BUILD_WORKSPACE_DIRECTORY"

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

curl -fsSL -o "$tmp/pypi.json" https://pypi.org/pypi/tavern/json
version=$(yq -p=json -o=yaml '.info.version' "$tmp/pypi.json")
url=$(yq -p=json -o=yaml '.urls[] | select(.packagetype == "bdist_wheel") | .url' "$tmp/pypi.json")
curl -fsSL -o "$tmp/tavern.whl" "$url"
unzip -q "$tmp/tavern.whl" -d "$tmp"

# Convert everything before copying, so that a failure leaves the repo unchanged
yq -o=json . "$tmp/tavern/_core/schema/tests.jsonschema.yaml" > "$tmp/core.json"
yq -o=json . "$tmp/tavern/_plugins/rest/jsonschema.yaml" > "$tmp/http.json"
sed "s/currently from Tavern [0-9.]*[0-9]/currently from Tavern $version/" README.md > "$tmp/README.md"
grep -qF "currently from Tavern $version." "$tmp/README.md"

cp "$tmp/core.json" core/src/main/resources/tavern/core.schema.json
cp "$tmp/http.json" backends/http/src/main/resources/tavern/http.schema.json
cp "$tmp/README.md" README.md

echo "The schemas are now from Tavern $version"
