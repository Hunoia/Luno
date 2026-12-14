import luno.arch.ModuleRules
import luno.plugins.GeneratePluginRegistry
import java.util.Properties

plugins {
    id("luno.android.application")
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.serialization)
    id("kotlin-parcelize")
}

android {
    namespace = "hunoia.luno"

    defaultConfig {
        applicationId = "hunoia.luno"
        targetSdk = 36
        versionCode = 10700
        versionName = "1.7.0"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }
    signingConfigs {
        val localProperties = project.rootProject.file("local.properties")
        run {
            val properties = Properties()
            // 口令优先读 local.properties（已 gitignore），缺项再回退环境变量 LUNO_*（CI 不落盘）。
            // 两处都没有时字段为空：不注册 release 签名配置，release 走未签名构建，不阻塞无口令环境。
            if (localProperties.exists()) {
                localProperties.inputStream().use { properties.load(it) }
            }
            fun signingValue(propertyName: String, envName: String): String = properties.getProperty(propertyName)?.trim().orEmpty().ifEmpty { System.getenv(envName)?.trim().orEmpty() }
            val storeFileName = signingValue("STORE_FILE_NAME", "LUNO_STORE_FILE_NAME")
            val keystorePassword = signingValue("KEYSTORE_PASSWORD", "LUNO_KEYSTORE_PASSWORD")
            val storeAlias = signingValue("STORE_ALIAS", "LUNO_STORE_ALIAS")
            val keyPasswordValue = signingValue("KEY_PASSWORD", "LUNO_KEY_PASSWORD")
            val hasCompleteSigningFields =
                storeFileName.isNotEmpty() &&
                    keystorePassword.isNotEmpty() &&
                    storeAlias.isNotEmpty() &&
                    keyPasswordValue.isNotEmpty()
            val releaseStoreFile =
                if (hasCompleteSigningFields) {
                    file(storeFileName)
                } else {
                    null
                }
            if (releaseStoreFile?.exists() == true) {
                register("release") {
                    storeFile = releaseStoreFile
                    storePassword = keystorePassword
                    keyAlias = storeAlias
                    keyPassword = keyPasswordValue
                    enableV1Signing = false
                    enableV2Signing = false
                    enableV3Signing = true
                    enableV4Signing = false
                }
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")?.let {
                signingConfig = it
            }
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
        aidl = true
    }
    androidResources {
        // 只声明实际发布的中英文资源；新增语言时同步补目录与过滤项。
        localeFilters += listOf("en", "zh-rCN")
    }
    testOptions {
        // UiFrameworkTest 用 -PlunoUpdateUiBaseline=true 重新生成 UI 框架门禁基线。
        unitTests.all { it.systemProperty("luno.updateUiBaseline", (project.findProperty("lunoUpdateUiBaseline") ?: "false").toString()) }
        // FileSizeRatchetTest 用 -PlunoUpdateFileBaseline=true 重新生成文件体量基线。
        unitTests.all { it.systemProperty("luno.updateFileBaseline", (project.findProperty("lunoUpdateFileBaseline") ?: "false").toString()) }
        // PackageRootOwnershipTest 用 -PlunoUpdatePackageRootBaseline=true 重新生成包根归属基线。
        unitTests.all { it.systemProperty("luno.updatePackageRootBaseline", (project.findProperty("lunoUpdatePackageRootBaseline") ?: "false").toString()) }
        unitTests.all { it.systemProperty("luno.updateStateBaseline", (project.findProperty("lunoUpdateStateBaseline") ?: "false").toString()) }
    }
    packaging {
        dex {
            // 压缩 dex：下载体积更小、安装后占用更大（有意的体积取舍）。
            useLegacyPackaging = true
        }
        jniLibs {
            // 压缩 native：APK 15MB。
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/**/LICENSE*"
            excludes += "/META-INF/**/NOTICE*"
            excludes += "/okhttp3/internal/publicsuffix/*"
            // houbb 拼音裁剪：App 只用 PinyinHelper.toPinyinList(char, NORMAL) 单字查询，
            // 实测仅读 pinyin_dict_char.txt（+ 空的 _define 占位）。短语/分词词典在单字
            // 路径上永不加载（JVM 对照验证：裁剪前后 16 字读音含多音字完全一致）。
            // 注意：pinyin_dict_char_define.txt 虽为空但会被 getCharMap() 主动读取，必须保留。
            excludes += "/pinyin_dict_phrase.txt"
            excludes += "/nlp/word_freq_dict.txt"
            excludes += "/nlp/chinese_ts_char.txt"
        }
    }
}

// kotlin-android-extensions-runtime:1.3.72 仍被某传递依赖拖入（配 exclude 前不下载，缓存里看不到），
// 其 kotlinx.android.parcel.* 类与 kotlin-parcelize-runtime 同名冲突，靠这条 exclude 消解——不能删。
configurations.all {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-android-extensions-runtime")
}

// Compose 编译器度量：默认不产出，只有显式 -PlunoComposeMetrics=true 时才写报告。
// 用法：./gradlew :app:assembleDebug -PlunoComposeMetrics=true
// 产物：app/build/compose-metrics/{*-composables.txt, *-classes.txt, *-reports.csv}
// 读法：composables.txt 里看 ResultRow 是否 restartable skippable、参数里是否还有 unstable。
composeCompiler {
    if (providers.gradleProperty("lunoComposeMetrics").orNull == "true") {
        val out = layout.buildDirectory.dir("compose-metrics")
        metricsDestination.set(out)
        reportsDestination.set(out)
        includeSourceInformation.set(true)
    }
}

dependencies {
    constraints {
        // 锁死 M3 的解析版本为 catalog 里那一个：传递依赖（fastcompose 声明 1.3.1、squircle 侧
        // JetBrains 侧声明 alpha）不得改写它，避免 M3 与 foundation 的二进制签名错配。
        implementation("androidx.compose.material3:material3:${libs.versions.material3.get()}")
    }
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:extension"))
    implementation(project(":core:bridge"))
    implementation(project(":core:data"))
    implementation(project(":core:backup"))
    implementation(project(":core:clipboard-store"))
    implementation(project(":core:runtime"))
    implementation(project(":core:facade"))
    implementation(project(":feature:execute"))
    implementation(project(":feature:actions"))
    implementation(project(":feature:link"))
    implementation(project(":ui:design"))
    implementation(project(":capability:launch"))
    implementation(project(":capability:notify"))
    implementation(project(":capability:ocr"))
    implementation(project(":capability:qr"))
    implementation(project(":capability:cutout"))
    implementation(project(":capability:inpaint"))
    implementation(project(":capability:appcatalog"))
    implementation(project(":feature:search"))
    implementation(project(":feature:quickaccess"))
    implementation(project(":feature:picker"))
    implementation(project(":feature:gesture-runtime"))
    implementation(project(":feature:floatball"))
    implementation(project(":feature:gridpanel"))
    implementation(project(":feature:records"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:widget"))
    implementation(project(":feature:annotate"))
    implementation(project(":feature:clipboard"))
    implementation(project(":feature:appcontrol"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:home"))
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    // 显式声明防传递依赖把 ripple 钉在旧版本；M3 1.5 起指示体系在 material3-ripple
    // （inset focus ring 等），与 material3 同版本对齐。
    implementation(libs.androidx.compose.material3.ripple)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    // coil 直接 import：AsyncImage 在 compose 包，imageLoader/ImageLoaderFactory 在单例包，两个都要。
    // 此前全靠 fastcompose 传递带入，显式声明防其变更时断裂。
    implementation(libs.coil)
    implementation(libs.coil.compose)
    // coil-gif：悬浮球自定义动图解码（AnimatedImageDecoder.Factory 注册到 :app 的
    // SingletonImageLoader，:service 进程复用同一 Application 类，单例 ImageLoader 全局生效）。
    implementation(libs.coil.gif)
    // fastcompose 挂名的传递依赖 app 字节码零引用（hilt/accompanist/zoomable），排除收敛解析图；
    // utilcodex（UDFComponentDefaults 基类）与 coil 为 fastcompose 类真实引用，不能排。
    // com.google.android.material 不能排：app 启动图标的 ic_launcher_background res 引用其
    // material_dynamic_* 颜色（字节码虽零引用，但 res 链接需要）。
    // androidx.constraintlayout 不能排：material 的 timepicker layout 引用其 constraint 属性。
    implementation(libs.com.aaronzzx.fastcompose.compose) {
        exclude(group = "androidx.hilt")
        exclude(group = "com.google.dagger")
        exclude(group = "com.google.accompanist")
        exclude(group = "net.engawapg.lib")
    }
    implementation(libs.com.aaronzzx.fastcompose.compose.accessibility) {
        exclude(group = "androidx.hilt")
        exclude(group = "com.google.dagger")
        exclude(group = "com.google.accompanist")
        exclude(group = "net.engawapg.lib")
    }
    // App.attachBaseContext 里 Reflection.unseal() 解封隐藏 API，Shizuku 反射调用要用。
    implementation(libs.com.tiann.freereflection)
    implementation(libs.jetbrains.kotlin.serialization)
    implementation(libs.androidx.datastore)
    // 自动备份定时任务：Worker / 周期入队只在主进程使用（见 AutoBackupScheduler 注释）。
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.collection)
    implementation(libs.material3)
    implementation(libs.haze)
    implementation(libs.material.icons.extended)
    implementation(libs.houbb.pinyin)
    implementation(libs.rikka.shizuku.api)
    implementation(libs.rikka.shizuku.provider)
    implementation(libs.hiddenapibypass)
    testImplementation(libs.junit)
    testImplementation(libs.konsist)
}

dependencies {
    implementation(project(":core:config"))
}

dependencies {
    implementation(project(":capability:alert-effects"))
}

dependencies {
    implementation(project(":feature:gesture"))
}

dependencies {
    implementation(project(":feature:alert"))
}

// 插件注册表：从 ModuleRules.plugins 生成，新增插件不手改 :app。
val generatePluginRegistry =
    tasks.register<GeneratePluginRegistry>("generatePluginRegistry") {
        entries.set(ModuleRules.plugins.map { "${it.value.process}|${it.value.contributor}" })
        outputDir.set(layout.buildDirectory.dir("generated/luno"))
    }

androidComponents {
    onVariants { variant ->
        variant.sources.java?.addGeneratedSourceDirectory(generatePluginRegistry) { it.outputDir }
    }
}
