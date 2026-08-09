#!/usr/bin/env bash
# Chạy unit test bằng JUnit Console standalone trên JDK 21.
# Lý do không dùng `./gradlew test`: test worker mở NIO Selector qua AF_UNIX,
# đang lỗi ở Windows build 26200. JUnit console chạy thẳng trên JDK 21 thì không đụng Selector.
set -e
cd "$(dirname "$0")"
export JAVA_HOME="/c/Users/OgaT4tsumi/.jdks/jbr_dcevm-11.0.16"
JDK21="/c/Users/OgaT4tsumi/.jdks/ms-21.0.11"

# 1) Biên dịch main + test qua Gradle (daemon JDK11 + fork javac JDK21)
./gradlew compileTestJava -q

# 2) Đảm bảo có junit console jar
if [ ! -f tools/junit-console-standalone.jar ]; then
  ./gradlew fetchJunitConsole -q
fi

# 3) Chạy test trên JDK21 (không qua Gradle worker -> không mở Selector)
"$JDK21/bin/java.exe" -jar tools/junit-console-standalone.jar execute \
  --class-path "build/classes/java/main;build/classes/java/test" \
  --scan-classpath \
  --details=tree "$@"
