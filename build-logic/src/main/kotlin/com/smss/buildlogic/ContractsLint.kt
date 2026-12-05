package com.smss.buildlogic

import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.tasks.TaskProvider

/**
 * Registers `lintContracts` over the JSON/YAML files in [dir] and wires it into `check`.
 * With no such files the task is skipped (NO-SOURCE), so modules without contracts pay nothing.
 */
fun Project.registerContractsLint(dir: Directory): TaskProvider<ContractsLintTask> {
    val lint = tasks.register("lintContracts", ContractsLintTask::class.java) {
        group = "verification"
        description = "Lints OpenAPI 3.1 and JSON Schema contracts in ${dir.asFile.relativeTo(rootDir).invariantSeparatorsPath}."
        baseDir.set(dir.asFile.parentFile)
        contracts.from(
            fileTree(dir) {
                include("**/*.json", "**/*.yaml", "**/*.yml")
            },
        )
        report.set(layout.buildDirectory.file("reports/contracts-lint/report.txt"))
    }
    tasks.named("check") { dependsOn(lint) }
    return lint
}
