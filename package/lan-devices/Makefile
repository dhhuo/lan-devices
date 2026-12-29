#
# 局域网设备管理（LAN devices）OpenWrt 安装包
#
# 纯脚本 + LuCI JS 视图，架构无关（all），可在 OpenWrt 23.05 / 24.10（ipk）
# 与 25.12 / SNAPSHOT（apk）上编译安装。
#
# 依赖：jq、curl（官方源）；LuCI 页面需要 luci-base（条件依赖，未装 LuCI 也能装本包）
#

include $(TOPDIR)/rules.mk

PKG_NAME:=lan-devices
PKG_VERSION:=$(shell cat $(CURDIR)/src/VERSION 2>/dev/null || echo 1.0.0)
PKG_RELEASE:=1
PKG_LICENSE:=Apache-2.0
PKG_MAINTAINER:=huohuo

include $(INCLUDE_DIR)/package.mk

define Package/lan-devices
  SECTION:=net
  CATEGORY:=Network
  TITLE:=LAN device inventory, live traffic and per-domain stats
  # 运行时需要 jq、curl（官方源 / 多数固件已自带）。
  # 这里不写进 DEPENDS：DEPENDS 会要求构建机先把依赖编出来，
  # 而 SDK 里 curl 依赖 libopenssl 等库，纯脚本包不该为此拖一长串编译。
  # 安装前请先 opkg update && opkg install jq curl。
  DEPENDS:=
  PKGARCH:=all
  URL:=https://github.com/dhhuo/lan-devices
endef

define Package/lan-devices/description
  Collect LAN device inventory (vendor, hostname, open ports, SSDP),
  live/cumulative per-device traffic from conntrack, per-device domain
  stats from the Clash API, and daily rollups kept for 90 days.
  Ships a LuCI page at Status -> LAN devices and a small read-only CGI API.
endef

define Build/Prepare
	mkdir -p $(PKG_BUILD_DIR)
	$(CP) ./src/. $(PKG_BUILD_DIR)/
endef

define Build/Compile
endef

define Package/lan-devices/install
	$(INSTALL_DIR) $(1)/usr/sbin
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-devices $(1)/usr/sbin/
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-trafficd $(1)/usr/sbin/
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-hostd $(1)/usr/sbin/
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-dnsd $(1)/usr/sbin/
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-daily $(1)/usr/sbin/
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-ip6map $(1)/usr/sbin/
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/dns-chain-guard $(1)/usr/sbin/

	$(INSTALL_DIR) $(1)/etc/init.d
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-trafficd.init $(1)/etc/init.d/lan-trafficd
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-hostd.init $(1)/etc/init.d/lan-hostd
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/lan-dnsd.init $(1)/etc/init.d/lan-dnsd

	$(INSTALL_DIR) $(1)/etc/lan-devices
	$(INSTALL_DATA) $(PKG_BUILD_DIR)/brand.map $(1)/etc/lan-devices/brand.map
	$(INSTALL_DATA) $(PKG_BUILD_DIR)/lan-hostd.jq $(1)/etc/lan-devices/hosts.jq

	$(INSTALL_DIR) $(1)/usr/lib/lan-devices
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/perf-watch $(1)/usr/lib/lan-devices/perf-watch
	$(INSTALL_DATA) $(PKG_BUILD_DIR)/perf.awk $(1)/usr/lib/lan-devices/perf.awk

	$(INSTALL_DIR) $(1)/www/luci-static/resources/view
	$(INSTALL_DATA) $(PKG_BUILD_DIR)/lan-devices.js $(1)/www/luci-static/resources/view/lan-devices.js

	$(INSTALL_DIR) $(1)/www/cgi-bin
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/landev.cgi $(1)/www/cgi-bin/landev.cgi

	$(INSTALL_DIR) $(1)/usr/share/luci/menu.d
	$(INSTALL_DATA) $(PKG_BUILD_DIR)/luci-app-lan-devices.menu.json $(1)/usr/share/luci/menu.d/luci-app-lan-devices.json

	$(INSTALL_DIR) $(1)/usr/share/rpcd/acl.d
	$(INSTALL_DATA) $(PKG_BUILD_DIR)/luci-app-lan-devices.acl.json $(1)/usr/share/rpcd/acl.d/luci-app-lan-devices.json

	$(INSTALL_DIR) $(1)/etc/uci-defaults
	$(INSTALL_BIN) $(PKG_BUILD_DIR)/99-lan-devices $(1)/etc/uci-defaults/99-lan-devices
endef

define Package/lan-devices/conffiles
/etc/lan-devices/brand.map
endef

$(eval $(call BuildPackage,lan-devices))
