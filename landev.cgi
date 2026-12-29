#!/bin/sh
# landev.cgi - 局域网设备只读 JSON API（手机 App / 外部调用）
# 认证: ?t=<token>   只允许内网来源
D=/var/lib/lan-devices
E=/etc/lan-devices
[ -f "$E/api.env" ] && . "$E/api.env"

echo "Content-Type: application/json; charset=utf-8"
echo "Cache-Control: no-store, must-revalidate"
echo

case "$REMOTE_ADDR" in
	192.168.*|10.*|127.*|172.1[6-9].*|172.2[0-9].*|172.3[01].*|fc*|fd*|fe80*|::1) ;;
	*) echo '{"error":"forbidden"}'; exit 0 ;;
esac

q() { printf '%s' "$QUERY_STRING" | tr '&' '\n' | sed -n "s/^$1=//p" | head -1; }

if [ -z "$LAND_TOKEN" ] || [ "$(q t)" != "$LAND_TOKEN" ]; then
	echo '{"error":"unauthorized"}'
	exit 0
fi

W=$(q what)
IP=$(q ip)
DAYS=$(q days)
case "$DAYS" in ''|*[!0-9]*) DAYS=30 ;; esac

case "$W" in
devices)
	jq -c -n --slurpfile d "$D/devices.json" --slurpfile t "$D/traffic.json" --slurpfile n "$D/dns.json" --rawfile tot "$E/traffic.totals" '
	  ($tot | split("\n") | map(select(length > 0) | split(" ") | map(select(length > 0)))
	        | map({ip: .[0], tx: ((.[1] // "0") | tonumber), rx: ((.[2] // "0") | tonumber)})
	        | INDEX(.ip)) as $T
	  | ($d[0]) as $D
	  | ($t[0]) as $TR
	  | {
	      ts: $D.ts,
	      traffic_ts: $TR.ts,
	      interval: ($TR.interval // 5),
	      devices: [
	        $D.devices[]
	        | . + {
	            rate: ($TR.devices[.ip] // {tx: 0, rx: 0, txrate: 0, rxrate: 0}),
	            total: ($T[.ip] // {tx: 0, rx: 0}),
	            dnsbytes: (($n[0].devices[.ip] // []) | map((.down // 0) + (.up // 0)) | add // 0)
	          }
	      ]
	    }'
	;;
detail)
	[ -n "$IP" ] || { echo '{"error":"need ip"}'; exit 0; }
	jq -c -n --arg ip "$IP" --slurpfile d "$D/devices.json" --slurpfile h "$D/hosts.json" --slurpfile n "$D/dns.json" --rawfile tot "$E/traffic.totals" '
	  ($d[0].devices | map(select(.ip == $ip)) | .[0] // {}) as $dev
	  | ($h[0].devices[$ip] // []) as $hs
	  | ($n[0].devices[$ip] // []) as $ns
	  | {
	      dev: $dev,
	      total: ($tot | split("\n") | map(select(length > 0) | split(" ") | map(select(length > 0)))
	              | map(select(.[0] == $ip)) | .[0]
	              | {tx: ((.[1] // "0") | tonumber), rx: ((.[2] // "0") | tonumber)}),
	      clash: ($hs | sort_by(-((.down // 0) + (.up // 0))) | .[0:40]),
	      cats: ($hs | group_by(.cat)
	                  | map({cat: (.[0].cat // "其他"),
	                         down: (map(.down // 0) | add // 0),
	                         up: (map(.up // 0) | add // 0)})
	                  | sort_by(-(.down + .up))),
	      dns: ($ns | sort_by(-((.down // 0) + (.up // 0))) | .[0:40]),
	      dns_total: ($ns | map((.down // 0) + (.up // 0)) | add // 0)
	    }'
	;;
daily)
	[ -n "$IP" ] || { echo '{"error":"need ip"}'; exit 0; }
	printf '{"ip":"%s","days":[' "$IP"
	if [ -f "$E/daily-device.tsv" ]; then
		awk -F'\t' -v ip="$IP" '$2 == ip { if (n++) printf ","; printf "{\"date\":\"%s\",\"down\":%s,\"up\":%s}", $1, $3, $4 }' "$E/daily-device.tsv"
	fi
	printf '],"cats":['
	if [ -f "$E/daily-hosts.tsv" ]; then
		awk -F'\t' -v ip="$IP" '$2 == ip { if (n++) printf ","; printf "{\"date\":\"%s\",\"cat\":\"%s\",\"down\":%s,\"up\":%s}", $1, $3, $4, $5 }' "$E/daily-hosts.tsv"
	fi
	printf ']}\n'
	;;
*)
	echo '{"error":"unknown action","actions":["devices","detail","daily"]}'
	;;
esac
