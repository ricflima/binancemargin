plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.seudominio.binancemargin"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.seudominio.binancemargin"
        minSdk = 30
        targetSdk = 36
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
    // A tag useLibrary("wear-sdk") é obsoleta e pode ser removida, mas não causa problemas.
    // Deixei-a aqui para corresponder ao seu arquivo original.
    useLibrary("wear-sdk")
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

    // 8. Dependências de Tiles e Horologist (removidas por não serem usadas)
    //    Para manter o projeto limpo, removi as dependências de Tiles e Horologist,
    //    já que nosso foco é apenas a Complication. Isso reduz o tamanho do app.
    //    implementation(libs.tiles)
    //    implementation(libs.tiles.material)
    //    implementation(libs.tiles.tooling.preview)
    //    implementation(libs.horologist.compose.tools)
    //    implementation(libs.horologist.tiles)
    //    debugImplementation(libs.tiles.tooling)
}
