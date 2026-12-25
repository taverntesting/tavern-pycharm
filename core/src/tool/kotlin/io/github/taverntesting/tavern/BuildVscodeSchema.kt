package io.github.taverntesting.tavern

import java.io.File

// VS Code's YAML server removes the tag: "!anyint" becomes "", "!include x.yaml" becomes "x.yaml" and
// "!int '{x}'" becomes "{x}". A plain word must not match, or "status_code: abc" would be valid.
private const val TAGGED_VALUE = """^$|^\{.*\}$|^[\d.]+$|\.\w+$"""

/** Arguments: the output file, the core schema, then the schema of each backend. */
fun main(args: Array<String>) {
  val (output, core) = args
  val backends = args.drop(2).map { File(it).readText() }
  File(output).writeText(buildTavernSchema(File(core).readText(), backends, TAGGED_VALUE))
}
