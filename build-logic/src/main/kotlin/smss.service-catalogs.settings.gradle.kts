// Settings plugin (platform-compose, D-16 / D-17): every service that has copied
// gradle/templates/service.versions.toml to services/<name>/gradle/smss.versions.toml gets its own
// version catalog `smss<Name>` (services/aml -> smssAml), in which it pins smss-chassis / smss-loan-math.
dependencyResolutionManagement {
    versionCatalogs {
        settings.settingsDir.resolve("services").listFiles()?.sortedBy { it.name }?.forEach { dir ->
            val toml = dir.resolve("gradle/smss.versions.toml")
            if (toml.isFile) {
                val catalogName = "smss" + dir.name.split('-').joinToString("") { it.replaceFirstChar(Char::uppercase) }
                create(catalogName) { from(files(toml)) }
            }
        }
    }
}
