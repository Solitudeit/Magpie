# Building from Source

How to build Magpie for Android from scratch on Linux or macOS, including the three native binaries (`libmagpie.so`, `libbun.so`, `libfrpc.so`) and the APK.

## 1. Toolchain

You need:

- JDK 17 (Temurin / OpenJDK 17)
- Go 1.26 or newer
- Android SDK with `platforms;android-36`, `build-tools;36.0.0`, and `platform-tools`
- `git`, `curl`, `unzip`, `sha256sum`

Run the check script first:

```bash
chmod +x gradlew scripts/*.sh
./scripts/setup-toolchain.sh
```

If `ANDROID_HOME` is not set in your shell, point Gradle at your SDK via `local.properties` in the repo root (git-ignored):

```properties
sdk.dir=/path/to/your/android-sdk
```

## 2. Build the Go core & fetch Bun

`scripts/build-core.sh` checks out the pinned `yetone/magpie` commit, applies `patches/*.patch`, cross-compiles `android/arm64` into `app/src/main/jniLibs/arm64-v8a/libmagpie.so`, copies `THIRD_PARTY_NOTICES` and provider icons, and downloads + SHA-256 checks the official Bun 1.4.2 Android arm64 build as `libbun.so`.

```bash
./scripts/build-core.sh
```

Need an `x86_64` emulator build too?

```bash
INCLUDE_X86_64=1 ./scripts/build-core.sh
```

## 3. Build `frpc`

`scripts/build-frpc.sh` checks out `fatedier/frp` `v0.72.1`, adds an Android-only pure-Go DNS resolver hook (`cmd/frpc/android_dns_init.go`, since Android has no `/etc/resolv.conf`), and builds `app/src/main/jniLibs/arm64-v8a/libfrpc.so`.

```bash
./scripts/build-frpc.sh
```

## 4. Test & package the APK

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

The APK lands at `app/build/outputs/apk/debug/Magpie_v<version>-debug.apk`. The packaging task deletes older APKs in that folder automatically. For a signed release APK, configure your own signing block in `app/build.gradle.kts` and run `./gradlew :app:assembleRelease`.

## Why `.so` files aren't in Git

`libmagpie.so`, `libbun.so`, and `libfrpc.so` add up to over 220 MB (with a single file over GitHub's 100 MB limit). Both build scripts pin exact commits/tags and verify checksums so anyone can reproduce the same binaries locally.
