# lan-devices

家庭路由（OpenWrt）上的**局域网设备管理**套件：设备识别、实时/累计流量、按设备的域名流量统计、按天汇总，外加一个 LuCI 页面和一个安卓 App。

纯 shell + LuCI JS，架构无关（`all`），OpenWrt 23.05 / 24.10 出 `.ipk`，25.12 / SNAPSHOT 出 `.apk`。

## 能力

| 组件 | 作用 |
|---|---|
| `lan-devices scan` | 设备清单：OUI 厂商、品牌映射、hostname、HTTP title/Server、SSDP、端口指纹 |
| `lan-trafficd` | 每 5 秒解析 conntrack，出每台设备的实时速率与累计字节（IPv4 + IPv6 映射） |
| `lan-hostd` | 每 5 秒拉 Clash `/connections`，出每台设备的域名流量与 12 类分类 |
| `lan-dnsd` | 解析 dnsmasq 查询日志，补充域名归属 |
| `lan-daily` | 每小时结算前一日，按设备/域名留存 90 天 |
| `lan-ip6map` | 把 IPv6 连接按 MAC 归到对应设备 |
| `dns-chain-guard` | 守护 dnsmasq → Clash DNS 的 nft 重定向链 |
| LuCI 页面 | 状态 → 局域网设备：设备表/卡片、四列排序、整行展开详情、按天汇总 |
| `landev.cgi` | 只读 JSON API（`devices` / `detail` / `daily`），仅内网可访问，需令牌 |

## 安装

### 从 Releases 安装

在 [Releases](https://github.com/dhhuo/lan-devices/releases) 下载对应分支的包：

| 固件分支 | 包管理器 | 文件名 |
|---|---|---|
| 23.05.x | opkg | `lan-devices_1.0.0-1_all.ipk` |
| 24.10.x | opkg | `lan-devices_1.0.0-r1_all.ipk` |
| 25.12 / SNAPSHOT | apk | `lan-devices-1.0.0-r1.apk` |

```sh
# 23.05 / 24.10（opkg）
opkg update && opkg install jq curl        # 先补运行时依赖（多数固件已自带）
opkg install ./lan-devices_1.0.0-1_all.ipk

# 25.12 / SNAPSHOT（apk）
apk add jq curl
apk add --allow-untrusted ./lan-devices-1.0.0-r1.apk
```

安装包不写死依赖，是为了让 CI 只用 SDK 就能打包（否则会连带编译 curl、libopenssl 等一串库）。
运行时需要 `jq`、`curl`；有 LuCI 时装 `luci-base`，页面自动出现在「状态 → 局域网设备」。
缺依赖时首次安装会往系统日志写一条提示。

### 首次配置

安装时 `uci-defaults` 会自动生成 API 令牌、登记 cron、启用三个守护进程。

```sh
# 查看 API 令牌（安卓 App 与 CGI 用）
cat /etc/lan-devices/api.env          # LAND_TOKEN=xxxx

# 立刻扫一轮设备
lan-devices scan

# 看服务状态
/etc/init.d/lan-trafficd status
ls /var/lib/lan-devices/
```

`lan-hostd` 的 Clash secret 从 `/etc/openclash/*.yaml` 的 `secret:` 自动读取，不落配置。

## 安卓 App

`android/` 下是一个不依赖 Gradle 的手工构建工程（`MainActivity.java` + `build-apk.ps1`）。

```powershell
$env:LAND_KS_PASS = '你的签名密码'   # 或用 -KsPass 传入；首次会生成 keystore 并写入本地 .kspass
.\build-apk.ps1
```

App 首次启动只需填三项：路由器地址（默认 `192.168.3.1`）、API 令牌、端口。**源码里不保存任何令牌与密码**。

## 从源码构建安装包

需要一个 OpenWrt SDK（Linux x86_64）：

```sh
sh tools/sync-src.sh                       # 源文件 → package/lan-devices/src
cp -r package/lan-devices <SDK>/package/   # 放进 SDK
cd <SDK> && make defconfig && make package/lan-devices/compile V=s
ls bin/packages/*/base/lan-devices*
```

`.github/workflows/build.yml` 会在每次 push / 打 tag 时，按分支矩阵自动编译：

| OpenWrt 分支 | 产物 |
|---|---|
| 23.05.x | `lan-devices_1.0.0-1_all.ipk` |
| 24.10.x | `lan-devices_1.0.0-r1_all.ipk` |
| SNAPSHOT（25.12+） | `lan-devices-1.0.0-r1.apk` |

打 `v*` tag 时还会把这几个包附到 GitHub Release。

## 目录

```
lan-devices            设备扫描与 JSON 输出（CLI 入口）
lan-trafficd           流量守护（conntrack）
lan-hostd              域名流量守护（Clash API）+ lan-hostd.jq
lan-dnsd               dnsmasq 日志域名归属
lan-daily              按天结算
lan-ip6map             IPv6 → 设备映射
dns-chain-guard        DNS 链路守护
brand.map              OUI 厂商 → 中文品牌
lan-devices.js         LuCI 视图
landev.cgi             只读 API
uci-defaults/          首次安装初始化
package/lan-devices/   OpenWrt 包定义
tools/sync-src.sh      源文件同步（构建前）
android/               安卓 App 源码与构建脚本
```

## 安全说明

仓库里**不含**任何令牌、密码、私钥或真实设备数据：

- API 令牌由安装时随机生成，写入 `/etc/lan-devices/api.env`（600）
- Clash secret 运行时从 OpenClash 配置读取
- 安卓签名密钥与密码只留在本地（`.gitignore` 排除 `*.keystore`、`.kspass`）
- 含真实 MAC/主机名的抓包样例与截图不入库

## License

Apache License 2.0 — 见 [LICENSE](LICENSE)。
