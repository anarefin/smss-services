package com.smss.buildlogic

import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.tasks.TaskProvider

/**
 * Registers `lintContracts` over the JSON/YAML files in each of [dirs] (a package's `<pkg-dir>/contracts/`
 * folder) and wires it into `check`. Problems are reported with repository-relative paths.
 * With no such files the task is skipped (NO-SOURCE), so modules without contracts pay nothing.
 */
fun Project.registerContractsLint(vararg dirs: Directory): TaskProvider<ContractsLintTask> {
    val lint = tasks.register("lintContracts", ContractsLintTask::class.java) {
        group = "verification"
        description = "Lints OpenAPI 3.1 and JSON Schema contracts in " +
            dirs.joinToString { it.asFile.relativeTo(rootDir).invariantSeparatorsPath } + "."
        baseDir.set(rootDir)
        dirs.forEach { dir ->
            contracts.from(
                fileTree(dir) {
                    include("**/*.json", "**/*.yaml", "**/*.yml")
                },
            )
        }
        report.set(layout.buildDirectory.file("reports/contracts-lint/report.txt"))
    }
    tasks.named("check") { dependsOn(lint) }
    return lint
}
