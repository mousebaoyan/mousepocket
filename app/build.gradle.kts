plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "cn.mousebaoyan.mousepocket"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "cn.mousebaoyan.mousepocket"
        minSdk = 29
        targetSdk = 37
        versionCode = 11
        versionName = "0.5.0"
        androidResources { localeFilters += "zh-rCN" }
    }

    signingConfigs {
        // The key and its password stay outside the repository; without them release builds are unsigned.
        System.getenv("MOUSEPOCKET_KEYSTORE")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("MOUSEPOCKET_KEYSTORE_PASSWORD")
                keyAlias = "mousepocket"
                keyPassword = System.getenv("MOUSEPOCKET_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            local()
        }
        release {
            origins("https://bbs.mousebaoyan.cn", "https://ddl.mousebaoyan.cn", "https://mousebaoyan.cn")
            releases(
                "https://github.com/mousebaoyan/mousepocket/releases", "https://atomgit.com/mousebaoyan/mousepocket/releases",
                "https://atomgit.com/mousebaoyan/mousepocket.git/info/refs?service=git-upload-pack",
            )
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // Built like a release, for the sites on this computer: what size and speed are measured on.
        create("trial") {
            initWith(getByName("release"))
            applicationIdSuffix = ".trial"
            local()
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    sourceSets.getByName("trial").res.directories += "src/debug/res"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // One language, all of it in one package.
    bundle { language { enableSplit = false } }

    lint {
        warningsAsErrors = true
        // A library's new version is news, not a fault in the code.
        informational += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }

    packaging {
        // Each update is fetched whole: two fifths less that way, for nothing slower (docs/design.md §13).
        dex { useLegacyPackaging = true }
        // For walking along a path piece by piece before Android 14, which nothing here does (proguard-rules.pro sees to it).
        jniLibs { excludes += "**/libandroidx.graphics.path.so" }
        // What only Kotlin's reflection and its debugger would read, and licences README names.
        resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1,androidx/**,versions/**,*.version}", "/kotlin/**", "/DebugProbesKt.bin") }
    }
}

/** The changelog goes along, for the app to tell what each version brought without a network. */
abstract class Changelog : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val from: RegularFileProperty

    @get:OutputDirectory
    abstract val into: DirectoryProperty

    @TaskAction
    fun copy() {
        from.get().asFile.copyTo(into.file("CHANGELOG.md").get().asFile, overwrite = true)
    }
}

val changelog = tasks.register<Changelog>("changelog") { from = rootProject.layout.projectDirectory.file("CHANGELOG.md") }

androidComponents { onVariants { it.sources.assets?.addGeneratedSourceDirectory(changelog, Changelog::into) } }

/** Never the live sites: all of them run on this computer, reached through `adb reverse`. */
fun com.android.build.api.dsl.ApplicationBuildType.local() {
    origins("http://localhost:5183", "http://localhost:5184", "http://localhost:4321")
    releases("http://localhost:4322/github", "http://localhost:4322/atomgit", "http://localhost:4322/atomgit-tags")
}

fun com.android.build.api.dsl.ApplicationBuildType.origins(forum: String, clock: String, home: String) {
    buildConfigField("String", "FORUM", "\"$forum\"")
    buildConfigField("String", "CLOCK", "\"$clock\"")
    buildConfigField("String", "HOME", "\"$home\"")
}

/**
 * Where new versions come from. AtomGit has no address for the latest, and its API's hourly quota for everyone without a
 * token is often used up: its tags are listed to the app as to git.
 */
fun com.android.build.api.dsl.ApplicationBuildType.releases(github: String, atomgit: String, atomgitTags: String) {
    buildConfigField("String", "GITHUB", "\"$github\"")
    buildConfigField("String", "ATOMGIT", "\"$atomgit\"")
    buildConfigField("String", "ATOMGIT_TAGS", "\"$atomgitTags\"")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.navigation3)
    implementation(libs.lifecycle.navigation3)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.coil.gif)
    implementation(libs.zxing)
    testImplementation(libs.junit)
}
