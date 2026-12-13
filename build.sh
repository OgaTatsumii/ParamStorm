#!/usr/bin/env bash
# Build paramstorm.jar for Burp (local dev helper).
#
# Local workaround for the broken AF_UNIX on some Windows builds: run the Gradle
# daemon on JDK 11 (NIO Selector OK) and fork JDK 21's javac for compilation
# (-Pparamstorm.jdk21Home). On CI / healthy machines just run `./gradlew jar`.
set -e
cd "$(dirname "$0")"
export JAVA_HOME="/c/Users/OgaT4tsumi/.jdks/jbr_dcevm-11.0.16"
JDK21="/c/Users/OgaT4tsumi/.jdks/ms-21.0.11"
./gradlew jar -Pparamstorm.jdk21Home="$JDK21" "$@"
echo "-> build/libs/paramstorm.jar"
