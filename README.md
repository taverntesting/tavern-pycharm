# Tavern plugin for PyCharm

Editor support for [Tavern](https://github.com/taverntesting/tavern) tests in PyCharm 2026.2 and later.

![A Tavern test in PyCharm, with a run icon next to the test name and highlighted format variables](docs/images/editor.png)

![A control_flow Starlark script in a Tavern test, highlighted as code](docs/images/starlark.png)

## Build and install

```shell
bazel test //...
bazel build //:tavern
```

The first build downloads the PyCharm SDK, which is about 1.3 GB.

In PyCharm, open **Settings > Plugins**, choose **Install Plugin from Disk** from the gear menu, and select `bazel-bin/tavern.zip`.

## Check Starlark scripts

The plugin checks `control_flow`, `if`, `retry_until` and `fail_if` scripts with the Tavern installed in the project's interpreter. It shows nothing unless all of these are true:

- That Tavern has the `tavern.check_starlark` command, added in [taverntesting/tavern#1192](https://github.com/taverntesting/tavern/pull/1192).
- It is installed with the `scriptable` extra: `pip install 'tavern[scriptable]'`.
- The interpreter is local, not Docker or SSH, and the project is trusted.

To see why nothing shows, run `echo '[]' | python -m tavern.check_starlark` with that interpreter. It prints `[]` if the command exists.

## Format the code

Run `pre-commit install` once. Each commit then runs the formatters and linters. ktlint needs Java. CI runs the same hooks.

## Refresh the schemas

The plugin bundles Tavern's schemas, currently from Tavern 4.0.2. It does not read the version installed in the user's project. A key added in a newer Tavern shows as an error until the plugin is updated, even though the test runs.

Refresh the schemas and [release the plugin](RELEASING.md) with each Tavern release that changes them. From a Tavern checkout in `$TAVERN`:

```shell
yq -o=json . "$TAVERN/tavern/_core/schema/tests.jsonschema.yaml" > core/src/main/resources/tavern/core.schema.json
yq -o=json . "$TAVERN/tavern/_plugins/rest/jsonschema.yaml" > backends/http/src/main/resources/tavern/http.schema.json
```

Do not edit the JSON files by hand. `TavernSchema.kt` adapts them for the IDE.

## Add a backend

In this repo:

1. Copy `backends/http` and replace the schema with the one from the Tavern backend.
2. Include its XML file from `core/src/main/resources/META-INF/plugin.xml`.
3. Add it to `plugin` in `BUILD.bazel`, and to the test classpath in `intellij_sdk/ide_test.bzl`.

In a separate plugin, depend on `io.github.taverntesting.tavern` and register the schema:

```xml
<extensions defaultExtensionNs="io.github.taverntesting.tavern">
  <backend schema="path/to/backend.schema.json"/>
</extensions>
```

The schema has the same form as a Tavern backend's `jsonschema.yaml`: new top-level keys go in `properties`, and new stage keys go in `definitions.stage.properties`.

## Update the PyCharm SDK

JetBrains does not publish checksums. Change `version` in `MODULE.bazel`, run the build, and copy the checksums from the errors. The runtime in `intellij.jbr` should match the one bundled with that PyCharm version.
