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

fun setting(name: String): String = localProperties.getProperty(name)
    ?: providers.gradleProperty(name).orNull
    ?: error("Missing Gradle property $name")

// One switch per feature: true serves the feature from its simulated API (data/<feature>/mock).
// A typo (e.g. "ture") would otherwise silently turn the mock off.
fun mockSwitch(feature: String): String = setting("pokeledger.mock.$feature").also {
    require(it == "true" || it == "false") {
        "pokeledger.mock.$feature must be true or false (found $it)"
    }
}

fun quoted(value: String): String = "\"$value\""

// Service URL, checked at build time: Retrofit refuses a base URL without a trailing slash at run
// time, and the release network security config refuses cleartext traffic.
fun serviceUrl(name: String, httpsOnly: Boolean): String = setting(name).also {
    val schemes = if (httpsOnly) listOf("https://") else listOf("http://", "https://")
    require(schemes.any(it::startsWith)) {
        "$name must start with ${schemes.joinToString(" or ")} (found $it)"
    }
    require(it.endsWith("/")) { "$name must end with / (found $it)" }
    // URI leaves the host null when it is not a valid host name (e.g. with an underscore).
    requireNotNull(URI(it).host) { "$name has no valid host name (found $it)" }
}

// Hosts allowed over cleartext HTTP in debug. Keep in sync with
// app/src/debug/res/xml/network_security_config.xml, which enforces it at run time.
val debugCleartextHosts = setOf("10.0.2.2", "localhost", "127.0.0.1")

fun debugUrl(name: String) = serviceUrl(name, httpsOnly = false).also {
    val host = URI(it).host
    require(!it.startsWith("http://") || host in debugCleartextHosts) {
        "$name uses http:// toward $host, which Android refuses (only " +
            "${debugCleartextHosts.joinToString()} allowed). On a phone, run " +
            "`adb reverse tcp:<port> tcp:<port>` and use http://localhost:<port>/, or use https://."
    }
}

fun releaseUrl(name: String) = serviceUrl(name, httpsOnly = true)

val releaseUrls = listOf("pokeledger.release.authBaseUrl", "pokeledger.release.coreBaseUrl")
    .associateWith(::releaseUrl)

android {
    namespace = "ca.cstjean.pokeledger"
    compileSdk = 37

    defaultConfig {
        applicationId = "ca.cstjean.pokeledger"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // French only for now (values/), whatever the phone language. The English translations stay in
        // values-en/ and ship once the language choice task adds "en" back here.
        // Libraries' other translations are dropped too. On a phone that is not in French, library
        // texts (Compose and Material accessibility descriptions, for example) fall back to their
        // English defaults: they mix with the French app until the language choice task sets the
        // app locale.
        localeFilters += listOf("fr")
    }

    // Two deployments, as in the backend architecture: Auth (accounts, tokens) and Core (business).
    buildTypes {
        debug {
            buildConfigField("String", "AUTH_BASE_URL", quoted(debugUrl("pokeledger.authBaseUrl")))
            buildConfigField("String", "CORE_BASE_URL", quoted(debugUrl("pokeledger.coreBaseUrl")))
            buildConfigField("boolean", "MOCK_AUTH", mockSwitch("auth"))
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
        }
    }
    lint {
        abortOnError = true
        checkDependencies = true
    }
}

// No release APK or bundle may target the placeholder servers (reserved .invalid domain): set the
// real URLs first. Only the release packaging tasks depend on this check: assembleRelease,
// bundleRelease and `build` (which runs assemble) are blocked; lint, tests, `check`, the release
// compilation and every debug task are not. The CI pipeline only runs debug tasks.
val checkReleaseUrls = tasks.register("checkReleaseUrls") {
    val urls = releaseUrls
    inputs.properties(urls)
    doLast {
        urls.forEach { (name, url) ->
            check(!URI(url).host.orEmpty().endsWith(".invalid")) {
                "$name still points to the placeholder $url. Set the deployed server URL " +
                    "(gradle.properties or local.properties) before building a release."
            }
        }
    }
}
val releasePackagingTasks = setOf("packageRelease", "packageReleaseBundle")
tasks.matching { it.name in releasePackagingTasks }.configureEach { dependsOn(checkReleaseUrls) }

kover {
    reports {
        filters {
            excludes {
                classes(
                    "*.BuildConfig",
                    "*.ComposableSingletons*",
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
                minBound(90)
            }
        }
    }
}

ktlint {
    version.set(libs.versions.ktlint)
    android.set(true)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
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

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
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
