plugins {
    java
}

group = "paramstorm"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    compileOnly("net.portswigger.burp.extensions:montoya-api:2023.12.1")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}

// WORKAROUND (AF_UNIX bug trên Windows build 26200): Gradle daemon chạy JDK 11
// (NIO Selector OK), nhưng biên dịch bằng cách fork thẳng javac.exe của JDK 21
// -> ra bytecode Java 17 tương thích Burp, và javac không mở Selector nên không dính bug.
// Khi OS được sửa (AF_UNIX hoạt động lại), có thể bỏ khối fork này và chạy JDK 21/26 bình thường.
val jdk21Home = providers.gradleProperty("paramstorm.jdk21Home").orNull
    ?: "C:/Users/OgaT4tsumi/.jdks/ms-21.0.11"
tasks.withType<JavaCompile> {
    options.release.set(17)
    options.isFork = true
    options.forkOptions.executable = "$jdk21Home/bin/javac.exe"
}

// LƯU Ý: `./gradlew test` KHÔNG chạy được trên máy này — test worker (JDK 17+) mở
// NIO Selector qua AF_UNIX (đang lỗi ở Windows build 26200). Thay vào đó dùng ./test.sh
// (JUnit Console standalone chạy thẳng trên JDK 21, không đụng Selector).
tasks.test {
    useJUnitPlatform()
}

// Tải junit-platform-console-standalone (qua Gradle, không cần curl) về tools/ cho ./test.sh
val junitConsole: Configuration by configurations.creating
dependencies {
    junitConsole("org.junit.platform:junit-platform-console-standalone:1.10.2")
}
tasks.register<Copy>("fetchJunitConsole") {
    from(junitConsole)
    into("tools")
    rename { "junit-console-standalone.jar" }
}

tasks.jar {
    archiveFileName.set("paramstorm.jar")
}
