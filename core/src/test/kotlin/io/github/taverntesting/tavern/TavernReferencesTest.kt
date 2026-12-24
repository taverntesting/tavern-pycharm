package io.github.taverntesting.tavern

import com.intellij.psi.PsiElement
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.python.psi.PyFile
import com.jetbrains.python.psi.PyFunction

class TavernReferencesTest : BasePlatformTestCase() {
  override fun setUp() {
    super.setUp()
    myFixture.addFileToProject("helpers/__init__.py", "")
    myFixture.addFileToProject("helpers/auth.py", "def make_token():\n    pass\n")
    myFixture.addFileToProject("tests/conftest.py", "")
    myFixture.addFileToProject("tests/local_helpers.py", "def check(response):\n    pass\n")
  }

  fun testFunctionInASourceRoot() {
    val target = resolve("api/test_x.tavern.yaml", "\$ext:\n  function: helpers.auth:make_<caret>token")
    assertEquals("make_token", (target as PyFunction).name)
  }

  fun testModule() {
    val target = resolve("api/test_x.tavern.yaml", "\$ext:\n  function: \"helpers.au<caret>th:make_token\"")
    assertEquals("auth.py", (target as PyFile).name)
  }

  fun testFunctionBesideConftest() {
    val target = resolve(
      "tests/api/test_x.tavern.yaml",
      "verify_response_with:\n  function: local_helpers:che<caret>ck",
    )
    assertEquals("check", (target as PyFunction).name)
  }

  fun testExtInAnIncludedFile() {
    val target = resolve("tests/common.yaml", "\$ext:\n  function: helpers.auth:make_<caret>token")
    assertEquals("make_token", (target as PyFunction).name)
  }

  fun testMissingFunction() {
    assertNull(resolve("tests/test_x.tavern.yaml", "\$ext:\n  function: helpers.auth:mis<caret>sing"))
  }

  fun testPlainFunctionKeyInOtherYaml() {
    configure("tests/other.yaml", "function: helpers.auth:make_<caret>token")
    assertNull(myFixture.getReferenceAtCaretPosition())
  }

  private fun configure(path: String, text: String) {
    myFixture.configureFromExistingVirtualFile(myFixture.addFileToProject(path, text).virtualFile)
  }

  private fun resolve(path: String, text: String): PsiElement? {
    val caret = text.indexOf("<caret>")
    configure(path, text.replace("<caret>", ""))
    myFixture.editor.caretModel.moveToOffset(caret)
    return myFixture.getReferenceAtCaretPositionWithAssertion().resolve()
  }
}
