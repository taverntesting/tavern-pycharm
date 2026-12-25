package io.github.taverntesting.tavern

import com.intellij.json.JsonFileType
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import com.jetbrains.jsonSchema.extension.JsonSchemaFileProvider
import com.jetbrains.jsonSchema.extension.JsonSchemaProviderFactory
import com.jetbrains.jsonSchema.extension.SchemaType
import com.jetbrains.jsonSchema.impl.JsonSchemaVersion

class TavernSchemaProviderFactory :
  JsonSchemaProviderFactory,
  DumbAware {
  override fun getProviders(project: Project): List<JsonSchemaFileProvider> = listOf(TavernSchemaProvider())
}

private class TavernSchemaProvider : JsonSchemaFileProvider {
  // TODO: read the schema from the project's installed Tavern. The bundled copy reports keys from newer
  //  versions as errors and accepts keys that older versions lack. See "Supported Tavern version" in README.md.
  // shortcut: built once per project, rebuild on extension point changes if backends must load without a restart
  private val schema by lazy {
    val core = readResource(TavernBackend::class.java.classLoader, "tavern/core.schema.json")
    val backends = TavernBackend.EP_NAME.extensionList.map { it.readSchema() }
    LightVirtualFile("tavern.schema.json", JsonFileType.INSTANCE, buildTavernSchema(core, backends))
  }

  override fun isAvailable(file: VirtualFile): Boolean = isTavernFileName(file.name)
  override fun getName(): String = "Tavern"
  override fun getSchemaFile(): VirtualFile = schema
  override fun getSchemaType(): SchemaType = SchemaType.embeddedSchema
  override fun getSchemaVersion(): JsonSchemaVersion = JsonSchemaVersion.SCHEMA_7
}
