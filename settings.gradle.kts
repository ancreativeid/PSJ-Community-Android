pluginManagement {
  repositories {
    google()
    gradlePluginPortal()
    mavenCentral()
  }

  // Resolve the Android Gradle Plugin from Google's canonical artifact.
  // The plugin marker lookup for com.android.application can fail in CI
  // even when the underlying AGP artifact is available in Google Maven.
  resolutionStrategy {
    eachPlugin {
      if (requested.id.id == "com.android.application") {
        useModule("com.android.tools.build:gradle:${requested.version}")
      }
    }
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "PSJ Community"

include(":app")
