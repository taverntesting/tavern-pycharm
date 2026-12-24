# Contributing

To publish a new version, see [RELEASING.md](RELEASING.md).

## Build and test

```shell
bazel test //...
bazel build //:tavern
```

The first build downloads the PyCharm SDK, which is about 1.3 GB.

To try the build, [install it from disk](README.md#install), but select `bazel-bin/tavern.zip`.

## Format the code

Run `pre-commit install` once. Each commit then runs the formatters and linters. ktlint needs Java. CI runs the same hooks.

## Refresh the schemas

Refresh the schemas and [release the plugin](RELEASING.md) with each Tavern release that changes them. This copies them from the latest release on PyPI, and updates the version in the README:

```shell
bazel run //tavern_pycharm:refresh_schemas
```

Do not edit the JSON files by hand. `TavernSchema.kt` adapts them for the IDE.

## Add a backend

In this repo:

1. Copy `backends/http`, add the Tavern backend's schema to `tavern_pycharm/refresh_schemas.py`, and run it to replace the copied one.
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
