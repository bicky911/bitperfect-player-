// Top-level build file. Plugin versions are pinned in gradle/libs.versions.toml;
// modules apply them through the `alias(...)` shortcuts.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
