#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TOOLCHAIN_DIR="${TOOLCHAIN_DIR:-$HOME/.local/toolchains}"

if ! command -v go >/dev/null 2>&1 && [ -d "$TOOLCHAIN_DIR/go/bin" ]; then
  export PATH="$TOOLCHAIN_DIR/go/bin:$PATH"
fi

if ! command -v go >/dev/null 2>&1; then
  echo "Error: Go toolchain not found." >&2
  exit 1
fi

FRP_REPO="${FRP_REPO:-https://github.com/fatedier/frp.git}"
FRP_TAG="${FRP_TAG:-v0.72.1}"
FRP_DIR="${FRP_DIR:-$REPO_ROOT/.cache/upstream-frp}"
ABIS="${ABIS:-arm64-v8a}"
ABIS_NORMALIZED="${ABIS//,/ }"

if [ ! -d "$FRP_DIR/.git" ]; then
  mkdir -p "$FRP_DIR"
  git -C "$FRP_DIR" init -q
  git -C "$FRP_DIR" remote add origin "$FRP_REPO"
fi

git -C "$FRP_DIR" fetch --depth 1 origin "refs/tags/${FRP_TAG}:refs/tags/${FRP_TAG}"
git -C "$FRP_DIR" checkout --force "tags/${FRP_TAG}"
git -C "$FRP_DIR" reset --hard "tags/${FRP_TAG}"
git -C "$FRP_DIR" clean -fdx

# fatedier/frp embeds web/frpc/dist for the optional admin UI; provide a minimal
# placeholder so pure-Go builds succeed without Node/Vite web assets.
mkdir -p "$FRP_DIR/web/frpc/dist"
printf '<!doctype html><title>frpc</title>\n' > "$FRP_DIR/web/frpc/dist/index.html"

# Android does not ship /etc/resolv.conf, so pure-Go (CGO_ENABLED=0) DNS lookups
# default to [::1]:53 / 127.0.0.1:53 and fail on domain serverAddr unless we
# configure net.DefaultResolver to query Android's active link DNS servers
# (passed via FRPC_ANDROID_DNS) with public DNS fallback.
cat > "$FRP_DIR/cmd/frpc/android_dns_init.go" <<'GOEOF'
//go:build android

package main

import (
	"context"
	"net"
	"os"
	"strings"
	"time"
)

func init() {
	servers := parseAndroidDNSServers(os.Getenv("FRPC_ANDROID_DNS"))
	if len(servers) == 0 {
		servers = []string{
			"223.5.5.5:53",
			"119.29.29.29:53",
			"8.8.8.8:53",
			"1.1.1.1:53",
		}
	}
	net.DefaultResolver = &net.Resolver{
		PreferGo: true,
		Dial: func(ctx context.Context, network, _ string) (net.Conn, error) {
			dialer := &net.Dialer{Timeout: 4 * time.Second}
			var lastErr error
			for _, srv := range servers {
				conn, err := dialer.DialContext(ctx, network, srv)
				if err == nil {
					return conn, nil
				}
				lastErr = err
			}
			return nil, lastErr
		},
	}
}

func parseAndroidDNSServers(raw string) []string {
	var out []string
	seen := make(map[string]struct{})
	for _, part := range strings.Split(raw, ",") {
		p := strings.TrimSpace(part)
		if p == "" {
			continue
		}
		if _, _, err := net.SplitHostPort(p); err != nil {
			p = net.JoinHostPort(p, "53")
		}
		if _, ok := seen[p]; ok {
			continue
		}
		seen[p] = struct{}{}
		out = append(out, p)
	}
	return out
}
GOEOF

for abi in $ABIS_NORMALIZED; do
  case "$abi" in
    arm64-v8a) goarch="arm64" ;;
    x86_64) goarch="amd64" ;;
    *)
      echo "Unsupported ABI: $abi" >&2
      exit 1
      ;;
  esac

  out_dir="$REPO_ROOT/app/src/main/jniLibs/$abi"
  out_file="$out_dir/libfrpc.so"
  mkdir -p "$out_dir"
  echo "Building fatedier/frp frpc ${FRP_TAG} for ${abi} (android/${goarch})..."
  (
    cd "$FRP_DIR"
    CGO_ENABLED=0 GOOS=android GOARCH="$goarch" go build \
      -trimpath \
      -ldflags="-s -w" \
      -o "$out_file" \
      ./cmd/frpc
  )
  chmod 755 "$out_file"
  ls -lh "$out_file"
done

assets_dir="$REPO_ROOT/app/src/main/assets"
mkdir -p "$assets_dir"
printf '%s\n' "$FRP_TAG" > "$assets_dir/FRPC_VERSION"
echo "frpc build complete: $FRP_TAG ($ABIS_NORMALIZED)"
