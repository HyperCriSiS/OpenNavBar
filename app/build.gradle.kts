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

// Signing values come from local.properties, or from environment variables in CI.
fun signingValue(name: String): String? =
	keystoreProperties.getProperty(name) ?: System.getenv(name)

val keystoreFile =
	signingValue("RELEASE_STORE_FILE")?.let { file(it) }
		?: rootProject.file("my-release-key.jks")

val hasSigning =
	keystoreFile.exists() &&
	signingValue("RELEASE_STORE_PASSWORD") != null &&
	signingValue("RELEASE_KEY_ALIAS") != null &&
	signingValue("RELEASE_KEY_PASSWORD") != null

android {
	namespace = "com.zariep.opennavbar"
	compileSdk = 35

	defaultConfig {
		applicationId = "com.zariep.opennavbar"
		minSdk = 24
		targetSdk = 35
		versionCode = 100
		versionName = "0.1.0"
	}

	dependenciesInfo {
		includeInApk = false
		includeInBundle = false
	}

	signingConfigs {
		if (hasSigning) {
			create("release") {
				storeFile = keystoreFile
				storePassword =
					signingValue("RELEASE_STORE_PASSWORD")!!
				keyAlias =
					signingValue("RELEASE_KEY_ALIAS")!!
				keyPassword =
					signingValue("RELEASE_KEY_PASSWORD")!!
			}
		}
	}

	buildTypes {

		getByName("release") {
			isMinifyEnabled = true
			isShrinkResources = true
			isDebuggable = false

			if (hasSigning) {
				signingConfig = signingConfigs.getByName("release")
			} else {
				logger.lifecycle(
					"Release signing skipped: no keystore credentials found"
				)
			}

			manifestPlaceholders["appLabel"] = "@string/app_name"

			proguardFiles(
				getDefaultProguardFile("proguard-android-optimize.txt"),
				"proguard-rules.pro"
			)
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