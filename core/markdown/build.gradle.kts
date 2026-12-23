import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    id("notes.jvm.library")
}

dependencies {
    implementation(libs.commonmark)
    implementation(libs.commonmark.tables)
    implementation(libs.commonmark.strikethrough)
    implementation(libs.commonmark.task.list)
    implementation(libs.commonmark.front.matter)
    implementation(libs.commonmark.autolink)
    implementation(libs.commonmark.footnotes)

    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}

// SharedCasesTest names each failing case in its message, which the console leaves out by default.
tasks.test {
    testLogging.exceptionFormat = TestExceptionFormat.FULL
}
