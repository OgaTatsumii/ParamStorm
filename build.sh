#!/usr/bin/env bash
# Build paramstorm.jar cho Burp.
# WORKAROUND AF_UNIX (Windows 26200): Gradle daemon chạy JDK 11 (Selector OK),
# biên dịch bằng fork javac JDK 21 (xem build.gradle.kts).
set -e
cd "$(dirname "$0")"
export JAVA_HOME="/c/Users/OgaT4tsumi/.jdks/jbr_dcevm-11.0.16"
./gradlew jar "$@"
echo "-> build/libs/paramstorm.jar"
