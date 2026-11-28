plugins {
  kotlin("jvm") version "2.4.21"
  kotlin("plugin.spring") version "2.4.21"
  kotlin("plugin.jpa") version "2.4.21"
  id("org.springframework.boot") version "4.1.2"
  id("io.spring.dependency-management") version "1.1.7"
}

group = "app.dung30s"
version = "0.1.0"

kotlin {
  jvmToolchain(21)
  compilerOptions {
    freeCompilerArgs.add("-Xjsr305=strict")
  }
}

// Hibernate needs to subclass entities for lazy loading.
allOpen {
  annotation("jakarta.persistence.Entity")
  annotation("jakarta.persistence.MappedSuperclass")
  annotation("jakarta.persistence.Embeddable")
}

dependencies {
  implementation("org.springframework.boot:spring-boot-starter-webmvc")
  implementation("org.springframework.boot:spring-boot-starter-validation")
  implementation("org.springframework.boot:spring-boot-starter-actuator")
  implementation("org.springframework.boot:spring-boot-starter-data-jpa")
  implementation("org.springframework.boot:spring-boot-starter-flyway")
  // HS256 access tokens checked on every /api request.
  implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
  implementation("tools.jackson.module:jackson-module-kotlin")
  implementation("org.jetbrains.kotlin:kotlin-reflect")

  // Claude, through the official Java SDK (Kotlin uses the Java SDK).
  implementation("com.anthropic:anthropic-java:3.3.0")
  // Optional: Claude through Amazon Bedrock (AI_PROVIDER=bedrock), billed to the AWS account.
  implementation("com.anthropic:anthropic-java-bedrock:3.3.0")

  runtimeOnly("com.h2database:h2")
  runtimeOnly("org.postgresql:postgresql")
  runtimeOnly("org.flywaydb:flyway-database-postgresql")

  testImplementation("org.springframework.boot:spring-boot-starter-test")
  testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
  testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
  testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
  // The eval runs only when asked: ./gradlew test -Peval
  if (!project.hasProperty("eval")) exclude("**/eval/**")
  systemProperty("eval.provider", project.findProperty("evalProvider") ?: "mock")
  testLogging { events("failed"); showStandardStreams = project.hasProperty("eval") }
}
