package com.smss.buildlogic

import com.networknt.schema.InputFormat
import com.networknt.schema.SchemaLocation
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import com.networknt.schema.resource.ClasspathResourceLoader
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SkipWhenEmpty
import org.gradle.api.tasks.TaskAction
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.dataformat.yaml.YAMLMapper
import java.io.File

/**
 * Lints a package's published contracts (D-15):
 *  - a document with a top-level `openapi` key must be OpenAPI 3.1.x and valid against the
 *    official OAS 3.1 meta-schema (bundled in build-logic, no network);
 *  - a document with a top-level `$schema` key (or named `*.schema.json`) must be a valid
 *    JSON Schema for its dialect (2020-12 by default);
 *  - any other JSON/YAML file (for example golden-vector bundles) must at least parse.
 */
@CacheableTask
abstract class ContractsLintTask : DefaultTask() {

    @get:InputFiles
    @get:SkipWhenEmpty
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val contracts: ConfigurableFileCollection

    /** Used only to print paths relative to the contracts root. */
    @get:Internal
    abstract val baseDir: DirectoryProperty

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun lint() {
        val base = baseDir.get().asFile
        val problems = mutableListOf<String>()
        val files = contracts.files.sortedBy { it.path }
        withOwnClassLoader {
            files.forEach { f -> lintFile(f).forEach { problems += "${f.relativeTo(base).invariantSeparatorsPath}: $it" } }
        }
        val out = report.get().asFile
        out.parentFile.mkdirs()
        out.writeText(if (problems.isEmpty()) "OK ${files.size} file(s)\n" else problems.joinToString("\n", postfix = "\n"))
        if (problems.isNotEmpty()) {
            throw GradleException("Contract lint failed (${problems.size} problem(s)):\n" + problems.joinToString("\n") { "  - $it" })
        }
    }

    private fun lintFile(f: File): List<String> {
        val node: JsonNode = try {
            if (f.extension == "json") ObjectMapper().readTree(f) else YAMLMapper().readTree(f)
        } catch (e: Exception) {
            return listOf("cannot parse: ${e.message?.lineSequence()?.firstOrNull()}")
        }
        if (!node.isObject) return emptyList()
        return when {
            node.has("openapi") -> lintOpenApi(node)
            node.has("\$schema") || f.name.endsWith(".schema.json") -> lintJsonSchema(node)
            else -> emptyList()
        }
    }

    private fun lintOpenApi(node: JsonNode): List<String> {
        val version = node.get("openapi").asString()
        if (!version.startsWith("3.1.")) return listOf("must be OpenAPI 3.1.x, found '$version'")
        return openApiSchema.validate(node).map { "${it.instanceLocation} ${it.message}" }
    }

    private fun lintJsonSchema(node: JsonNode): List<String> {
        val dialect = node.get("\$schema")?.asString() ?: DEFAULT_DIALECT
        val meta = jsonSchemaRegistry.getSchema(SchemaLocation.of(dialect))
        return meta.validate(node).map { "${it.instanceLocation} ${it.message}" }
    }

    private inline fun <T> withOwnClassLoader(block: () -> T): T {
        val thread = Thread.currentThread()
        val previous = thread.contextClassLoader
        thread.contextClassLoader = ContractsLintTask::class.java.classLoader
        try { return block() } finally { thread.contextClassLoader = previous }
    }

    private companion object {
        const val DEFAULT_DIALECT = "https://json-schema.org/draft/2020-12/schema"
        val loader = ClasspathResourceLoader { ContractsLintTask::class.java.classLoader }

        val openApiSchema by lazy {
            SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12) { b ->
                b.schemaLoader { l ->
                    l.fetchRemoteResources(false)
                    l.resourceLoaders { it.add(loader) }
                    l.schemaIdResolvers { it.mapPrefix("https://spec.openapis.org/oas/3.1", "classpath:oas/3.1") }
                }
            }.getSchema(SchemaLocation.of("https://spec.openapis.org/oas/3.1/schema-base/2022-10-07"))
        }

        val jsonSchemaRegistry by lazy {
            SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12) { b ->
                b.schemaLoader { l ->
                    l.fetchRemoteResources(false)
                    l.resourceLoaders { it.add(loader) }
                }
            }
        }
    }
}
