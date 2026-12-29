def hit($s; $kws): any($kws[] as $k | ($s | contains($k)));

def cat:
	(.host | ascii_downcase) as $d
	| if hit($d; ["youtube", "googlevideo", "ytimg", "netflix", "nflx", "bilibili", "bilivideo", "hdslb", "iqiyi", "youku", "douyin", "tiktok", "twitch", "vimeo", "m3u8", "mgtv", "sohu.com"]) then "视频"
	  elif hit($d; ["spotify", "music.163", "kugou", "kuwo", "qqmusic", "soundcloud", "deezer"]) then "音乐"
	  elif hit($d; ["weixin", "wechat", "wx.qq", "telegram", "whatsapp", "discord", "slack", "91.108.", "t.me"]) then "聊天"
	  elif hit($d; ["weibo", "twitter", "twimg", "facebook", "fbcdn", "instagram", "reddit", "zhihu", "douban", "tieba", "xiaohongshu"]) then "社交"
	  elif hit($d; ["taobao", "tmall", "alicdn", "jd.com", "360buy", "pinduoduo", "aliexpress", "ebay", "shopify"]) then "购物"
	  elif hit($d; ["steam", "epicgames", "battle.net", "blizzard", "playstation", "xbox", "nintendo", "riotgames", "mihoyo", "hoyoverse"]) then "游戏"
	  elif hit($d; ["microsoft", "office", "outlook", "msn.com", "notion", "feishu", "larksuite", "dingtalk", "onenote", "teams", "amazonaws"]) then "办公"
	  elif hit($d; ["apple", "icloud", "windowsupdate", "windows.com", "gvt1", "gvt2", "android", "googleapis", "gstatic", "pki.goog", "exp-tas", "google.com", "bing.com", "update"]) then "系统服务"
	  elif hit($d; ["github", "gitlab", "npmjs", "pypi", "docker", "stackoverflow", "gitee", "jetbrains", "vercel"]) then "开发"
	  elif hit($d; ["doubleclick", "googlesyndication", "google-analytics", "umeng", "cnzz", "app-measurement", "analytics", "tracking"]) then "广告统计"
	  elif ([($d | explode[] | select(. >= 97 and . <= 122))] | length) == 0 then "未识别IP"
	  else "其他" end;

[inputs
 | select(length > 0)
 | split("\t")
 | select(length >= 5)
 | {
     src: .[0],
     host: .[1],
     up: (.[2] | tonumber? // 0),
     down: (.[3] | tonumber? // 0),
     last: (.[4] | tonumber? // 0),
     policy: (.[5] // "")
   }] as $recs
| ($recs | map(. + {cat: (. | cat)})) as $withcat
| {
    ts: $ts,
    devices: ($withcat
      | group_by(.src)
      | map({key: .[0].src, value: (sort_by(-.down) | .[0:60])})
      | from_entries),
    sums: ($withcat
      | group_by(.src)
      | map({key: .[0].src,
             value: (group_by(.cat)
               | map({cat: .[0].cat,
                      down: (map(.down) | add // 0),
                      up: (map(.up) | add // 0)})
               | sort_by(-.down))})
      | from_entries)
  }
