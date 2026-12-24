# Adapted from intellij_platform_sdk/extension.bzl in https://github.com/bazelbuild/intellij
# Copyright The Bazel Authors. Licensed under the Apache License, Version 2.0.
"""Fetches the PyCharm SDK, its test framework and the JetBrains Runtime."""

_REPOSITORY = "https://www.jetbrains.com/intellij-repository/releases/com/jetbrains/intellij"
_SDK_URL = _REPOSITORY + "/pycharm/pycharmPY/{version}/pycharmPY-{version}.zip"
_TEST_JAR_URL = _REPOSITORY + "/{group}/{name}/{build}/{name}-{build}.jar"
_JBR_URL = "https://cache-redirector.jetbrains.com/intellij-jbr/{name}.tar.gz"

def _pycharm_sdk_impl(rctx):
    rctx.download_and_extract(
        url = _SDK_URL.format(version = rctx.attr.version),
        sha256 = rctx.attr.sha256,
    )

    # The test framework is published separately, under the build number of the IDE
    build = json.decode(rctx.read("product-info.json"))["buildNumber"]
    for jar, sha256 in rctx.attr.test_jars.items():
        group, name = jar.split(":")
        rctx.download(
            url = _TEST_JAR_URL.format(group = group, name = name, build = build),
            output = "test-framework/%s.jar" % name,
            sha256 = sha256,
        )
    rctx.symlink(rctx.attr.build_file, "BUILD.bazel")

_pycharm_sdk = repository_rule(
    implementation = _pycharm_sdk_impl,
    attrs = {
        "version": attr.string(mandatory = True),
        "sha256": attr.string(mandatory = True),
        "test_jars": attr.string_dict(mandatory = True),
        "build_file": attr.label(default = "//intellij_sdk:BUILD.pycharm"),
    },
)

def _platform(rctx):
    os = rctx.os.name.lower()
    arch = "aarch64" if rctx.os.arch in ["aarch64", "arm64"] else "x64"
    if os.startswith("linux"):
        return "linux-" + arch
    if os.startswith("mac os"):
        return "osx-" + arch
    if os.startswith("windows"):
        return "windows-" + arch
    fail("Unsupported OS: " + os)

def _jbr_impl(rctx):
    platform = _platform(rctx)
    if platform not in rctx.attr.sha256:
        fail("No JetBrains Runtime checksum for %s in MODULE.bazel" % platform)
    name = "jbrsdk-{}-{}-{}".format(rctx.attr.major, platform, rctx.attr.minor)
    rctx.download_and_extract(
        url = _JBR_URL.format(name = name),
        sha256 = rctx.attr.sha256[platform],
        strip_prefix = name + ("/Contents/Home" if platform.startswith("osx") else ""),
    )
    rctx.symlink(rctx.attr.build_file, "BUILD.bazel")

_jbr = repository_rule(
    implementation = _jbr_impl,
    attrs = {
        "major": attr.string(mandatory = True),
        "minor": attr.string(mandatory = True),
        "sha256": attr.string_dict(mandatory = True),
        "build_file": attr.label(default = "//intellij_sdk:BUILD.jbr"),
    },
)

def _intellij_impl(mctx):
    for mod in mctx.modules:
        for tag in mod.tags.pycharm:
            _pycharm_sdk(name = "pycharm", version = tag.version, sha256 = tag.sha256, test_jars = tag.test_jars)
        for tag in mod.tags.jbr:
            _jbr(name = "jbr", major = tag.major, minor = tag.minor, sha256 = tag.sha256)

intellij = module_extension(
    implementation = _intellij_impl,
    tag_classes = {
        "pycharm": tag_class(attrs = {
            "version": attr.string(mandatory = True),
            "sha256": attr.string(mandatory = True),
            "test_jars": attr.string_dict(mandatory = True),
        }),
        "jbr": tag_class(attrs = {
            "major": attr.string(mandatory = True),
            "minor": attr.string(mandatory = True),
            "sha256": attr.string_dict(mandatory = True),
        }),
    },
)
