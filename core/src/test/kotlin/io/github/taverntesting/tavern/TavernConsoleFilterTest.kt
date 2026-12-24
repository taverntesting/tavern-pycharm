package io.github.taverntesting.tavern

import com.intellij.execution.filters.OpenFileHyperlinkInfo
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class TavernConsoleFilterTest : BasePlatformTestCase() {
  private lateinit var first: VirtualFile
  private lateinit var second: VirtualFile

  override fun setUp() {
    super.setUp()
    val folder = FileUtil.createTempDirectory("tavern", null)
    VfsRootAccess.allowRootAccess(testRootDisposable, folder.path)
    fun create(name: String): VirtualFile {
      val file = folder.resolve(name).apply { writeText("a\n".repeat(30)) }
      return LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)!!
    }
    first = create("test_a.tavern.yaml")
    second = create("test_b.tavern.yaml")
  }

  fun testLinksStagesToTheFileOfTheFailureAboveThem() {
    val links = links(
      "tests/test_a.tavern.yaml:3 (${first.path}::Get a user)\n",
      "Source test stage (line 18):\n",
      "    status_code: 200\n",
      "tests/test_b.tavern.yaml:1 (${second.path}::Other (test)[a-b])\n",
      "Source test stage (line 4):\n",
    )
    assertEquals(
      listOf(
        Link("tests/test_a.tavern.yaml:3", first, 2),
        Link("line 18", first, 18),
        Link("tests/test_b.tavern.yaml:1", second, 0),
        Link("line 4", second, 4),
      ),
      links,
    )
  }

  fun testLinksTheFormatThatNamesTheFile() {
    assertEquals(
      listOf(Link("${second.path}:19", second, 18)),
      links("Source test stage (${second.path}:19):\n"),
    )
  }

  fun testIgnoresStagesFromAnUnknownFile() {
    assertEquals(emptyList<Link>(), links("Source test stage (line 18):\n", "Source test stages:\n"))
  }

  private data class Link(val text: String, val file: VirtualFile?, val zeroBasedLine: Int)

  private fun links(vararg lines: String): List<Link> {
    val filter = TavernConsoleFilter(project)
    val output = StringBuilder()
    return lines.mapNotNull { line ->
      output.append(line)
      val item = filter.applyFilter(line, output.length)?.resultItems?.single() ?: return@mapNotNull null
      val descriptor = (item.hyperlinkInfo as OpenFileHyperlinkInfo).descriptor!!
      // The link stores an offset, and every line in these files is two characters long
      Link(output.substring(item.highlightStartOffset, item.highlightEndOffset), descriptor.file, descriptor.offset / 2)
    }
  }
}
