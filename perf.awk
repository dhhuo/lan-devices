{
	if ($1 !~ /^[0-9]+$/) next
	ts = $1
	tot = $2
	for (i = 3; i <= NF; i++) {
		if ($i ~ /^[a-z-]+:[0-9]+:[0-9]+$/) {
			split($i, a, ":")
			k = a[1] ":" a[2]
			u = a[3]
			i++
			split($i, b, ":")
			s = b[1]; rss = b[2]
			if (!(k in fu)) { fu[k] = u; fss[k] = s }
			lu[k] = u; lss[k] = s
			rsssum[k] += rss; rssn[k]++
			if (rss > rssmax[k]) rssmax[k] = rss
		}
	}
	if (!tsf) { tsf = ts; totf = tot }
	tsl = ts; totl = tot
}
END {
	dtot = totl - totf
	printf "采样窗口 %d 秒（%.1f 分钟），整机 CPU ticks %d\n\n", tsl - tsf, (tsl - tsf) / 60, dtot
	printf "%-26s %9s %9s %9s %15s\n", "进程(pid)", "CPU秒", "整机%", "单核%", "RSS均/峰(KB)"
	for (k in lu) {
		t = (lu[k] - fu[k]) + (lss[k] - fss[k])
		if (t < 0) t = 0
		p = t * 100 / dtot
		printf "%-26s %9.2f %9.3f %9.3f %7.0f/%7.0f\n", k, t / 100, p, p * 4, rsssum[k] / rssn[k], rssmax[k]
	}
}
