import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

val appSources = rootProject.layout.projectDirectory.dir("app/src/main/kotlin")
val appPackage = "io/github/danix29/irontier"

/** Files of the app without anything of Android in them. Compiling the originals keeps both apps equal. */
val reusedFromApp = tasks.register<Sync>("reusedFromApp") {
    from(appSources) {
        include(
            listOf(
                "data/backup/BackupCodec.kt",
                "data/backup/BackupDto.kt",
                "data/backup/Csv.kt",
                "data/serialization/*.kt",
                "presentation/body/BodyPaths.kt",
                "presentation/body/GemCut.kt",
                "presentation/body/GemLift.kt",
                "presentation/body/GemMaterial.kt",
                "presentation/components/Labels.kt",
                "presentation/gym/GymViewModel.kt",
                "presentation/marks/MarkForm.kt",
                "presentation/marks/MarksViewModel.kt",
                "presentation/motion/ChalkCloud.kt",
                "presentation/motion/RankUpScene.kt",
                "presentation/motion/RockMesh.kt",
                "presentation/nutrition/AddFoodViewModel.kt",
                "presentation/nutrition/FoodForm.kt",
                "presentation/nutrition/NutritionViewModel.kt",
                "presentation/nutrition/RecipesViewModel.kt",
                "presentation/profile/ProfileForm.kt",
                "presentation/profile/ProfileViewModel.kt",
                "presentation/routines/RoutineEditorViewModel.kt",
                "presentation/session/SessionViewModel.kt",
                "presentation/theme/Color.kt",
                "presentation/train/TrainViewModel.kt",
                "presentation/workout/WorkoutViewModel.kt",
            ).map { "$appPackage/$it" },
        )
    }
    into(layout.buildDirectory.dir("reused/kotlin"))
}

/** On the JVM the original formats, to compare them with those of the browser. */
val formatsFromApp = tasks.register<Sync>("formatsFromApp") {
    from(appSources) { include("$appPackage/presentation/components/Format.kt") }
    into(layout.buildDirectory.dir("reusedJvm/kotlin"))
}

/** The texts of the app as a Kotlin object with the shape of Android's R class. */
val generateStrings = tasks.register<GenerateStringsTask>("generateStrings") {
    strings = rootProject.layout.projectDirectory.file("app/src/main/res/values/strings.xml")
    output = layout.buildDirectory.dir("generated/strings")
}

kotlin {
    jvmToolchain(17)
    // The JVM target only exists to test the shared code and to compare its results with those of JavaScript.
    jvm()
    js {
        nodejs()
        useEsModules()
        binaries.executable()
    }
    sourceSets {
        val shared = listOf(layout.projectDirectory.dir("src/core/kotlin"), reusedFromApp, generateStrings)
        jvmMain {
            shared.forEach { kotlin.srcDir(it) }
            kotlin.srcDir(formatsFromApp)
            dependencies {
                implementation(project(":domain"))
            }
        }
        jsMain {
            shared.forEach { kotlin.srcDir(it) }
            kotlin.srcDir(rootProject.layout.projectDirectory.dir("domain/src/main/kotlin"))
            kotlin.srcDir("src/shim/kotlin")
            kotlin.srcDir("src/jsUi/kotlin")
        }
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies {
            implementation(project.dependencies.platform(libs.junit.bom))
            implementation(libs.junit.jupiter)
            implementation(libs.kotlinx.coroutines.test)
            runtimeOnly(libs.junit.platform.launcher)
        }
    }
}

// Node is only needed to bundle, and the one of the system is used for that: nothing is downloaded by Gradle.
extensions.configure<NodeJsEnvSpec> { download = false }

val npm = if (System.getProperty("os.name").startsWith("Windows")) listOf("cmd", "/c", "npm") else listOf("npm")

val npmInstall = tasks.register<Exec>("npmInstall") {
    commandLine(npm + listOf("ci", "--no-audit", "--no-fund"))
    inputs.files("package.json", "package-lock.json")
    // Enough to know that it ran: checking thousands of files on every build would take longer than installing them.
    outputs.file("node_modules/.package-lock.json")
}

/** The folder that the backend serves in /app. */
val bundle = tasks.register<Exec>("bundle") {
    dependsOn(npmInstall, "compileProductionExecutableKotlinJs")
    val public = rootProject.layout.projectDirectory.dir("backend/public")
    inputs.files("bundle.mjs", "package-lock.json")
    inputs.dir("static")
    inputs.files(public.asFileTree.matching { include("*.woff2", "*.png") })
    inputs.dir(layout.buildDirectory.dir("compileSync/js/main/productionExecutable/kotlin"))
    outputs.dir(public.dir("app"))
    commandLine("node", "bundle.mjs")
}

val engineReport = tasks.register<Exec>("engineReport") {
    val report = layout.buildDirectory.file("engine-report.txt")
    inputs.files(bundle)
    outputs.file(report)
    commandLine("node", rootProject.layout.projectDirectory.file("backend/public/app/irontier.js").asFile.path, report.get().asFile.path)
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
    inputs.files(engineReport)
    systemProperty("engineReport", layout.buildDirectory.file("engine-report.txt").get().asFile.path)
}

abstract class GenerateStringsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val strings: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val document = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(strings.get().asFile)
        fun elements(parent: org.w3c.dom.Node, tag: String) = (0 until parent.childNodes.length)
            .map { parent.childNodes.item(it) }.filterIsInstance<org.w3c.dom.Element>().filter { it.tagName == tag }
        fun literal(text: String): String {
            val plain = text.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")
            val unicode = Regex("\\\\u([0-9a-fA-F]{4})").replace(plain) { it.groupValues[1].toInt(16).toChar().toString() }
            return "\"" + unicode.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n") + "\""
        }
        val texts = elements(document.documentElement, "string").map { it.getAttribute("name") to literal(it.textContent) }
        val plurals = elements(document.documentElement, "plurals").map { plural ->
            val items = elements(plural, "item").associate { it.getAttribute("quantity") to literal(it.textContent) }
            plural.getAttribute("name") to items
        }
        val code = buildString {
            appendLine("package io.github.danix29.irontier\n\nobject R {\n    object string {")
            texts.forEachIndexed { index, (name, _) -> appendLine("        const val $name = $index") }
            appendLine("    }\n\n    object plurals {")
            plurals.forEachIndexed { index, (name, _) -> appendLine("        const val $name = $index") }
            appendLine("    }\n}\n\ninternal val TEXTS: Array<String> = arrayOf(")
            texts.forEach { (_, text) -> appendLine("    $text,") }
            appendLine(")\n\n/** One and many of each plural. */\ninternal val PLURALS: Array<Pair<String, String>> = arrayOf(")
            plurals.forEach { (_, items) -> appendLine("    ${items.getValue("one")} to ${items.getValue("other")},") }
            appendLine(")")
        }
        val file = output.get().asFile.resolve("Strings.kt")
        file.parentFile.mkdirs()
        file.writeText(code)
    }
}
