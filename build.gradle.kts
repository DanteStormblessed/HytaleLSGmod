plugins {
// Uncomment if you are using IntelliJ.
//  idea
    java
    id("com.azuredoom.hytale-tools") version "1.+"
}


tasks.withType<Javadoc>().configureEach {
    (options as org.gradle.external.javadoc.StandardJavadocDocletOptions).addStringOption("Xdoclint:-missing", "-quiet")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

group = project.property("group").toString()

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(property("java_version").toString().toInt()))
}

hytaleTools {
    javaVersion = property("java_version").toString().toInt()
    hytaleVersion = property("hytale_version").toString()
    manifestServerVersion = property("manifestServerVersion").toString()
    manifestGroup = property("manifest_group").toString()
    modId = property("mod_id").toString()
    modDescription = property("mod_description").toString()
    modUrl = property("mod_url").toString()
    mainClass = property("main_class").toString()
    modCredits = property("mod_author").toString()
    manifestDependencies = property("manifest_dependencies").toString()
    manifestOptionalDependencies = property("manifest_opt_dependencies").toString()
    curseforgeId = property("curseforgeID").toString()
    disabledByDefault = property("disabled_by_default").toString().toBoolean()
    includesPack = property("includes_pack").toString().toBoolean()
    patchline = property("patchline").toString()
    injectServerJavadocsIntoSources = property("injectServerJavadocsIntoSources").toString().toBoolean()
    generateAssetsBinary = property("generateAssetsBinary").toString().toBoolean()
    hytaleHomeOverride = property("hytaleHomeOverride").toString()
}

repositories {
    mavenCentral()
}

// Genera docs/admin/hytale-mechanics.json desde LsgRewardCatalog (lo que registra /lsg sync).
// Correrla cada vez que cambie el catálogo y commitear el JSON.
tasks.register<JavaExec>("exportMechanics") {
    group = "lifesync"
    description = "Exporta las mecanicas del catalogo para registrarlas en la BD de LifeSync-Games."
    dependsOn("classes")
    classpath = sourceSets["main"].output
    mainClass.set("dev.hytalemodding.rewards.LsgMechanicsExport")
    args(layout.projectDirectory.file("docs/admin/hytale-mechanics.json").asFile.absolutePath)
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(project.property("java_version").toString().toInt()))
    })
}

// Datos locales de pruebas que no deben ir en el jar publicado (perfiles de jugadores, respaldos).
tasks.named<ProcessResources>("processResources") {
    exclude("profiles/**", "**/*.bak", "**/*~")
}

tasks.named<Jar>("jar") {
    archiveBaseName.set(project.property("mod_name").toString())
    archiveVersion.set(project.property("version").toString())
}



// Uncomment if you are using IntelliJ.
// idea {
//     module {
//         isDownloadSources = true
//         isDownloadJavadoc = true
//     }
// }
