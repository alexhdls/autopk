// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

tasks.register("packageDevApk") {
    dependsOn(":app:packageDevApk")
    group = "build"
    description = "Build debug APK and copy to releases/AutoPK-dev-<versionName>.apk"
}