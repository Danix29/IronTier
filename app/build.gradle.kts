import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

/** Local development only, for example a `wrangler dev`. Release builds ignore it. */
val localApiUrl: String? = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
    ?.let { text -> Properties().apply { load(text.reader()) }.getProperty("irontier.apiUrl") }

android {
    namespace = "io.github.danix29.irontier"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.danix29.irontier"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.2.0"
        buildConfigField("String", "API_URL", "\"https://irontier-api.dani-del-nogal.workers.dev\"")
    }

    buildTypes {
        debug {
            // Lives next to the signed release: another package, so other data, keys and file authorities.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            localApiUrl?.let { buildConfigField("String", "API_URL", "\"$it\"") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // Post-quantum parameter tables of Bouncy Castle: only its Ed25519 is used.
        resources.excludes += listOf("org/bouncycastle/**", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.useJUnitPlatform()
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.bundles.okhttp)
    implementation(libs.bouncycastle)
    implementation(libs.zxing.core)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.bundles.room)
    ksp(libs.room.compiler)

    implementation(libs.bundles.camerax)
    implementation(libs.play.services.location)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Hilt 2.61 bundles a metadata reader capped at Kotlin 2.4. Drop once Hilt supports 2.5.
    ksp(libs.kotlin.metadata.jvm)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(testFixtures(project(":domain")))
    testRuntimeOnly(libs.junit.platform.launcher)

    // Robolectric only runs on JUnit 4, so integration tests go through the vintage engine.
    testImplementation(libs.junit4)
    testRuntimeOnly(libs.junit.vintage.engine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.hilt.android.testing)
    testImplementation(libs.okhttp.mockwebserver)
    kspTest(libs.hilt.compiler)
    kspTest(libs.kotlin.metadata.jvm)
}

/**
 * The only network permissions allowed are the ones the online mode needs. Anything that could track the user, run in
 * the background or poll the server breaks the build, whether the app declares it or a library brings it.
 */
abstract class VerifyNetworkHygieneTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    /** Everything that ends up in the APK, as group:name. */
    @get:Input
    abstract val modules: SetProperty<String>

    @get:Input
    abstract val forbiddenPermissions: SetProperty<String>

    @get:Input
    abstract val forbiddenModules: ListProperty<String>

    @TaskAction
    fun verify() {
        val manifest = mergedManifest.get().asFile.readText()
        // Also matches uses-permission-sdk-23.
        val permissions = Regex("""<uses-permission[^>]*android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toSet()
        val patterns = forbiddenModules.get().map(::Regex)
        val violations = permissions.intersect(forbiddenPermissions.get()).map { "permission $it" } +
            modules.get().filter { module -> patterns.any { it.containsMatchIn(module) } }.map { "dependency $it" }
        if (violations.isNotEmpty()) throw GradleException("Network hygiene violated: ${violations.joinToString()}")
        logger.lifecycle("Network hygiene verified: ${modules.get().size} dependencies, permissions $permissions")
    }
}

val verifyNetworkHygiene = tasks.register("verifyNetworkHygiene") {
    group = "verification"
    description = "Checks network permissions and forbidden SDKs in every variant."
}

androidComponents {
    onVariants { variant ->
        val variantName = variant.name.replaceFirstChar(Char::uppercase)
        val verifyVariant = tasks.register<VerifyNetworkHygieneTask>("verifyNetworkHygiene$variantName") {
            group = "verification"
            description = "Checks network permissions and forbidden SDKs in the ${variant.name} variant."
            mergedManifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
            modules = variant.runtimeConfiguration.incoming.resolutionResult.rootComponent.map { root ->
                val seen = mutableSetOf<ResolvedComponentResult>()
                val pending = ArrayDeque(listOf(root))
                while (pending.isNotEmpty()) {
                    val component = pending.removeFirst()
                    if (seen.add(component)) {
                        pending += component.dependencies.filterIsInstance<ResolvedDependencyResult>().map { it.selected }
                    }
                }
                seen.mapNotNull { it.moduleVersion }.map { "${it.group}:${it.name}" }.toSet()
            }
            forbiddenPermissions = setOf(
                "android.permission.ACCESS_BACKGROUND_LOCATION",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
                "android.permission.FOREGROUND_SERVICE_LOCATION",
                "android.permission.CHANGE_NETWORK_STATE",
                "android.permission.ACCESS_WIFI_STATE",
                "android.permission.CHANGE_WIFI_STATE",
                "com.google.android.c2dm.permission.RECEIVE",
                "com.google.android.gms.permission.AD_ID",
            )
            forbiddenModules = listOf(
                "firebase",
                "crashlytics",
                "analytics",
                "telemetry",
                "app-measurement|play-services-measurement|play-services-ads",
                "datatransport",
                "^com\\.google\\.mlkit:",
                "^com\\.facebook\\.android:",
                "^io\\.sentry:|bugsnag|amplitude|mixpanel|appsflyer|^com\\.adjust|onesignal|applovin|segment",
                "^androidx\\.work:",
            )
        }
        verifyNetworkHygiene.configure { dependsOn(verifyVariant) }
        tasks.named { it == "assemble$variantName" }.configureEach { dependsOn(verifyVariant) }
    }
}
