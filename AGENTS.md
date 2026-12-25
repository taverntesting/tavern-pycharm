This file provides guidance to AI coding tools when working with code in this repository.

A PyCharm plugin (Kotlin) and a VS Code extension, both built with Bazel, for [Tavern](https://github.com/taverntesting/tavern) API tests, which are `*.tavern.yaml` files run by pytest. They support PyCharm 2026.2 and VS Code 1.91, and later. Only HTTP has a backend module so far.

## Commands

```shell
bazel test //...                                                      # all tests
bazel test //core:TavernRunTest                                       # one class
bazel test //core:TavernRunTest --test_filter=testQuotesTheTestName   # one method
bazel build //:tavern                                                 # the plugin, at bazel-bin/tavern.zip
bazel build //vscode:tavern_vsix                                      # the extension, at bazel-bin/vscode/tavern.vsix
pre-commit run --all-files                                            # format with ktlint, buildifier and ruff
```

- The first build downloads the PyCharm SDK (about 1.3 GB).
- `bazel test //...` may not build the zip, depending on the user's own bazelrc. Build `//:tavern` explicitly before installing or checking it.
- Failed tests log thousands of lines, including a harmless `UnsatisfiedLinkError` for JNA. Search `bazel-testlogs/<package>/<Test>/test.log` for `^[0-9]+\) test` and `AssertionFailedError`.

See CONTRIBUTING.md for refreshing the schemas, adding a backend and updating the SDK, and README.md for what the Starlark check needs.

## Architecture

`core/` holds all the Kotlin and `plugin.xml`. `backends/<name>/` holds a backend's schema and an XML file that registers it, which core's `plugin.xml` pulls in with `xi:include`. `//:plugin` merges them into one jar. Other people's plugins can register a schema through the same extension point, `io.github.taverntesting.tavern.backend`.

**VS Code (`vscode/`).** Has no code of its own: `package.json` configures the Red Hat YAML and Microsoft Python extensions. The Python extension finds and runs the tests, because its pytest collector accepts any `pytest.Item`. The build runs `buildTavernSchema` on the JVM to write the schema. It passes a different pattern for tagged values, because VS Code's YAML server removes the tag. The grammars cannot filter by file name, so they only match inside top-level `stages`, `finally` and `control_flow`.

**Schema (`BuildTavernSchema.kt`).** The JSON files are unedited copies of Tavern's schemas. `buildTavernSchema` merges them when the plugin runs, then changes them to match how Tavern really validates: `oneOf` becomes `anyOf`, every non-string type also accepts `^!` strings (the IDE sees `!anyint` as a string), and keys of backends without a module are allowed. `stages` items use `if`/`then`/`else` on `type: ref`, because otherwise one typo also marks every valid key in the stage.

**Running tests (`TavernRun.kt`).** The producer fills in PyCharm's own `PyTestConfiguration` rather than defining a new type, so debugging and "rerun failed tests" come for free. One test is a `CUSTOM` target with `path::name` in `additionalArguments`; a whole file is a `PATH` target.

**Going to source (`TavernConsoleFilter.kt`).** Clicking a test in the results tree already works without plugin code. The filter only links lines in the output text. Tavern's `Source test stage (line N)` does not name its file and counts from 0, so the filter remembers the file from the line that PyCharm prints above it.

**`$ext` (`TavernReferences.kt`).** Resolves through source roots and installed packages, then the folders that pytest adds to `sys.path` for each `conftest.py`. `TAVERN_INCLUDE` does not affect Python imports, so it is not used.

**Starlark (`StarlarkAnnotator.kt`).** Runs `python -m tavern.check_starlark` with the project's interpreter. That command lives in the Tavern repo, and `StarlarkProblem` must match its JSON output. The tests use a fake interpreter, so they do not notice if the format changes.

**Starlark colours (`StarlarkInjection.kt`).** Injects Python into the scripts for its colours only. Python's own errors are hidden, because it does not know `load` or format variables such as `{name!r}`. A quoted script with escapes, or a folded one, stays plain: PyCharm reads Python strings as they are in the file and logs an internal error for `\"a\"`.

**SDK and tests (`intellij_sdk/`).** `extension.bzl` downloads PyCharm, its test framework and the JetBrains Runtime. The plugin compiles against `//intellij_sdk:sdk`, which is `neverlink` to keep IDE classes out of the jar. `ide_tests` creates one target for each `*Test.kt` file and runs it in a headless PyCharm.

## Traps

- Tests load everything in one class loader, so they pass even if `plugin.xml` is missing a dependency. After using a class from a new IDE module, add the module to `<dependencies>` and run JetBrains' [Plugin Verifier](https://github.com/JetBrains/intellij-plugin-verifier) on the zip.
- The IDE's classes target Java 25 and the plugin targets 21, so calling some of the IDE's inline Kotlin functions fails with "cannot inline bytecode". Use the Java equivalent.
- `api_version` in `intellij_sdk/BUILD.bazel` must not be newer than the Kotlin in the oldest supported IDE, because the plugin uses the IDE's standard library.
- A test that needs an interpreter must add its SDK to `ProjectJdkTable` with `PythonSdkAdditionalData`. See `StarlarkAnnotatorTest`.
