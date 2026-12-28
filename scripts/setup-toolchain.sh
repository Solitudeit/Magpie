#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TOOLCHAIN_DIR="${TOOLCHAIN_DIR:-$HOME/.local/toolchains}"
GO_VERSION="${GO_VERSION:-1.26.8}"
INSTALL=0

usage() {
  cat <<EOF
Usage: $0 [--install]

Checks (and optionally installs into \$HOME/.local/toolchains) the build toolchain:
  - Go >= 1.26 (installs Go ${GO_VERSION})
  - JDK 17+ (installs Eclipse Temurin 17)
  - Android SDK with platforms;android-35 and build-tools;35.0.0
  - On Linux aarch64 with --install: native arm64 aapt2 and local.properties override
EOF
}

for arg in "$@"; do
  case "$arg" in
    --install)
      INSTALL=1
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $arg" >&2
      usage >&2
      exit 2
      ;;
  esac
done

OS_NAME="$(uname -s)"
ARCH_RAW="$(uname -m)"
case "$ARCH_RAW" in
  x86_64|amd64)
    GO_ARCH="amd64"
    JDK_ARCH="x64"
    IS_AARCH64=0
    ;;
  aarch64|arm64)
    GO_ARCH="arm64"
    JDK_ARCH="aarch64"
    IS_AARCH64=1
    ;;
  *)
    GO_ARCH=""
    JDK_ARCH=""
    IS_AARCH64=0
    ;;
esac

if [ -d "$TOOLCHAIN_DIR/go/bin" ]; then
  export PATH="$TOOLCHAIN_DIR/go/bin:$PATH"
fi
if [ -d "$TOOLCHAIN_DIR/jdk-17/bin" ]; then
  export PATH="$TOOLCHAIN_DIR/jdk-17/bin:$PATH"
  export JAVA_HOME="${JAVA_HOME:-$TOOLCHAIN_DIR/jdk-17}"
fi

check_go() {
  local go_bin
  go_bin="$(command -v go || true)"
  if [ -z "$go_bin" ]; then
    return 1
  fi
  local raw ver major minor
  raw="$("$go_bin" version 2>/dev/null || true)"
  ver="$(printf '%s' "$raw" | sed -n 's/.*go\([0-9][0-9]*\.[0-9][0-9]*\).*/\1/p' | head -n1)"
  if [ -z "$ver" ]; then
    return 1
  fi
  major="${ver%%.*}"
  minor="${ver#*.}"
  if [ "$major" -gt 1 ] || { [ "$major" -eq 1 ] && [ "$minor" -ge 26 ]; }; then
    return 0
  fi
  return 1
}

