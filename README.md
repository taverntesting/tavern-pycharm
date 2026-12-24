# Tavern plugin for PyCharm

Editor support for [Tavern](https://github.com/taverntesting/tavern) tests in PyCharm 2026.2 and later.

![A Tavern test in PyCharm, with a run icon next to the test name and highlighted format variables](docs/images/editor.png)

![A control_flow Starlark script in a Tavern test, highlighted as code](docs/images/starlark.png)

## Install

1. Download `tavern.zip` from the [latest release](https://github.com/taverntesting/tavern-pycharm/releases/latest). Do not unzip it.
2. In PyCharm, open **Settings > Plugins** and choose **Install Plugin from Disk** from the gear menu.
3. Select `tavern.zip`, and restart PyCharm if it asks.

PyCharm does not update a plugin installed this way. To update, repeat these steps with the new release.

## Supported Tavern version

The plugin bundles Tavern's schemas, currently from Tavern 4.0.3. It does not read the version installed in your project. A key added in a newer Tavern shows as an error until the plugin is updated, even though the test runs.

## Check Starlark scripts

The plugin checks `control_flow`, `if`, `retry_until` and `fail_if` scripts with the Tavern installed in the project's interpreter. It shows nothing unless all of these are true:

- That Tavern has the `tavern.check_starlark` command, added in [taverntesting/tavern#1192](https://github.com/taverntesting/tavern/pull/1192).
- It is installed with the `scriptable` extra: `pip install 'tavern[scriptable]'`.
- The interpreter is local, not Docker or SSH, and the project is trusted.

To see why nothing shows, run `echo '[]' | python -m tavern.check_starlark` with that interpreter. It prints `[]` if the command exists.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) to build the plugin, refresh the schemas or add a backend.
