package io.github.taverntesting.tavern

import com.google.gson.JsonParser
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.projectRoots.ProjectJdkTable
import com.intellij.openapi.projectRoots.Sdk
import com.intellij.openapi.roots.ModuleRootModificationUtil
import com.intellij.openapi.util.io.FileUtil
import com.intellij.python.venv.sdk.flavors.VirtualEnvSdkFlavor
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.python.inspections.unresolvedReference.PyUnresolvedReferencesInspection
import com.jetbrains.python.sdk.PythonSdkAdditionalData
import com.jetbrains.python.sdk.PythonSdkType
import com.jetbrains.python.sdk.flavors.PyFlavorAndData
import com.jetbrains.python.sdk.flavors.PyFlavorData
import java.io.File

class StarlarkAnnotatorTest : BasePlatformTestCase() {
  private lateinit var python: File
  private lateinit var sdk: Sdk

  /** Sets up an interpreter that saves its input and replies with whatever [reply] is given. */
  override fun setUp() {
    super.setUp()
    python = FileUtil.createTempDirectory("python", null).resolve("python")
    python.writeText("#!/bin/sh\ncat > \"$0.in\"\ncat \"$0.out\"\n")
    python.setExecutable(true)

    sdk = ProjectJdkTable.getInstance().createSdk("Tavern test", PythonSdkType.getInstance())
    val modificator = sdk.sdkModificator
    modificator.homePath = python.path
    modificator.sdkAdditionalData = PythonSdkAdditionalData(
      PyFlavorAndData(PyFlavorData.Empty, VirtualEnvSdkFlavor.getInstance()),
      python.parentFile.toPath(),
    )
    WriteAction.runAndWait<RuntimeException> {
      modificator.commitChanges()
      ProjectJdkTable.getInstance().addJdk(sdk, testRootDisposable)
    }
    ModuleRootModificationUtil.setModuleSdk(module, sdk)
  }

  override fun tearDown() {
    try {
      ModuleRootModificationUtil.setModuleSdk(module, null)
    } finally {
      super.tearDown()
    }
  }

  fun testSendsEveryScriptWithItsKey() {
    reply("[]")
    highlight(
      """
      test_name: x
      stages:
        - name: a
          if: "'{name}' == \"b\""
          request:
            json:
              if: not a script
          retry_until: |
            x = 1
            x == 1
      finally:
        - name: b
          fail_if: response.failed
      control_flow: |-
        for i in range(3):
            log(i)
      """,
    )

    val sent = JsonParser.parseString(File("${python.path}.in").readText()).asJsonArray
      .map { it.asJsonObject }.map { it["key"].asString to it["script"].asString.trimEnd() }
    assertEquals(
      listOf(
        "if" to "'{name}' == \"b\"",
        "retry_until" to "x = 1\nx == 1",
        "fail_if" to "response.failed",
        "control_flow" to "for i in range(3):\n    log(i)",
      ),
      sent,
    )
  }

  fun testUnderlinesProblemsWithTheRightSeverity() {
    reply(
      """[
        [{"kind": "undefined-name", "line": 1, "column": 15, "end_line": 1, "end_column": 18, "message": "no foo"}],
        [{"kind": "syntax-error", "line": 2, "column": 5, "end_line": 2, "end_column": 8, "message": "bad log"},
         {"kind": "type-error", "line": 3, "column": 11, "end_line": 3, "end_column": 14, "message": "bad bar"}]
      ]""",
    )
    val problems = highlight(
      """
      stages:
        - name: a
          if: "\"a\" == 'b' or foo"
      control_flow: |
        for i in range(3):
            log(i)
        x = "😀" + bar
      """,
    )

    assertEquals(
      listOf(
        Triple("foo", "no foo", HighlightSeverity.WEAK_WARNING),
        Triple("log", "bad log", HighlightSeverity.ERROR),
        Triple("bar", "bad bar", HighlightSeverity.WARNING),
      ),
      problems,
    )
  }

  fun testUnderlinesAMistakeAtTheEndOfTheScript() {
    reply(
      """[[{"kind": "syntax-error", "line": 1, "column": 5, "end_line": 1, "end_column": 6, "message": "unfinished"}]]""",
    )
    assertEquals(
      listOf(Triple("=", "unfinished", HighlightSeverity.ERROR)),
      highlight("stages:\n  - name: a\n    if: 1 ==\n"),
    )
  }

  fun testShowsProblemsInAnIncludedScriptOnTheInclude() {
    myFixture.addFileToProject("flow.star", "x = 1\nfoo()\n")
    reply(
      """[[{"kind": "undefined-name", "line": 2, "column": 1, "end_line": 2, "end_column": 4, "message": "no foo"}]]""",
    )
    assertEquals(
      listOf(Triple("!include flow.star", "flow.star:2:1: no foo", HighlightSeverity.WEAK_WARNING)),
      highlight("control_flow: !include flow.star\n"),
    )
  }

  fun testDoesNothingWhenTavernCannotCheck() {
    python.writeText("#!/bin/sh\necho 'No module named tavern.check_starlark' >&2\nexit 1\n")
    assertEquals(emptyList<Any>(), highlight("control_flow: 1 =="))

    reply("not json")
    python.writeText("#!/bin/sh\ncat > /dev/null\necho 'not json'\n")
    assertEquals(emptyList<Any>(), highlight("control_flow: 2 =="))
  }

  fun testHidesPythonsOwnProblems() {
    reply("[]")
    myFixture.enableInspections(PyUnresolvedReferencesInspection::class.java)
    val problems = highlight(
      """
      stages:
        - name: a
          if: "{name!r} == 'b'"
      control_flow: |
        load("@tavern_helpers.star", "run_stage")
        run_stage("a")
      """,
    )
    assertEquals(emptyList<Any>(), problems)
  }

  private fun reply(json: String) = File("${python.path}.out").writeText(json)

  private fun highlight(text: String): List<Triple<String, String, HighlightSeverity>> {
    myFixture.configureByText("test_x.tavern.yaml", text.trimIndent())
    return myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING).map { Triple(it.text, it.description, it.severity) }
  }
}
