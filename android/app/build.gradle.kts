import java.io.StringReader
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.testing.Test
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

/**
 * Deterministische Allowlist-Einbindung der produktiven Ressourcen aus `shared/`.
 * Kopiert ausschließlich die 5 Produkt-JSON-Dateien sowie `*.jpg` aus `shared/assets/trains/`.
 * Fixtures, Schemas, Dokumentation, Skripte und Secrets werden niemals ins APK aufgenommen.
 */
@CacheableTask
abstract class SyncSharedAssetsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val trainsJson: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val photosJson: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val incidentsJson: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val gamificationJson: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val tokensJson: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val trainImagesDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun sync() {
        val outRoot = outputDir.get().asFile
        if (outRoot.exists()) {
            outRoot.deleteRecursively()
        }

        val jsonAllowlist = listOf(
            trainsJson.get().asFile to "shared/catalog/trains.json",
            photosJson.get().asFile to "shared/catalog/photos.json",
            incidentsJson.get().asFile to "shared/bingo/incidents.json",
            gamificationJson.get().asFile to "shared/rules/gamification.json",
            tokensJson.get().asFile to "shared/design/tokens.json",
        )

        jsonAllowlist.forEach { (src, relativeDest) ->
            if (!src.isFile) {
                throw GradleException("Pflichtressource fehlt unter shared/: ${src.absolutePath}")
            }
            val dst = outRoot.resolve(relativeDest)
            dst.parentFile.mkdirs()
            src.copyTo(dst, overwrite = true)
        }

        val imagesSource = trainImagesDir.get().asFile
        if (!imagesSource.isDirectory) {
            throw GradleException("Bildverzeichnis fehlt unter shared/: ${imagesSource.absolutePath}")
        }
        val jpgFiles = imagesSource.listFiles { file ->
            file.isFile && file.name.endsWith(".jpg")
        }?.sortedBy { it.name }.orEmpty()

        if (jpgFiles.isEmpty()) {
            throw GradleException("Keine .jpg-Katalogbilder gefunden in: ${imagesSource.absolutePath}")
        }

        val imagesDest = outRoot.resolve("shared/assets/trains")
        imagesDest.mkdirs()
        jpgFiles.forEach { src ->
            src.copyTo(imagesDest.resolve(src.name), overwrite = true)
        }
    }
}

class SharedAssetsTestArgsProvider(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val generatedAssetsDir: Provider<Directory>,
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val sharedRepoDir: Provider<Directory>,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf(
        "-Dtrainsammler.generatedSharedAssetsDir=${generatedAssetsDir.get().asFile.resolve("shared").absolutePath}",
        "-Dtrainsammler.sharedRepoDir=${sharedRepoDir.get().asFile.absolutePath}",
    )
}

val versionPropertiesFile = rootProject.layout.projectDirectory.file("version.properties")
val versionPropsText = providers.fileContents(versionPropertiesFile).asText
val versionProps = Properties().apply {
    val raw = versionPropsText.orNull
        ?: throw GradleException("Versionsdatei fehlt: ${versionPropertiesFile.asFile.absolutePath}")
    load(StringReader(raw))
}
val appVersionName = versionProps.getProperty("versionName")?.trim().orEmpty()
val appVersionCodeRaw = versionProps.getProperty("versionCode")?.trim().orEmpty()
val appVersionCode = appVersionCodeRaw.toIntOrNull()
if (appVersionName.isBlank()) {
    throw GradleException("Ungültiges oder fehlendes 'versionName' in android/version.properties.")
}
if (appVersionCode == null || appVersionCode <= 0) {
    throw GradleException("Ungültiges oder fehlendes 'versionCode' (> 0 erwartet) in android/version.properties: '$appVersionCodeRaw'.")
}

val sharedRootDir = rootProject.layout.projectDirectory.dir("../shared")

android {
    namespace = "de.amon.trainsammler"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.amon.trainsammler"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = false
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            isMinifyEnabled = false
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // WP4: bewusst ohne signingConfig (ausschließlich unsignierter Release-Build; Signing folgt in WP9).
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

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        // Room-Schemas ausschließlich für Unit-Tests verfügbar machen (NIEMALS in main assets!).
        getByName("test").assets.srcDir("$projectDir/schemas")
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

androidComponents {
    onVariants { variant ->
        val taskName = "syncSharedAssets${variant.name.replaceFirstChar { it.uppercase() }}"
        val syncTask = tasks.register<SyncSharedAssetsTask>(taskName) {
            trainsJson.set(sharedRootDir.file("catalog/trains.json"))
            photosJson.set(sharedRootDir.file("catalog/photos.json"))
            incidentsJson.set(sharedRootDir.file("bingo/incidents.json"))
            gamificationJson.set(sharedRootDir.file("rules/gamification.json"))
            tokensJson.set(sharedRootDir.file("design/tokens.json"))
            trainImagesDir.set(sharedRootDir.dir("assets/trains"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(
            syncTask,
            SyncSharedAssetsTask::outputDir,
        )
    }
}

tasks.withType<Test>().configureEach {
    val syncTaskName = if (name.contains("Release", ignoreCase = true)) {
        "syncSharedAssetsRelease"
    } else {
        "syncSharedAssetsDebug"
    }
    val syncTask = tasks.named<SyncSharedAssetsTask>(syncTaskName)
    dependsOn(syncTask)
    jvmArgumentProviders.add(
        SharedAssetsTestArgsProvider(
            generatedAssetsDir = syncTask.flatMap { it.outputDir },
            sharedRepoDir = providers.provider { sharedRootDir },
        ),
    )
    providers.systemProperty("trainsammler.exportScreenshotsDir").orNull?.let { dir ->
        systemProperty("trainsammler.exportScreenshotsDir", dir)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.navigation.compose)
    // Bewusst ohne coil-network-* Modul: TrainSammler arbeitet 100 % offline.
    implementation(libs.coil.compose)
    implementation(libs.androidx.exifinterface)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.room.testing)
}
