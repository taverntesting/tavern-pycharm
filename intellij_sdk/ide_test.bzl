# Adapted from build_defs/intellij_integration_test.bzl in https://github.com/bazelbuild/intellij
# Copyright The Bazel Authors. Licensed under the Apache License, Version 2.0.
"""Runs JUnit tests inside a headless PyCharm with the plugin loaded."""

load("@rules_java//java:defs.bzl", "java_test")
load("@rules_kotlin//kotlin:jvm.bzl", "kt_jvm_library")

_ADD_OPENS = [
    "--add-opens=%s=ALL-UNNAMED" % package
    for package in [
        # keep sorted
        "java.base/java.io",
        "java.base/java.lang",
        "java.base/java.nio",
        "java.base/java.util",
        "java.base/java.util.concurrent",
        "java.base/jdk.internal.ref",
        "java.base/jdk.internal.vm",
        "java.base/sun.nio.ch",
        "java.base/sun.nio.fs",
        "java.desktop/java.awt",
        "java.desktop/java.awt.event",
        "java.desktop/javax.swing",
        "java.desktop/javax.swing.plaf.basic",
        "java.desktop/javax.swing.text",
        "java.desktop/javax.swing.text.html",
        "java.desktop/javax.swing.text.html.parser",
        "java.desktop/sun.awt",
        "java.desktop/sun.awt.image",
        "java.desktop/sun.font",
        "java.desktop/sun.swing",
        "java.desktop/sun.swing.text",
    ]
]

_IDE_FLAGS = [
    "-Didea.classpath.index.enabled=false",
    "-Didea.force.use.core.classloader=true",
    "-Didea.platform.prefix=Python",
    "-Djava.awt.headless=true",
    "-DNO_FS_ROOTS_ACCESS_CHECK=true",
]

def ide_tests(name, srcs, package, associates = []):
    """Creates one test target for each *Test.kt file.

    Args:
      name: name of the library that holds all the test classes.
      srcs: Kotlin files. Files not ending in Test.kt are shared helpers.
      package: Kotlin package of the test classes.
      associates: Kotlin modules whose internal declarations the tests use.
    """
    kt_jvm_library(
        name = name,
        testonly = True,
        srcs = srcs,
        associates = associates,
        deps = ["//intellij_sdk:sdk_for_tests"],
    )
    for src in srcs:
        test = src.split("/")[-1].removesuffix(".kt")
        if not test.endswith("Test"):
            continue
        java_test(
            name = test,
            size = "medium",
            jvm_flags = _ADD_OPENS + _IDE_FLAGS,
            main_class = "io.github.taverntesting.tavern.testing.IdeTestRunner",
            test_class = package + "." + test,
            runtime_deps = [
                name,
                "//backends/http",
                "//core",
                "//intellij_sdk:test_runner",
            ],
        )
