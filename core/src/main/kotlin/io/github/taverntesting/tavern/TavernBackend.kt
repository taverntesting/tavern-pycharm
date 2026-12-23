package io.github.taverntesting.tavern

import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.extensions.PluginAware
import com.intellij.openapi.extensions.PluginDescriptor
import com.intellij.openapi.extensions.RequiredElement
import com.intellij.util.xmlb.annotations.Attribute

/** A Tavern backend, such as HTTP. Its schema adds the request and response blocks to the core schema. */
class TavernBackend : PluginAware {
  /** Resource path of the backend's JSON schema, without a leading slash. */
  @Attribute("schema")
  @RequiredElement
  lateinit var schema: String

  private lateinit var plugin: PluginDescriptor

  override fun setPluginDescriptor(pluginDescriptor: PluginDescriptor) {
    plugin = pluginDescriptor
  }

  internal fun readSchema(): String = readResource(plugin.pluginClassLoader!!, schema)

  companion object {
    internal val EP_NAME = ExtensionPointName<TavernBackend>("io.github.taverntesting.tavern.backend")
  }
}

internal fun readResource(classLoader: ClassLoader, path: String): String =
  requireNotNull(classLoader.getResourceAsStream(path)) { "Missing Tavern schema: $path" }
    .use { it.readAllBytes().decodeToString() }
