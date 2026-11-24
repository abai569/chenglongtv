pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Aerial"
include(":app", ":manager", ":lite")

// 答题解锁：datitv 的共享库，和独立 com.datitv.app 用同一份源码
include(":quiz")
project(":quiz").projectDir = file("../datitv/quiz")
