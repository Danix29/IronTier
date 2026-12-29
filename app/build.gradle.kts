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

/** Public half of the key that signs what is published, created by scripts/release.ps1. Without it no update is accepted. */
val releaseKey: String = providers.fileContents(layout.projectDirectory.file("release-key.pub.pem")).asText.orNull.orEmpty()
    .lineSequence().filterNot { it.startsWith("-----") }.joinToString("") { it.trim() }

android {
    namespace = "io.github.danix29.irontier"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.danix29.irontier"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "0.4.0"
        buildConfigField("String", "API_URL", "\"https://irontier-api.dani-del-nogal.workers.dev\"")
        buildConfigField("String", "RELEASE_KEY", "\"$releaseKey\"")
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
        // Tables and texts of the parts of Bouncy Castle that are not used. Ed25519 and ML-DSA have theirs in the code.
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
 * Everything the APK may ask for or run without being on screen is listed here. Anything else breaks the build, whether
 * the app declares it or a library brings it.
 */
abstract class VerifyNetworkHygieneTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    /** Everything that ends up in the APK, as group:name. */
    @get:Input
    abstract val modules: SetProperty<String>

    @get:Input
    abstract val allowedPermissions: SetProperty<String>

    /** Services, receivers and providers: what Android can start by itself. */
    @get:Input
    abstract val allowedComponents: SetProperty<String>

    @get:Input
    abstract val forbiddenModules: ListProperty<String>

    @TaskAction
    fun verify() {
        val manifest = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(mergedManifest.get().asFile)
        fun names(vararg tags: String) = tags.flatMap { tag ->
            val elements = manifest.getElementsByTagName(tag)
            (0 until elements.length).map { (elements.item(it) as org.w3c.dom.Element).getAttribute("android:name") }
        }.toSet()

        val permissions = names("uses-permission", "uses-permission-sdk-23")
        val patterns = forbiddenModules.get().map(::Regex)
        val violations = (permissions - allowedPermissions.get()).map { "permission $it" } +
            (names("service", "receiver", "provider") - allowedComponents.get()).map { "component $it" } +
            modules.get().filter { module -> patterns.any { it.containsMatchIn(module) } }.map { "dependency $it" }
        if (violations.isNotEmpty()) throw GradleException("Network hygiene violated: ${violations.joinToString()}")
        logger.lifecycle("Network hygiene verified: ${modules.get().size} dependencies, permissions $permissions")
    }
}

val verifyNetworkHygiene = tasks.register("verifyNetworkHygiene") {
    group = "verification"
    description = "Checks permissions, components and forbidden SDKs in every variant."
}

androidComponents {
    onVariants { variant ->
        val variantName = variant.name.replaceFirstChar(Char::uppercase)
        val verifyVariant = tasks.register<VerifyNetworkHygieneTask>("verifyNetworkHygiene$variantName") {
            group = "verification"
            description = "Checks permissions, components and forbidden SDKs in the ${variant.name} variant."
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
            allowedPermissions = listOf(
                "INTERNET", "CAMERA", "ACCESS_COARSE_LOCATION", "ACCESS_FINE_LOCATION", "SCHEDULE_EXACT_ALARM", "POST_NOTIFICATIONS",
                "VIBRATE", "REQUEST_INSTALL_PACKAGES", "UPDATE_PACKAGES_WITHOUT_USER_ACTION",
            ).map { "android.permission.$it" }
            // Added by androidx.core to keep receivers registered at run time private.
            allowedPermissions.add(variant.applicationId.map { "$it.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" })
            allowedComponents = setOf(
                "io.github.danix29.irontier.data.device.RestAlarmReceiver",
                "io.github.danix29.irontier.data.update.InstallResultReceiver",
                // Of libraries. None of them does anything by itself.
                "androidx.startup.InitializationProvider",
                "androidx.profileinstaller.ProfileInstallReceiver",
                "androidx.camera.core.impl.MetadataHolderService",
                "androidx.room.MultiInstanceInvalidationService",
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
