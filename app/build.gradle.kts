import java.util.Properties
import java.io.FileInputStream

plugins {
	id("com.android.application")
	id("org.jetbrains.kotlin.android")
}

val keystorePropertiesFile = rootProject.file("local.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
	keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

android {
	namespace = "com.zariep.opennavbar"
	compileSdk = 35

	defaultConfig {
		applicationId = "com.zariep.opennavbar"
		minSdk = 24
		targetSdk = 35
		versionCode = 1
		versionName = "0.0.3-4"
	}
		dependenciesInfo {
			// Disables dependency metadata when building APKs
			includeInApk = false
			// Disables dependency metadata when building Android App Bundles
			includeInBundle = false
		}

	signingConfigs {
		create("release") {
			storeFile = file("my-release-key.jks")
			storePassword = keystoreProperties.getProperty("RELEASE_STORE_PASSWORD")
			keyAlias = keystoreProperties.getProperty("RELEASE_KEY_ALIAS")
			keyPassword = keystoreProperties.getProperty("RELEASE_KEY_PASSWORD")
		}
	}

	buildTypes {
		getByName("release") {
			isMinifyEnabled = true
			isShrinkResources = true

			signingConfig = signingConfigs.getByName("release")
			manifestPlaceholders["appLabel"] = "@string/app_name"

			proguardFiles(
				getDefaultProguardFile("proguard-android-optimize.txt"),
				"proguard-rules.pro"
			)

			isDebuggable = false
		}

		getByName("debug") {
			applicationIdSuffix = ".debug"
			manifestPlaceholders["appLabel"] = "ONB Staging"
		}
	}

	buildFeatures {
		viewBinding = true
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
	implementation("com.google.android.material:material:1.12.0")
	implementation("androidx.constraintlayout:constraintlayout:2.1.4")
	implementation("androidx.preference:preference-ktx:1.2.1")
}