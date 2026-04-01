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

val keystoreFile = rootProject.file("my-release-key.jks")

val hasSigning =
	keystoreFile.exists() &&
	keystoreProperties.containsKey("RELEASE_STORE_PASSWORD") &&
	keystoreProperties.containsKey("RELEASE_KEY_ALIAS") &&
	keystoreProperties.containsKey("RELEASE_KEY_PASSWORD")

android {
	namespace = "com.zariep.opennavbar"
	compileSdk = 35

	defaultConfig {
		applicationId = "com.zariep.opennavbar"
		minSdk = 24
		targetSdk = 35
		versionCode = 5
		versionName = "0.0.5-1"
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
					keystoreProperties["RELEASE_STORE_PASSWORD"] as String
				keyAlias =
					keystoreProperties["RELEASE_KEY_ALIAS"] as String
				keyPassword =
					keystoreProperties["RELEASE_KEY_PASSWORD"] as String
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