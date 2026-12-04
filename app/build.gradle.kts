import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kover)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

// Developer settings: local.properties (not versioned) overrides gradle.properties.
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use(::load)
    }

fun optionalSetting(name: String): String? =
    localProperties.getProperty(name) ?: providers.gradleProperty(name).orNull

fun setting(name: String): String = optionalSetting(name) ?: error("Missing Gradle property $name")

// One switch per feature: true serves the feature from its simulated API (data/<feature>/mock).
// A typo (e.g. "ture") would otherwise silently turn the mock off.
fun mockSwitch(feature: String): String = (
    if (optionalSetting("pokeledger.testMocks") == "true") {
        "true"
    } else {
        setting("pokeledger.mock.$feature")
    }
    ).also {
    require(it == "true" || it == "false") {
        "pokeledger.mock.$feature must be true or false (found $it)"
    }
}

fun quoted(value: String): String = "\"$value\""

val valuationScenario = (optionalSetting("pokeledger.mock.valuationScenario") ?: "success").also {
    require(
        it in
            setOf(
                "success",
                "empty",
                "unknown",
                "source-unavailable",
                "offline",
                "servererror",
                "refused",
                "toomany"
            )
    ) {
        "Invalid pokeledger.mock.valuationScenario: $it"
    }
}

// Host of a service URL; a forbidden character (a space, for example) gets a readable error.
fun hostOf(name: String, url: String): String? = try {
    URI(url).host
} catch (e: java.net.URISyntaxException) {
    throw IllegalArgumentException("$name is not a valid URL (found $url): ${e.reason}", e)
}

// Service URL, checked at build time: Retrofit refuses a base URL without a trailing slash at run
// time, and the release network security config refuses cleartext traffic.
fun checkServiceUrl(name: String, url: String, httpsOnly: Boolean) {
    val schemes = if (httpsOnly) listOf("https://") else listOf("http://", "https://")
    require(schemes.any(url::startsWith)) {
        "$name must start with ${schemes.joinToString(" or ")} (found $url)"
    }
    require(url.endsWith("/")) { "$name must end with / (found $url)" }
    // URI leaves the host null when it is not a valid host name (e.g. with an underscore).
    requireNotNull(hostOf(name, url)) { "$name has no valid host name (found $url)" }
}

fun serviceUrl(name: String, httpsOnly: Boolean): String =
    setting(name).also { checkServiceUrl(name, it, httpsOnly) }

// Hosts allowed over cleartext HTTP in debug. Keep in sync with
// app/src/debug/res/xml/network_security_config.xml, which enforces it at run time.
val debugCleartextHosts = setOf("10.0.2.2", "localhost", "127.0.0.1")

fun debugUrl(name: String) = serviceUrl(name, httpsOnly = false).also {
    val host = hostOf(name, it)
    require(!it.startsWith("http://") || host in debugCleartextHosts) {
        "$name uses http:// toward $host, which Android refuses (only " +
            "${debugCleartextHosts.joinToString()} allowed). On a phone, run " +
            "`adb reverse tcp:<port> tcp:<port>` and use http://localhost:<port>/, or use https://."
    }
}

// Release URLs are read as they are and only checked by checkReleaseUrls, so a typo in one of them
// does not break the Gradle sync nor the debug builds.
val releaseUrls = listOf("pokeledger.release.authBaseUrl", "pokeledger.release.coreBaseUrl")
    .associateWith { optionalSetting(it).orEmpty() }

// No release APK or bundle may target the placeholder servers (reserved .invalid domain).
fun releaseUrlProblem(name: String, url: String): String? = runCatching {
    require(url.isNotEmpty()) { "Missing Gradle property $name" }
    checkServiceUrl(name, url, httpsOnly = true)
    check(!hostOf(name, url).orEmpty().endsWith(".invalid")) {
        "$name still points to the placeholder $url. Set the deployed server URL " +
            "(gradle.properties or local.properties) before building a release."
    }
}.exceptionOrNull()?.message

val releaseUrlProblems = releaseUrls.mapNotNull { (name, url) -> releaseUrlProblem(name, url) }

// Release signing (P2A26E1-221): the keystore and its passwords never enter the repository. Each value
// comes from local.properties (not versioned) or from an environment variable (CI, for example).
val releaseSigningSources = mapOf(
    "pokeledger.release.storeFile" to "POKELEDGER_RELEASE_STORE_FILE",
    "pokeledger.release.storePassword" to "POKELEDGER_RELEASE_STORE_PASSWORD",
    "pokeledger.release.keyAlias" to "POKELEDGER_RELEASE_KEY_ALIAS",
    "pokeledger.release.keyPassword" to "POKELEDGER_RELEASE_KEY_PASSWORD"
)
val releaseSigning = releaseSigningSources.mapValues { (name, env) ->
    localProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() }
}

