package io.github.taverntesting.tavern

import com.intellij.execution.filters.ConsoleFilterProvider
import com.intellij.execution.filters.Filter
import com.intellij.execution.filters.OpenFileHyperlinkInfo
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile

// Printed by PyCharm's pytest reporter: "tests/test_x.tavern.yaml:3 (/repo/tests/test_x.tavern.yaml::Test name)"
private val TEST_LOCATION = Regex("""^(\S.*?\.tavern\.ya?ml:(\d+)) \((.+?\.tavern\.ya?ml)::""")

// Printed by Tavern, with a line number that counts from 0
private val STAGE_LINE = Regex("""^Source test stage \((line (\d+))\):""")

// Proposed Tavern format, with a line number that counts from 1
private val STAGE_LOCATION = Regex("""^Source test stage \((.+\.ya?ml):(\d+)\):""")

class TavernConsoleFilterProvider : ConsoleFilterProvider {
  override fun getDefaultFilters(project: Project): Array<Filter> = arrayOf(TavernConsoleFilter(project))
}

internal class TavernConsoleFilter(private val project: Project) : Filter, DumbAware {
  // The stage line does not name its file, so remember the one above it
  private var currentFile: VirtualFile? = null

  override fun applyFilter(line: String, entireLength: Int): Filter.Result? {
    val lineStart = entireLength - line.length

    fun link(range: IntRange, file: VirtualFile?, zeroBasedLine: Int): Filter.Result? {
      if (file == null) return null
      val info = OpenFileHyperlinkInfo(project, file, zeroBasedLine)
      return Filter.Result(lineStart + range.first, lineStart + range.last + 1, info)
    }

    TEST_LOCATION.find(line)?.let {
      currentFile = findFile(it.groupValues[3])
      return link(it.groups[1]!!.range, currentFile, it.groupValues[2].toInt() - 1)
    }
    STAGE_LINE.find(line)?.let {
      return link(it.groups[1]!!.range, currentFile, it.groupValues[2].toInt())
    }
    STAGE_LOCATION.find(line)?.let {
      val range = it.groups[1]!!.range.first..it.groups[2]!!.range.last
      return link(range, findFile(it.groupValues[1]), it.groupValues[2].toInt() - 1)
    }
    return null
  }

  private fun findFile(path: String): VirtualFile? =
    LocalFileSystem.getInstance().findFileByPath(path)
      ?: project.basePath?.let { LocalFileSystem.getInstance().findFileByPath("$it/$path") }
}