check_java() {
  local java_bin
  java_bin="$(command -v java || true)"
  if [ -z "$java_bin" ]; then
    return 1
  fi
  local ver major
  ver="$("$java_bin" -version 2>&1 | sed -n 's/.*version "\([^"]*\)".*/\1/p' | head -n1)"
  if [ -z "$ver" ]; then
    return 1
  fi
  if [ "${ver%%.*}" = "1" ]; then
    major="$(printf '%s' "$ver" | cut -d. -f2)"
  else
    major="${ver%%.*}"
  fi
  if [ -n "$major" ] && [ "$major" -ge 17 ]; then
    return 0
  fi
  return 1
}

resolve_android_sdk() {
  local candidate
  for candidate in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$TOOLCHAIN_DIR/android-sdk"; do
    if [ -n "$candidate" ] && [ -d "$candidate" ]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done
  return 1
}

check_android_sdk() {
  local sdk_dir
  sdk_dir="$(resolve_android_sdk || true)"
  if [ -z "$sdk_dir" ]; then
    return 1
  fi
  [ -d "$sdk_dir/platforms/android-35" ] && [ -d "$sdk_dir/build-tools/35.0.0" ]
}

install_go() {
  if [ "$OS_NAME" != "Linux" ] || [ -z "$GO_ARCH" ]; then
    echo "Automatic Go installation is only supported on Linux x86_64/aarch64." >&2
    return 1
  fi
  mkdir -p "$TOOLCHAIN_DIR"
  local tmp_tgz tmp_dir
  tmp_tgz="$(mktemp /tmp/go-XXXXXX.tar.gz)"
  tmp_dir="$TOOLCHAIN_DIR/go.tmp.$$"
  rm -rf "$tmp_dir"
  mkdir -p "$tmp_dir"
  echo "Installing Go ${GO_VERSION} (${GO_ARCH}) into $TOOLCHAIN_DIR/go..."
  curl -fsSL "https://go.dev/dl/go${GO_VERSION}.linux-${GO_ARCH}.tar.gz" -o "$tmp_tgz"
  tar -xzf "$tmp_tgz" -C "$tmp_dir"
  rm -f "$tmp_tgz"
  rm -rf "$TOOLCHAIN_DIR/go"
  mv "$tmp_dir/go" "$TOOLCHAIN_DIR/go"
  rmdir "$tmp_dir"
  export PATH="$TOOLCHAIN_DIR/go/bin:$PATH"
}

install_jdk() {
  if [ "$OS_NAME" != "Linux" ] || [ -z "$JDK_ARCH" ]; then
    echo "Automatic JDK 17 installation is only supported on Linux x86_64/aarch64." >&2
    return 1
  fi
  mkdir -p "$TOOLCHAIN_DIR"
  local tmp_tgz tmp_dir url
  tmp_tgz="$(mktemp /tmp/temurin17-XXXXXX.tar.gz)"
  tmp_dir="$TOOLCHAIN_DIR/jdk-17.tmp.$$"
  rm -rf "$tmp_dir"
  mkdir -p "$tmp_dir"
  url="https://api.adoptium.net/v3/binary/latest/17/ga/linux/${JDK_ARCH}/jdk/hotspot/normal/eclipse"
  echo "Installing Temurin JDK 17 (${JDK_ARCH}) into $TOOLCHAIN_DIR/jdk-17..."
  curl -fsSL "$url" -o "$tmp_tgz"
  tar -xzf "$tmp_tgz" --strip-components=1 -C "$tmp_dir"
  rm -f "$tmp_tgz"
  rm -rf "$TOOLCHAIN_DIR/jdk-17"
  mv "$tmp_dir" "$TOOLCHAIN_DIR/jdk-17"
  export JAVA_HOME="$TOOLCHAIN_DIR/jdk-17"
  export PATH="$JAVA_HOME/bin:$PATH"
}

install_android_sdk() {
  if [ "$OS_NAME" != "Linux" ]; then
    echo "Automatic Android SDK installation is only supported on Linux." >&2
    return 1
  fi
  local sdk_dir="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$TOOLCHAIN_DIR/android-sdk}}"
  mkdir -p "$sdk_dir"

  if [ ! -x "$sdk_dir/cmdline-tools/latest/bin/sdkmanager" ] || [ -e "$sdk_dir/cmdline-tools/latest/bin/android" ]; then
    local cmdline_zip tmp_zip tmp_extract
    # Pin pure-Java cmdline-tools (newer releases wrap an x86_64-only `android` binary).
    cmdline_zip="${CMDLINE_TOOLS_ZIP:-commandlinetools-linux-14742923_latest.zip}"
    tmp_zip="$(mktemp /tmp/cmdline-tools-XXXXXX.zip)"
    mkdir -p "$sdk_dir/cmdline-tools"
    tmp_extract="$sdk_dir/cmdline-tools/.extract.$$"
    rm -rf "$tmp_extract"
    mkdir -p "$tmp_extract"
    echo "Installing Android command-line tools (${cmdline_zip}) into $sdk_dir..."
    curl -fsSL "https://dl.google.com/android/repository/${cmdline_zip}" -o "$tmp_zip"
    unzip -q "$tmp_zip" -d "$tmp_extract"
    rm -f "$tmp_zip"
    rm -rf "$sdk_dir/cmdline-tools/latest"
    mv "$tmp_extract/cmdline-tools" "$sdk_dir/cmdline-tools/latest"
    rm -rf "$tmp_extract"
  fi

  local sdkmanager="$sdk_dir/cmdline-tools/latest/bin/sdkmanager"
  export ANDROID_HOME="$sdk_dir"
  export ANDROID_SDK_ROOT="$sdk_dir"
  set +o pipefail
  yes | "$sdkmanager" --sdk_root="$sdk_dir" --licenses >/dev/null 2>&1 || true
  set -o pipefail
  "$sdkmanager" --sdk_root="$sdk_dir" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
}

ensure_aarch64_aapt2() {
  local aapt2_bin="$TOOLCHAIN_DIR/aapt2/aapt2"
  if [ ! -x "$aapt2_bin" ]; then
    local tools_ver="${ARM64_SDK_TOOLS_VERSION:-37.0.0}"
    local tmp_zip tmp_dir url
    tmp_zip="$(mktemp /tmp/aapt2-aarch64-XXXXXX.zip)"
    tmp_dir="$TOOLCHAIN_DIR/aapt2.tmp.$$"
    rm -rf "$tmp_dir"
    mkdir -p "$tmp_dir"
    url="https://github.com/lzhiyong/android-sdk-tools/releases/download/${tools_ver}/android-sdk-tools-static-aarch64.zip"
    echo "Installing static aarch64 aapt2 (${tools_ver}) into $TOOLCHAIN_DIR/aapt2..." >&2
    curl -fsSL "$url" -o "$tmp_zip"
    unzip -q "$tmp_zip" 'build-tools/aapt2' -d "$tmp_dir"
    rm -f "$tmp_zip"
    mkdir -p "$TOOLCHAIN_DIR/aapt2"
    mv "$tmp_dir/build-tools/aapt2" "$aapt2_bin"
    chmod +x "$aapt2_bin"
    rm -rf "$tmp_dir"
  fi

  if [ -x "$aapt2_bin" ] && "$aapt2_bin" version >/dev/null 2>&1; then
    printf '%s\n' "$aapt2_bin"
    return 0
  fi
  return 1
}

write_local_properties() {
  local sdk_dir="$1"
  local aapt2_override="${2:-}"
  local props_file="$REPO_ROOT/local.properties"
  printf 'sdk.dir=%s\n' "$sdk_dir" > "$props_file"
  echo "Wrote $props_file"
  if [ -n "$aapt2_override" ]; then
    local user_gradle_props="$HOME/.gradle/gradle.properties"
    mkdir -p "$HOME/.gradle"
    if [ -f "$user_gradle_props" ]; then
      grep -v '^android\.aapt2FromMavenOverride=' "$user_gradle_props" > "${user_gradle_props}.tmp" || true
      mv "${user_gradle_props}.tmp" "$user_gradle_props"
    fi
    printf 'android.aapt2FromMavenOverride=%s\n' "$aapt2_override" >> "$user_gradle_props"
    echo "Wrote android.aapt2FromMavenOverride=$aapt2_override to $user_gradle_props"
  fi
}

link_system_bins() {
  if [ ! -w /usr/local/bin ]; then
    return 0
  fi
  local bin name
  for bin in "$TOOLCHAIN_DIR/go/bin/go" "$TOOLCHAIN_DIR/go/bin/gofmt"; do
    name="$(basename "$bin")"
    if [ -x "$bin" ] && [ ! -e "/usr/local/bin/$name" ] && [ ! -e "/usr/bin/$name" ]; then
      ln -sf "$bin" "/usr/local/bin/$name"
    fi
  done
  for bin in "$TOOLCHAIN_DIR/jdk-17/bin/java" "$TOOLCHAIN_DIR/jdk-17/bin/javac" "$TOOLCHAIN_DIR/jdk-17/bin/keytool"; do
    name="$(basename "$bin")"
    if [ -x "$bin" ] && [ ! -e "/usr/local/bin/$name" ] && [ ! -e "/usr/bin/$name" ]; then
      ln -sf "$bin" "/usr/local/bin/$name"
    fi
  done
}

MISSING=0

if ! check_go; then
  if [ "$INSTALL" -eq 1 ]; then
    install_go
  else
    echo "Missing or outdated Go (need >= 1.26)" >&2
    MISSING=1
  fi
fi

if ! check_java; then
  if [ "$INSTALL" -eq 1 ]; then
    install_jdk
  else
    echo "Missing or outdated Java (need JDK 17+)" >&2
    MISSING=1
  fi
fi

if ! check_android_sdk; then
  if [ "$INSTALL" -eq 1 ]; then
    install_android_sdk
  else
    echo "Missing Android SDK components (need platforms;android-35 and build-tools;35.0.0)" >&2
    MISSING=1
  fi
fi

if [ "$MISSING" -ne 0 ]; then
  echo "Run $0 --install to install missing toolchain components into $TOOLCHAIN_DIR" >&2
  exit 1
fi

SDK_DIR="$(resolve_android_sdk)"
if [ "$INSTALL" -eq 1 ]; then
  link_system_bins
  mkdir -p "$TOOLCHAIN_DIR"
  cat > "$TOOLCHAIN_DIR/env.sh" <<EOF
export ANDROID_HOME="$SDK_DIR"
export ANDROID_SDK_ROOT="$SDK_DIR"
$( [ -d "$TOOLCHAIN_DIR/jdk-17/bin" ] && printf 'export JAVA_HOME="%s"\n' "$TOOLCHAIN_DIR/jdk-17" )
export PATH="$( [ -d "$TOOLCHAIN_DIR/go/bin" ] && printf '%s:' "$TOOLCHAIN_DIR/go/bin" )$( [ -d "$TOOLCHAIN_DIR/jdk-17/bin" ] && printf '%s:' "$TOOLCHAIN_DIR/jdk-17/bin" )\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$PATH"
EOF

  AAPT2_OVERRIDE=""
  if [ "$OS_NAME" = "Linux" ] && [ "$IS_AARCH64" -eq 1 ]; then
    AAPT2_OVERRIDE="$(ensure_aarch64_aapt2 || true)"
    if [ -z "$AAPT2_OVERRIDE" ]; then
      echo "Warning: native aarch64 aapt2 not found; Gradle resource compilation may fail without android.aapt2FromMavenOverride." >&2
    fi
  fi
  write_local_properties "$SDK_DIR" "$AAPT2_OVERRIDE"
fi

echo "Toolchain ready:"
echo "  go: $(go version)"
echo "  java: $(java -version 2>&1 | head -n1)"
echo "  ANDROID_HOME: $SDK_DIR"
