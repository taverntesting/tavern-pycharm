package io.github.taverntesting.tavern

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement
import com.intellij.psi.util.elementType
import com.intellij.util.execution.ParametersListUtil
import com.jetbrains.python.run.targetBasedConfiguration.PyRunTargetVariant
import com.jetbrains.python.testing.ConfigurationTarget
import com.jetbrains.python.testing.PyTestConfiguration
import com.jetbrains.python.testing.PythonTestConfigurationType
import org.jetbrains.yaml.YAMLTokenTypes
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLKeyValue

private class TavernTarget(val target: ConfigurationTarget, val additionalArguments: String, val testName: String?)

/** Runs Tavern tests with PyCharm's own pytest configuration, whose producer only accepts Python files. */
class TavernRunConfigurationProducer :
  LazyRunConfigurationProducer<PyTestConfiguration>(),
  DumbAware {
  override fun getConfigurationFactory(): ConfigurationFactory = PythonTestConfigurationType.getInstance().pyTestFactory

  override fun setupConfigurationFromContext(
    configuration: PyTestConfiguration,
    context: ConfigurationContext,
    sourceElement: Ref<PsiElement>,
  ): Boolean {
    val element = context.psiLocation ?: return false
    val module = context.module ?: return false
    val target = findTarget(element) ?: return false

    configuration.module = module
    configuration.isUseModuleSdk = true
    target.target.copyTo(configuration.target)
    configuration.additionalArguments = target.additionalArguments
    // Tavern opens global config and upload files relative to the working directory
    if (configuration.workingDirectory.isNullOrEmpty()) {
      val file = element.containingFile.originalFile.virtualFile
      configuration.workingDirectory =
        (ProjectFileIndex.getInstance(element.project).getContentRootForFile(file) ?: file.parent).path
    }
    // The generated name of a CUSTOM target is only "pytest"
    if (target.testName == null) {
      configuration.setGeneratedName()
    } else {
      configuration.name = "pytest for ${target.testName}"
    }
    return true
  }

  override fun isConfigurationFromContext(configuration: PyTestConfiguration, context: ConfigurationContext): Boolean {
    val target = context.psiLocation?.let(::findTarget) ?: return false
    return configuration.target == target.target && configuration.additionalArguments == target.additionalArguments
  }

  private fun findTarget(element: PsiElement): TavernTarget? {
    val file = element.containingFile?.takeIf { it.isTavernFile } ?: return null
    val path = file.originalFile.virtualFile?.path ?: return null
    // pytest splits its arguments on "::", so it cannot select a test with that in its name
    val testName = tavernTestName(element)?.takeIf { "::" !in it }
      ?: return TavernTarget(ConfigurationTarget(path, PyRunTargetVariant.PATH), "", null)
    return TavernTarget(
      ConfigurationTarget("", PyRunTargetVariant.CUSTOM),
      ParametersListUtil.join("$path::$testName"),
      testName,
    )
  }
}

class TavernRunLineMarkerContributor :
  RunLineMarkerContributor(),
  DumbAware {
  override fun getInfo(element: PsiElement): Info? {
    if (element.elementType != YAMLTokenTypes.SCALAR_KEY) return null
    val keyValue = element.parent as? YAMLKeyValue ?: return null
    if (keyValue.keyText != "test_name" || keyValue.parent.parent !is YAMLDocument) return null
    if (!element.containingFile.isTavernFile || tavernTestName(element) == null) return null
    return withExecutorActions(AllIcons.RunConfigurations.TestState.Run)
  }
}
