#!/bin/sh
# 把仓库根目录的源文件同步到 package/lan-devices/src（构建用，不入库）
set -e

ROOT=$(cd "$(dirname "$0")/.." && pwd)
SRC="$ROOT/package/lan-devices/src"

rm -rf "$SRC"
mkdir -p "$SRC"

for f in \
	lan-devices lan-trafficd lan-hostd lan-dnsd lan-daily lan-ip6map dns-chain-guard \
	lan-trafficd.init lan-hostd.init lan-dnsd.init \
	brand.map lan-hostd.jq perf-watch perf.awk \
	lan-devices.js landev.cgi \
	luci-app-lan-devices.menu.json luci-app-lan-devices.acl.json
do
	cp -f "$ROOT/$f" "$SRC/$f"
done

cp -f "$ROOT/VERSION" "$SRC/VERSION"
cp -f "$ROOT/uci-defaults/99-lan-devices" "$SRC/99-lan-devices"

chmod 755 "$SRC"/*.init "$SRC/99-lan-devices" "$SRC/landev.cgi" \
	"$SRC/lan-devices" "$SRC/lan-trafficd" "$SRC/lan-hostd" "$SRC/lan-dnsd" \
	"$SRC/lan-daily" "$SRC/lan-ip6map" "$SRC/dns-chain-guard" "$SRC/perf-watch"
chmod 644 "$SRC"/*.js "$SRC"/*.json "$SRC"/*.map "$SRC"/*.jq "$SRC"/*.awk "$SRC/VERSION"

echo "synced: $SRC"
