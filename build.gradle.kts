plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

group = "com.extantape"
version = "0.8.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://jitpack.io")
}

val paperApi = "io.papermc.paper:paper-api:26.1.2.build.74-stable"

dependencies {
    compileOnly(paperApi)
    // LuckPerms is optional at run time. Only LuckPermsReader touches it, and only when LuckPerms is installed.
    compileOnly("net.luckperms:api:5.5")
    implementation("com.github.ExtantApe:Signalbox:v0.3.0")

    testImplementation(paperApi)
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("paper-plugin.yml") { expand(props) }
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveBaseName.set("WelcomeWagon")
}

// Signalbox goes inside the jar, relocated, so it can never clash with another plugin's copy.
tasks.shadowJar {
    archiveClassifier.set("")
    relocate("com.extantape.signalbox", "com.extantape.welcomewagon.libs.signalbox")
}
tasks.jar { archiveClassifier.set("plain") }
tasks.build { dependsOn(tasks.shadowJar) }

// A test-only plugin that logs the lobby events, for test/lobby.mjs. Never shipped.
val spy: SourceSet = sourceSets.create("spy") {
    java.srcDir("test/spy/java")
    resources.srcDir("test/spy/resources")
    compileClasspath += sourceSets.main.get().output
}
dependencies { "spyCompileOnly"(paperApi) }
tasks.register<Jar>("spyJar") {
    from(spy.output)
    archiveFileName.set("WelcomeWagonSpy.jar")
    destinationDirectory.set(layout.buildDirectory.dir("test-spy"))
}