// A relative keystore path is read from the root of the repository.
val releaseStoreFile =
    releaseSigning.getValue("pokeledger.release.storeFile")?.let(rootProject::file)

// Only names are reported, never a value.
val missingSigning = releaseSigningSources.filterKeys {
    releaseSigning[it] == null
}.map { (name, env) ->
    "Missing $name (local.properties) or $env to sign the release"
}
val missingStoreFile = releaseStoreFile?.takeUnless { it.isFile }?.let {
    "pokeledger.release.storeFile is not a file"
}
val releaseSigningProblems = missingSigning + listOfNotNull(missingStoreFile)

android {
    namespace = "ca.cstjean.pokeledger"
    compileSdk = 37

    defaultConfig {
        applicationId = "ca.cstjean.pokeledger"
        minSdk = 31
        targetSdk = 37
        versionCode = 5
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // French (values/, the default) and English (values-en/), A4 of the plan: the language follows the
        // phone, or the choice made in Plus › Langue (res/xml/locales_config.xml). The other
        // translations of the libraries are dropped.
        localeFilters += listOf("fr", "en")
    }

    signingConfigs {
        if (releaseSigningProblems.isEmpty()) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseSigning.getValue("pokeledger.release.storePassword")
                keyAlias = releaseSigning.getValue("pokeledger.release.keyAlias")
                keyPassword = releaseSigning.getValue("pokeledger.release.keyPassword")
            }
        }
    }

    // Two deployments, as in the backend architecture: Auth (accounts, tokens) and Core (business).
    buildTypes {
        debug {
            buildConfigField("String", "AUTH_BASE_URL", quoted(debugUrl("pokeledger.authBaseUrl")))
            buildConfigField("String", "CORE_BASE_URL", quoted(debugUrl("pokeledger.coreBaseUrl")))
            buildConfigField("boolean", "MOCK_AUTH", mockSwitch("auth"))
            buildConfigField("boolean", "MOCK_RECOVERY", mockSwitch("recovery"))
            buildConfigField("boolean", "MOCK_PHOTOS", mockSwitch("photos"))
            buildConfigField("boolean", "MOCK_SCAN", mockSwitch("scan"))
            buildConfigField("boolean", "MOCK_EXPORT", mockSwitch("export"))
            buildConfigField("boolean", "MOCK_PROFILE", mockSwitch("profile"))
            buildConfigField("boolean", "MOCK_TRADES", mockSwitch("trades"))
            buildConfigField("boolean", "MOCK_IMPORT", mockSwitch("import"))
            buildConfigField("boolean", "MOCK_CATALOG", mockSwitch("catalog"))
            buildConfigField("boolean", "MOCK_INVENTORY", mockSwitch("inventory"))
            buildConfigField("boolean", "MOCK_GOALS", mockSwitch("goals"))
            buildConfigField("boolean", "MOCK_BINDERS", mockSwitch("binders"))
            buildConfigField("boolean", "MOCK_HISTORY", mockSwitch("history"))
            buildConfigField("boolean", "MOCK_VALUATION", mockSwitch("valuation"))
            buildConfigField("String", "VALUATION_SCENARIO", quoted(valuationScenario))
        }
        release {
            // A release build always talks to the real services, over HTTPS.
            buildConfigField(
                "String",
                "AUTH_BASE_URL",
                quoted(releaseUrls.getValue("pokeledger.release.authBaseUrl"))
            )
            buildConfigField(
                "String",
                "CORE_BASE_URL",
                quoted(releaseUrls.getValue("pokeledger.release.coreBaseUrl"))
            )
            buildConfigField("boolean", "MOCK_AUTH", "false")
            buildConfigField("boolean", "MOCK_RECOVERY", "false")
            buildConfigField("boolean", "MOCK_PHOTOS", "false")
            buildConfigField("boolean", "MOCK_SCAN", "false")
            buildConfigField("boolean", "MOCK_EXPORT", "false")
            buildConfigField("boolean", "MOCK_PROFILE", "false")
            buildConfigField("boolean", "MOCK_TRADES", "false")
            buildConfigField("boolean", "MOCK_IMPORT", "false")
            buildConfigField("boolean", "MOCK_CATALOG", "false")
            buildConfigField("boolean", "MOCK_INVENTORY", "false")
            buildConfigField("boolean", "MOCK_GOALS", "false")
            buildConfigField("boolean", "MOCK_BINDERS", "false")
            buildConfigField("boolean", "MOCK_HISTORY", "false")
            buildConfigField("boolean", "MOCK_VALUATION", "false")
            buildConfigField("String", "VALUATION_SCENARIO", quoted("success"))
            // Null without the signing settings: checkReleaseSigning then stops the packaging.
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Robolectric needs the merged resources to run Compose tests on the JVM.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric reads JDK internals that Java 17+ no longer exports by default.
            it.jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
            // Robolectric keeps one simulated app per test: a bounded heap and a fresh JVM every
            // 50 test classes keep the CI container (see bitbucket-pipelines.yml) within its memory.
            it.maxHeapSize = "1g"
            it.maxParallelForks = 2
            it.setForkEvery(50)
        }
    }
    lint {
        abortOnError = true
        checkDependencies = true
    }
}

