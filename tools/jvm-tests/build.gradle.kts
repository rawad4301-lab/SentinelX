// Offline runner for the pure-Kotlin domain tests, using only jars shipped with Gradle 8.14.3.
plugins { base }
val lib = File(gradle.gradleHomeDir, "lib")
val jars = fileTree(lib) { include("kotlin-*.jar", "trove4j*.jar", "kotlinx-coroutines-core-jvm*.jar", "annotations-24*.jar") }
val testLibs = fileTree(lib) { include("kotlin-stdlib-2*.jar", "junit-4*.jar", "hamcrest-core*.jar") }
val out = layout.buildDirectory.dir("classes")
val compile by tasks.registering(JavaExec::class) {
    classpath = jars
    mainClass.set("org.jetbrains.kotlin.cli.jvm.K2JVMCompiler")
    args("-no-stdlib", "-no-reflect", "-classpath", testLibs.asPath, "-d", out.get().asFile.path,
        file("../../app/src/main/java/com/sentinelx/domain").path,
        file("../../app/src/test/java").path)
}
tasks.register<JavaExec>("domainTest") {
    dependsOn(compile)
    classpath = files(out) + testLibs
    mainClass.set("org.junit.runner.JUnitCore")
    args("com.sentinelx.RiskEngineTest", "com.sentinelx.TrackingTest", "com.sentinelx.AccountSecurityEngineTest", "com.sentinelx.AccountProfileTest")
}
