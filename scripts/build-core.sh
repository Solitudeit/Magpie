#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TOOLCHAIN_DIR="${TOOLCHAIN_DIR:-$HOME/.local/toolchains}"

if ! command -v go >/dev/null 2>&1 && [ -d "$TOOLCHAIN_DIR/go/bin" ]; then
  export PATH="$TOOLCHAIN_DIR/go/bin:$PATH"
fi

if ! command -v go >/dev/null 2>&1; then
  echo "Error: Go toolchain not found. Run scripts/setup-toolchain.sh --install first." >&2
  exit 1
fi

GO_VER="$(go version | sed -n 's/.*go\([0-9][0-9]*\.[0-9][0-9]*\).*/\1/p' | head -n1)"
GO_MAJOR="${GO_VER%%.*}"
GO_MINOR="${GO_VER#*.}"
if [ -z "$GO_VER" ] || { [ "$GO_MAJOR" -eq 1 ] && [ "$GO_MINOR" -lt 26 ]; }; then
  echo "Error: Go >= 1.26 required, found $(go version)." >&2
  exit 1
fi

MAGPIE_REPO="${MAGPIE_REPO:-https://github.com/yetone/magpie.git}"
MAGPIE_COMMIT="362433e6f2ca58914825c6c36105013247470c73"
DEFAULT_VERSION="v0.1.7753"
UPSTREAM_DIR="${UPSTREAM_DIR:-$REPO_ROOT/.cache/upstream-magpie}"

if [ ! -d "$UPSTREAM_DIR/.git" ]; then
  mkdir -p "$UPSTREAM_DIR"
  git -C "$UPSTREAM_DIR" init -q
  git -C "$UPSTREAM_DIR" remote add origin "$MAGPIE_REPO"
else
  current_remote="$(git -C "$UPSTREAM_DIR" remote get-url origin 2>/dev/null || true)"
  if [ "$current_remote" != "$MAGPIE_REPO" ]; then
    git -C "$UPSTREAM_DIR" remote set-url origin "$MAGPIE_REPO"
  fi
fi

if [ "$(git -C "$UPSTREAM_DIR" rev-parse HEAD 2>/dev/null || true)" != "$MAGPIE_COMMIT" ]; then
  git -C "$UPSTREAM_DIR" fetch --depth 1 origin "$MAGPIE_COMMIT"
  git -C "$UPSTREAM_DIR" checkout --force "$MAGPIE_COMMIT"
fi
git -C "$UPSTREAM_DIR" reset --hard "$MAGPIE_COMMIT"
git -C "$UPSTREAM_DIR" clean -fdx