// Release URLs must be valid HTTPS URLs of the deployed servers. Only the release packaging tasks
// depend on this check: assembleRelease, bundleRelease and `build` (which runs assemble) are
// blocked; the Gradle sync, lint, tests, `check`, the release compilation and every debug task are
// not. The CI pipeline only runs debug tasks.
val checkReleaseUrls = tasks.register("checkReleaseUrls") {
    // The problems are found at configuration time and only reported here, so the task captures
    // plain strings (configuration cache).
    val problems = releaseUrlProblems
    inputs.property("problems", problems)
    doLast {
        check(problems.isEmpty()) { problems.joinToString("\n") }
    }
}
// A release APK or bundle is always signed (P2A26E1-221); same tasks as checkReleaseUrls.
val checkReleaseSigning = tasks.register("checkReleaseSigning") {
    val problems = releaseSigningProblems
    inputs.property("problems", problems)
    doLast {
        check(problems.isEmpty()) { problems.joinToString("\n") }
    }
}
val releasePackagingTasks = setOf("packageRelease", "packageReleaseBundle", "signReleaseBundle")
tasks.matching { it.name in releasePackagingTasks }.configureEach {
    dependsOn(checkReleaseUrls, checkReleaseSigning)
}

kover {
    currentProject {
        createVariant("recovery") {
            add("debug")
        }
    }
    reports {
        filters {
            excludes {
                classes(
                    "*.BuildConfig",
                    "*.ComposableSingletons*",
                    // Needs the Android Keystore, absent from the JVM: checked by androidTest.
                    "*.AndroidKeystoreKey",
                    // Need a camera, CameraX and ML Kit, absent from the JVM: checked on a real phone
                    // (docs/prototypes/ocr-prototype.md) and by the scan screen tests, which use a stand-in.
                    "*.CameraScanner",
                    "*.CameraScannerKt",
                    "*.ScanRouteKt",
                    // Open the camera application and the photo picker of the system: checked on a real
                    // phone (P2A26E1-147); the photo flow itself is tested through CardPhotoViewModel.
                    "*.PhotoPickersKt",
                    "*.PhotoPickersKt\$*",
                    // Code generated by Hilt and Dagger.
                    "*_Factory",
                    "*_Factory\$*",
                    "*Module_*Factory",
                    "*Module_*Factory\$*",
                    "*_MembersInjector",
                    "*_HiltModules*",
                    "*_GeneratedInjector",
                    "*_ComponentTreeDeps",
                    "*_HiltComponents*",
                    "Hilt_*",
                    "*.Hilt_*",
                    "hilt_aggregated_deps.*",
                    "dagger.hilt.internal.*"
                )
                annotatedBy("androidx.compose.ui.tooling.preview.Preview")
            }
        }
        verify {
            rule("Line coverage") {
                minBound(95)
            }
        }
        variant("recovery") {
            filtersAppend {
                includes {
                    classes(
                        "*.ForgotPassword*",
                        "*.Recovery*",
                        "*.PasswordReset*",
                        "*.PasswordRecovery*",
                        "*.MockPasswordRecovery*",
                        "*.StoredRecovery*",
                        "*.AuthModule"
                    )
                }
            }
            verify {
                rule("Password recovery line coverage") {
                    groupBy = kotlinx.kover.gradle.plugin.dsl.GroupingEntityType.CLASS
                    minBound(100)
                }
            }
            log {
                groupBy = kotlinx.kover.gradle.plugin.dsl.GroupingEntityType.CLASS
            }
        }
    }
}

tasks.matching { it.name == "koverVerifyDebug" }.configureEach {
    dependsOn("koverVerifyRecovery")
}

ktlint {
    version.set(libs.versions.ktlint)
    android.set(true)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "21"
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
