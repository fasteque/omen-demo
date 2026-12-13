plugins {
    id("java")
    application
}

group = "ch.fasteque.omen"
version = "1.0-SNAPSHOT"

// Target Java 17 (bytecode and JDK API), whatever JDK runs Gradle.
tasks.withType<JavaCompile>().configureEach {
    options.release = 17
}

repositories {
    mavenCentral()
}

dependencies {
    // Omen, published on Maven Central. omen-okhttp brings OkHttp 5 with it.
    implementation("ch.fasteque.omen:omen-okhttp:0.3.0")
    implementation("ch.fasteque.omen:omen-spring:0.3.0")
    // omen-spring uses the application's Spring (7+); RestClient only needs spring-web.
    implementation("org.springframework:spring-web:7.1.0")
    // omen-micrometer counts matches in Micrometer; it uses the application's Micrometer.
    implementation("ch.fasteque.omen:omen-micrometer:0.3.0")
    implementation("io.micrometer:micrometer-core:1.18.0")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "ch.fasteque.omen.demo.OmenDemo"
}

tasks.test {
    useJUnitPlatform()
}
