#!/usr/bin/env bash
# Run unit tests via the JUnit Console on JDK 21 (local dev helper).
#
# `./gradlew test` is avoided locally because the test worker opens a NIO Selector
# over AF_UNIX, which is broken on some Windows builds. The JUnit console runs
# directly on JDK 21 and never touches a Selector. On CI, `./gradlew test` is fine.
set -e
cd "$(dirname "$0")"
export JAVA_HOME="/c/Users/OgaT4tsumi/.jdks/jbr_dcevm-11.0.16"
JDK21="/c/Users/OgaT4tsumi/.jdks/ms-21.0.11"

# 1) Compile main + test (daemon on JDK 11, forked JDK 21 javac)
./gradlew compileTestJava -q -Pparamstorm.jdk21Home="$JDK21"

# 2) Make sure the JUnit console jar is present
if [ ! -f tools/junit-console-standalone.jar ]; then
  ./gradlew fetchJunitConsole -q -Pparamstorm.jdk21Home="$JDK21"
fi

# 3) Run tests on JDK 21 (no Gradle worker -> no Selector)
"$JDK21/bin/java.exe" -jar tools/junit-console-standalone.jar execute \
  --class-path "build/classes/java/main;build/classes/java/test" \
  --scan-classpath \
  --details=tree "$@"
