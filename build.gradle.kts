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

// Máy chỉ có JDK 26; biên dịch ra bytecode Java 17 (tương thích Burp) bằng chính JDK 26.
tasks.withType<JavaCompile> {
    options.release.set(17)
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName.set("paramstorm.jar")
}
