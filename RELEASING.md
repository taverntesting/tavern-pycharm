# Releasing

Anyone with write access can release from `main`. Release after a user-facing change, and after each Tavern release that changes its schemas.

The git tag is the only place the version is set. Bazel writes it into `plugin.xml`, and local builds are `0.0.0-dev`.

## Choose the version

Use `MAJOR.MINOR.PATCH`, with no `v` in front.

- **Major**: drop support for a PyCharm version, or change the `io.github.taverntesting.tavern.backend` extension point in a way that breaks other plugins.
- **Minor**: add a feature, a backend or newer Tavern schemas.
- **Patch**: only fix bugs.

While the version is `0.x`, a minor release may also contain breaking changes.

## Before the release

1. If the schemas changed, refresh them (see [CONTRIBUTING.md](CONTRIBUTING.md#refresh-the-schemas)).
2. Check that CI passes on `main`.
3. Run `bazel build //:tavern`, then run JetBrains' [Plugin Verifier](https://github.com/JetBrains/intellij-plugin-verifier) on `bazel-bin/tavern.zip` with the oldest and newest supported PyCharm. The tests do not notice a dependency that is missing from `plugin.xml`.
4. Install the zip in PyCharm. Run a passing and a failing test, and follow the link in the failure.

## Release

```shell
gh release create 0.1.0 --target main --generate-notes
```

The `release` workflow then runs the tests, builds the plugin and attaches `tavern.zip` to the release.

## After the release

Download `tavern.zip` from the release and install it. Check that **Settings > Plugins** shows the new version.

## If something goes wrong

- **The workflow failed**: the release has no zip. Rerun the workflow if the cause was temporary. Otherwise delete the release and its tag with `gh release delete 0.1.0 --cleanup-tag`, fix the problem and release again.
- **The plugin is broken**: mark the release as a pre-release, so that the previous one is shown as the latest. Then fix it and release a new patch version. Never replace the zip of a published version.
