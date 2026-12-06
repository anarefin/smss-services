package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** platform-compose#01, AC 6: OpenAPI 3.1 and JSON Schema lint run in the build of a package with a contracts folder. */
class ContractsLintTest {

    private val validOpenApi = """
        openapi: 3.1.0
        info: { title: Demo, version: 1.0.0 }
        paths:
          /things/{id}:
            get:
              parameters:
                - { name: id, in: path, required: true, schema: { type: string, format: uuid } }
              responses:
                "200":
                  description: ok
                  content:
                    application/json:
                      schema: { ${'$'}ref: "#/components/schemas/Thing" }
        components:
          schemas:
            Thing:
              type: object
              properties: { amount: { type: string, pattern: "^[0-9]+\\.[0-9]{2}$" } }
    """

    private val validSchema = """
        {
          "${'$'}schema": "https://json-schema.org/draft/2020-12/schema",
          "${'$'}id": "https://smss.local/contracts/demo-lib/thing.schema.json",
          "type": "object",
          "required": ["event_id"],
          "properties": { "event_id": { "type": "string", "format": "uuid" } }
        }
    """

    private fun lib(vararg contracts: Pair<String, String>) = Fixture().apply {
        module("libs/demo-lib", "plugins { id(\"smss.library\") }\nversion = \"1.0.0\"")
        contracts.forEach { (name, body) -> file("libs/demo-lib/contracts/$name", body) }
    }

    @Test
    fun PC01_contractsLintPassesValidOpenApi31AndJsonSchema() {
        val result = lib("openapi.yaml" to validOpenApi, "events/thing.schema.json" to validSchema)
            .build(":libs:demo-lib:build")
        assertTrue(result.output.contains(":libs:demo-lib:lintContracts"), "lint runs as part of build")
    }

    @Test
    fun PC01_contractsLintFailsBuildOnInvalidOpenApiDocument() {
        val broken = "openapi: 3.1.0\npaths:\n  /x:\n    get:\n      responses: { \"200\": { content: {} } }\n"
        val result = lib("openapi.yaml" to broken).fail(":libs:demo-lib:build")
        assertTrue(result.output.contains("openapi.yaml"), result.output.takeLast(2000))
        assertTrue(result.output.contains("Contract lint failed"), result.output.takeLast(2000))
    }

    @Test
    fun PC01_contractsLintRejectsOpenApiOtherThan31() {
        val v30 = "openapi: 3.0.3\ninfo: { title: Demo, version: 1.0.0 }\npaths: {}\n"
        val result = lib("openapi.yaml" to v30).fail(":libs:demo-lib:build")
        assertTrue(result.output.contains("OpenAPI 3.1"), result.output.takeLast(2000))
    }

    @Test
    fun PC01_contractsLintFailsBuildOnInvalidJsonSchema() {
        val bad = validSchema.replace("\"type\": \"object\"", "\"type\": \"invalidtype\"")
        val result = lib("events/thing.schema.json" to bad).fail(":libs:demo-lib:build")
        assertTrue(result.output.contains("thing.schema.json"), result.output.takeLast(2000))
    }

    @Test
    fun PC01_moduleWithoutContractsFolderHasNoLintWork() {
        val result = lib().build(":libs:demo-lib:build")
        assertTrue(!result.output.contains("Contract lint failed"))
    }

    @Test
    fun PC01_rootBuildLintsContractsOfNonJvmPackages() {
        val fx = Fixture().apply {
            file("build.gradle.kts", "plugins { id(\"smss.root\") }")
            file("apps/web-workspace/contracts/openapi.yaml", "openapi: 3.1.0\npaths: {}\n")
        }
        val result = fx.fail("build")
        assertTrue(result.output.contains("apps/web-workspace/contracts/openapi.yaml"), result.output.takeLast(2000))
    }
}