if [ -d "$REPO_ROOT/patches" ]; then
  for patch_file in "$REPO_ROOT/patches"/*.patch; do
    [ -f "$patch_file" ] || continue
    echo "Applying core patch: $(basename "$patch_file")..."
    git -C "$UPSTREAM_DIR" apply "$patch_file"
  done
fi

VERSION="${VERSION:-$(git -C "$UPSTREAM_DIR" describe --tags --exact-match 2>/dev/null || echo "$DEFAULT_VERSION")}"

ABIS="${ABIS:-arm64-v8a}"
INCLUDE_X86_64="${INCLUDE_X86_64:-0}"
ABIS_NORMALIZED="${ABIS//,/ }"
if [ "$INCLUDE_X86_64" = "1" ]; then
  case " $ABIS_NORMALIZED " in
    *" x86_64 "*) ;;
    *) ABIS_NORMALIZED="$ABIS_NORMALIZED x86_64" ;;
  esac
fi

for abi in $ABIS_NORMALIZED; do
  case "$abi" in
    arm64-v8a)
      goarch="arm64"
      ;;
    x86_64)
      goarch="amd64"
      ;;
    *)
      echo "Unsupported ABI: $abi (supported: arm64-v8a, x86_64)" >&2
      exit 1
      ;;
  esac

  out_dir="$REPO_ROOT/app/src/main/jniLibs/$abi"
  out_file="$out_dir/libmagpie.so"
  mkdir -p "$out_dir"
  echo "Building Magpie core ${VERSION} (${MAGPIE_COMMIT:0:12}) for ${abi} (android/${goarch})..."
  (
    cd "$UPSTREAM_DIR"
    CGO_ENABLED=0 GOOS=android GOARCH="$goarch" go build \
      -tags "nogui grpcnotrace" \
      -trimpath \
      -ldflags="-s -w -checklinkname=0 -X main.version=${VERSION}" \
      -o "$out_file" \
      .
  )
done

assets_dir="$REPO_ROOT/app/src/main/assets"
mkdir -p "$assets_dir"
cp "$UPSTREAM_DIR/THIRD_PARTY_NOTICES" "$assets_dir/THIRD_PARTY_NOTICES"
printf '%s\n' "$VERSION" > "$assets_dir/MAGPIE_CORE_VERSION"

brand_icons_dir="$assets_dir/brand-icons"
rm -rf "$brand_icons_dir"
mkdir -p "$brand_icons_dir"
cp "$UPSTREAM_DIR/internal/gui/assets/icons/"*.svg "$brand_icons_dir/" 2>/dev/null || true
cp "$UPSTREAM_DIR/internal/gui/assets/icons/"*.png "$brand_icons_dir/" 2>/dev/null || true

# Bundle native Android Bun runtime as libbun.so so Magpie community OAuth plugins
# (Cursor, Grok, Kiro, Devin, Factory, ZCode, Qoder, WorkBuddy, Zed, MiMo, etc.)
# run natively under Android 10+ W^X restrictions via MAGPIE_BUN.
BUN_VERSION="${BUN_VERSION:-1.4.2}"
BUN_CACHE_DIR="${BUN_CACHE_DIR:-$REPO_ROOT/.cache/bun-${BUN_VERSION}}"
mkdir -p "$BUN_CACHE_DIR"

for abi in $ABIS_NORMALIZED; do
  case "$abi" in
    arm64-v8a)
      bun_asset="bun-linux-aarch64-android.zip"
      bun_sha256="a1c7e2983f1bb65146beb256a4d72449f23042412bc2cf278aa6397ba27e0274"
      ;;
    x86_64)
      bun_asset="bun-linux-x64-android-baseline.zip"
      bun_sha256="fe36d8d4795e0eadc22fb6696d44d168491c2e5b9b7cbb12b8c96b0c0c40a4f9"
      ;;
  esac

  bun_zip="$BUN_CACHE_DIR/$bun_asset"
  if [ ! -f "$bun_zip" ]; then
    echo "Downloading Bun ${BUN_VERSION} (${bun_asset})..."
    curl -fsSL "https://github.com/oven-sh/bun/releases/download/bun-v${BUN_VERSION}/${bun_asset}" -o "${bun_zip}.tmp"
    actual_sha="$(sha256sum "${bun_zip}.tmp" | awk '{print $1}')"
    if [ "$actual_sha" != "$bun_sha256" ]; then
      rm -f "${bun_zip}.tmp"
      echo "Error: SHA-256 mismatch for ${bun_asset}: expected ${bun_sha256}, got ${actual_sha}" >&2
      exit 1
    fi
    mv "${bun_zip}.tmp" "$bun_zip"
  fi

  bun_extract="$BUN_CACHE_DIR/extract-${abi}"
  rm -rf "$bun_extract"
  mkdir -p "$bun_extract"
  unzip -q "$bun_zip" -d "$bun_extract"
  bun_bin="$(find "$bun_extract" -type f -name 'bun' | head -n1)"
  if [ -z "$bun_bin" ] || [ ! -f "$bun_bin" ]; then
    echo "Error: bun binary not found inside ${bun_zip}" >&2
    exit 1
  fi
  out_dir="$REPO_ROOT/app/src/main/jniLibs/$abi"
  mkdir -p "$out_dir"
  cp "$bun_bin" "$out_dir/libbun.so"
  chmod 755 "$out_dir/libbun.so"
  rm -rf "$bun_extract"
done

echo "Core build complete:"
echo "  version: $VERSION"
echo "  commit:  $MAGPIE_COMMIT"
echo "  bun:     $BUN_VERSION"
echo "  ABIs:    $ABIS_NORMALIZED"
