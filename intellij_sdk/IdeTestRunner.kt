// Adapted from IntegrationTestRunner.kt in https://github.com/bazelbuild/intellij
// Copyright 2025 The Bazel Authors. Licensed under the Apache License, Version 2.0.
package io.github.taverntesting.tavern.testing

import com.google.testing.junit.runner.BazelTestRunner
import java.nio.file.Files
import java.nio.file.Path

/** Points the IDE's folders at the test's temporary folder before any IDE class loads. */
object IdeTestRunner {
  private val folders = mapOf(
    "idea.home.path" to "home",
    "idea.config.path" to "config",
    "idea.system.path" to "system",
    "idea.log.path" to "logs",
    "user.home" to "userhome",
    "java.util.prefs.userRoot" to "userRoot",
    "java.util.prefs.systemRoot" to "systemRoot",
  )

  @JvmStatic
  fun main(args: Array<String>) {
    val root = Path.of(requireNotNull(System.getenv("TEST_TMPDIR")))
    for ((property, folder) in folders) {
      System.setProperty(property, Files.createDirectories(root.resolve(folder)).toString())
    }
    BazelTestRunner.main(args)
  }
}
