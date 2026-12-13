# Build từ mã nguồn

## Yêu cầu
- JDK 17+ (khuyến nghị JDK 21).
- Đã kèm Gradle wrapper (`./gradlew`).

## Build chuẩn (CI / máy bình thường)
```bash
./gradlew test     # chạy unit test
./gradlew jar      # -> build/libs/paramstorm.jar
```

## Workaround AF_UNIX trên Windows
Một số bản Windows có AF_UNIX bị lỗi. Khi đó Java NIO `Selector.open()` (mà Gradle daemon và
test worker trên JDK 16+ cần) báo `IOException: Unable to establish loopback connection`.
Dấu hiệu: `./gradlew` treo/hỏng dù `./gradlew --version` vẫn chạy.

Cách né mà các script helper dùng:
- Chạy Gradle **daemon trên JDK 11** (selector của nó dùng TCP loopback, vẫn chạy).
- **Fork `javac` của JDK 21** để biên dịch (javac không mở selector) qua
  `-Pparamstorm.jdk21Home=<jdk21>`.
- Chạy unit test bằng **JUnit Console** trên JDK 21 (không qua Gradle worker, không selector).

```bash
./build.sh     # build jar kèm workaround
./test.sh      # chạy test bằng JUnit console
```

Sửa 2 đường dẫn JDK ở đầu `build.sh` / `test.sh` cho đúng máy bạn.
Cách sửa tận gốc là cập nhật Windows để AF_UNIX hoạt động lại; khi đó build chuẩn chạy bình thường.

## Cấu trúc project
```
src/main/java/paramstorm/
  ParamStormExtension.java   điểm vào (Montoya)
  core/     logic thuần: parser, extractor, mutator, payload, analyzer (có unit test)
  engine/   FuzzEngine (HTTP), VariantGenerator, RatePacer
  ui/       tab Swing, renderer, panel
src/test/java/paramstorm/    test JUnit 5
```
Thiết kế: giữ logic trong `core` không phụ thuộc Montoya để test được không cần Burp; phần UI
và HTTP chỉ là lớp vỏ mỏng.

## CI / Release
- **CI** (`.github/workflows/ci.yml`): build + test mỗi lần push/PR.
- **Release** (`.github/workflows/release.yml`): push tag `vX.Y.Z` → build jar, đính kèm
  `paramstorm.jar` + `SHA256SUMS.txt`, tạo GitHub Release kèm note tự sinh.

```bash
git tag v0.1.0 && git push origin v0.1.0   # kích hoạt release
```
