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

// Compile to Java 17 bytecode (Burp-compatible).
//
// LOCAL WORKAROUND only: some Windows builds have a broken AF_UNIX, which makes the Gradle
// daemon fail on JDK 17+. ./build.sh then runs the daemon on JDK 11 and passes
// -Pparamstorm.jdk21Home=<jdk21> so compilation forks JDK 21's javac directly.
// On CI (and any healthy machine) this property is absent and we compile normally.
val jdk21Home = providers.gradleProperty("paramstorm.jdk21Home").orNull
tasks.withType<JavaCompile> {
    options.release.set(17)
    if (jdk21Home != null) {
        options.isFork = true
        options.forkOptions.executable = "$jdk21Home/bin/javac.exe"
    }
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
