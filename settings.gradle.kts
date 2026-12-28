// Maven Central 이 GitHub 러너에 429(요청 제한)를 돌려줄 때가 있어, 같은 파일을 두는 Google 의
// 미러를 먼저 본다. 미러에 없는 것은 Maven Central 에서 받는다.
pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "MarkScene"
include(":app")
