plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.jarvis"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.jarvis"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        val llmEndpoint = (project.findProperty("llmEndpoint") as String?)
            ?: System.getenv("LLM_ENDPOINT")
            ?: "https://api.openai.com/v1/chat/completions"
        val llmModel = (project.findProperty("llmModel") as String?)
            ?: System.getenv("LLM_MODEL")
            ?: "gpt-4o-mini"
        val llmKey = (project.findProperty("llmApiKey") as String?)
            ?: System.getenv("LLM_API_KEY")
            ?: ""

        buildConfigField("String", "LLM_ENDPOINT", "\"$llmEndpoint\"")
        buildConfigField("String", "LLM_MODEL", "\"$llmModel\"")
        buildConfigField("String", "LLM_API_KEY", "\"$llmKey\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.2")
}