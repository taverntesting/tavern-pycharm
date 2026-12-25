# Contributing

To publish a new version, see [RELEASING.md](RELEASING.md).

## Build and test

```shell
bazel test //...
bazel build //:tavern //vscode:tavern_vsix
```

The first build downloads the PyCharm SDK, which is about 1.3 GB. The VS Code extension needs it too, because its schema is built by the Kotlin code that the PyCharm plugin uses.

To try the PyCharm plugin, [install it from disk](README.md#install-in-pycharm), but select `bazel-bin/tavern.zip`. For VS Code, run `code --install-extension bazel-bin/vscode/tavern.vsix`.

After changing `vscode/package.json`, update the lock file with `pnpm --dir vscode install --lockfile-only`.

## Format the code

Run `pre-commit install` once. Each commit then runs the formatters and linters. ktlint needs Java. CI runs the same hooks.

## Refresh the schemas

Refresh the schemas and [release the plugins](RELEASING.md) with each Tavern release that changes them. This copies them from the latest release on PyPI, and updates the version in the README:

```shell
bazel run //tavern_pycharm:refresh_schemas
```

Do not edit the JSON files by hand. `BuildTavernSchema.kt` adapts them for both editors.

## Add a backend

In this repo:

1. Copy `backends/http`, add the Tavern backend's schema to `tavern_pycharm/refresh_schemas.py`, and run it to replace the copied one.
2. Include its XML file from `core/src/main/resources/META-INF/plugin.xml`.
3. Add it to `plugin` in `BUILD.bazel`, and to the test classpath in `intellij_sdk/ide_test.bzl`.
4. Export its schema to `//vscode`, and add it to `_BACKEND_SCHEMAS` in `vscode/BUILD.bazel`.

In a separate PyCharm plugin, depend on `io.github.taverntesting.tavern` and register the schema:

```xml
<extensions defaultExtensionNs="io.github.taverntesting.tavern">
  <backend schema="path/to/backend.schema.json"/>
</extensions>
```

The schema has the same form as a Tavern backend's `jsonschema.yaml`: new top-level keys go in `properties`, and new stage keys go in `definitions.stage.properties`.

## Update the PyCharm SDK

JetBrains does not publish checksums. Change `version` in `MODULE.bazel`, run the build, and copy the checksums from the errors. The runtime in `intellij.jbr` should match the one bundled with that PyCharm version.
