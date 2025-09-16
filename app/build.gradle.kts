plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.seudominio.binancemargin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.seudominio.binancemargin"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.15"
    }
    // useLibrary("wear-sdk") removido - obsoleto e causava problemas
}

dependencies {
    // --- Estratégia de Dependências Explícitas (Sem BOMs conflitantes) ---

    // 1. BOM do Compose: Essencial para as bibliotecas de UI do Compose.
    implementation(platform(libs.compose.bom))

    // 2. Dependências para a Complication com Cores
    //    Estas são as bibliotecas chave que precisam de versões específicas.
    implementation(libs.watchface.complications.data.source.ktx)
    implementation(libs.watchface) // Adicionada para resolver o erro 'setColor'

    // 3. Dependências do Wear OS e AndroidX
    implementation(libs.play.services.wearable)
    implementation(libs.core.splashscreen)
    implementation(libs.activity.compose)

    // 4. Dependências do Compose UI (gerenciadas pela compose.bom)
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.compose.material)
    implementation(libs.compose.foundation)

    // 5. Dependências de Ferramentas e Preview
    implementation(libs.ui.tooling.preview)
    implementation(libs.wear.tooling.preview)
    debugImplementation(libs.ui.tooling)
    debugImplementation(libs.ui.test.manifest)

    // 6. Dependências de Teste
    androidTestImplementation(libs.ui.test.junit4)

    // 7. Dependências para a API da Binance (sem alteração)
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")

    // 8. Dependências de Tiles Premium (bloco deslizável avançado)
    implementation(libs.tiles)
    implementation(libs.tiles.material)
    implementation("com.google.guava:guava:31.1-android")
}
