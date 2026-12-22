plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.studyon"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

configurations {
    compileOnly {
        extendsFrom(configurations.annotationProcessor.get())
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Web / Validation
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("org.apache.pdfbox:pdfbox:3.0.8") // AI 노트북: PDF 텍스트 추출 // 랭킹 등 자주 읽는 집계 결과를 메모리에 60초 캐시
    implementation("org.springframework.boot:spring-boot-starter-mail") // 비밀번호 재설정 메일 (SMTP 미설정 시 로그로 대체)
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus") // /actuator/prometheus (서버 내부에서만 접근)

    // Security: Spring Security 의 Resource Server(JWT) 지원을 사용 (별도 JWT 라이브러리 없이 Nimbus 로 발급/검증)
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client") // 소셜 로그인 (Google, Kakao)

    // Persistence
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-mysql")
    runtimeOnly("com.mysql:mysql-connector-j")
    runtimeOnly("com.h2database:h2") // local 프로필 / 테스트용 인메모리 DB

    // API 문서 (Swagger UI: /swagger-ui.html)
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")

    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    // 실제 MySQL 로 동시성/마이그레이션을 검증하는 테스트 (Docker 가 없으면 자동으로 건너뜀)
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-mysql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
    // CI 로그만 보고도 실패 이유(기대값/실제값)를 알 수 있게
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// 일반 테스트에서는 성능 측정(@Tag("perf"))과 실제 AI 를 부르는 평가(@Tag("ai-eval"))를 빼고 따로 실행한다
tasks.test {
    useJUnitPlatform { excludeTags("perf", "ai-eval") }
}

val aiEval by tasks.registering(Test::class) {
    description = "AI 노트북 답변 품질 평가 (실제 Gemini 호출, GEMINI_API_KEY 필요). 결과: build/eval/AI.md"
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform { includeTags("ai-eval") }
    testLogging { showStandardStreams = true }
}

val perfTest by tasks.registering(Test::class) {
    description = "대용량 데이터 성능 측정 (Docker MySQL 필요). 결과: build/perf/RESULTS.md"
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform { includeTags("perf") }
    maxHeapSize = "2g"
    testLogging { showStandardStreams = true }
}
