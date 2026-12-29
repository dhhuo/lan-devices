'use strict';
'require view';
'require fs';
'require ui';

function clip(s, n) {
	s = s || '';
	return s.length > n ? s.slice(0, n - 1) + '…' : s;
}

function fmtBytes(n) {
	n = Number(n) || 0;
	if (n < 1024) return n + ' B';
	if (n < 1048576) return (n / 1024).toFixed(1) + ' KB';
	if (n < 1073741824) return (n / 1048576).toFixed(1) + ' MB';
	return (n / 1073741824).toFixed(2) + ' GB';
}

function fmtRate(bps) {
	bps = Number(bps) || 0;
	if (bps < 1000) return '—';
	if (bps < 1048576) return (bps / 1000).toFixed(0) + ' Kbps';
	return (bps / 1048576).toFixed(2) + ' Mbps';
}

function lastSeen(ts) {
	if (!ts) return '';
	var d = new Date(ts * 1000), now = new Date();
	return (now - d) < 3600000
		? d.toLocaleTimeString()
		: d.toLocaleString();
}

var LH_CSS = [
	'.lh-wrap{overflow-x:auto;-webkit-overflow-scrolling:touch}',
	'.lh-wrap .lh-table{min-width:100%}',
	'.lh-table th{background:#f7f9fb;color:#455a64;font-weight:600;border-bottom:1px solid #e6eaee;padding:8px 7px}',
	'.lh-table td{padding:7px 7px}',
	'.lh-table tbody tr:hover{background:#f5f9ff}',
	'.lh-table td{border-bottom:1px solid #f3f5f7}',
	'.lh-num{font-variant-numeric:tabular-nums}',
	'.lh-cards{display:none}',
	'.lh-root.lh-cardmode .lh-wrap{display:none}',
	'.lh-root.lh-cardmode .lh-cards{display:block}',
	'.lh-card{border:1px solid #e3e8ec;border-top:3px solid #e0e6ea;border-radius:10px;margin:0 0 10px;background:#fff;overflow:hidden;box-shadow:0 1px 2px rgba(16,32,48,.05)}',
	'.lh-card.lh-on{border-top-color:#34a853}',
	'.lh-card.lh-off{border-top-color:#cfd8dc}',
	'.lh-card-hd{display:flex;align-items:center;gap:10px;padding:10px 12px;border-bottom:1px solid #f0f0f0}',
	'.lh-card-name{display:flex;align-items:center;gap:6px;flex-wrap:wrap}',
	'.lh-card-sub{color:#777;font-size:85%;margin-top:3px;word-break:break-all}',
	'.lh-card-flow{display:grid;grid-template-columns:1fr 1fr;gap:6px 18px;padding:10px 12px;background:#fafbfc}',
	'.lh-flow-item{display:flex;justify-content:space-between;gap:6px;font-size:90%;font-variant-numeric:tabular-nums}',
	'.lh-flow-item:nth-child(odd){padding-right:14px;border-right:1px solid #eceff1}',
	'.lh-flow-k{color:#888}',
	'.lh-card-ft{display:flex;align-items:center;gap:8px;padding:8px 12px;border-top:1px solid #f0f0f0}',
	'.lh-card-type{flex:1;color:#888;font-size:80%;word-break:normal;overflow-wrap:break-word}',
	'.lh-card-body{display:none;padding:0;background:#fafafa;overflow-x:auto}',
	'.lh-card-arrow{display:inline-block;color:#9aa4ab;font-size:130%;line-height:1;white-space:nowrap;transition:transform .15s}',
	'.lh-card.lh-open .lh-card-arrow{transform:rotate(90deg);color:#1565c0}',
	'.lh-empty{text-align:center;color:#999;padding:20px 0}',
	'.lh-detail-content{overflow-x:auto;padding-bottom:6px}',
	'.lh-detail-content table{min-width:520px}',
	'.lh-stamp-mini{display:none}',
	'.lh-stat{color:#667788;font-size:90%;white-space:nowrap}',
	'.lh-stat b{color:#263238;font-size:110%}',
	'.lh-panel{margin-top:26px;padding:14px 16px;background:#fff;border:1px solid #eceff1;border-radius:12px}',
	'.lh-panel h3{margin:0 0 6px!important}',
	'.lh-dot{display:inline-block;width:7px;height:7px;border-radius:50%;vertical-align:middle;margin-right:4px}',
	'@media (max-width:1099px){.lh-col-opt{display:none!important}}',
	'@media (max-width:700px){.lh-toolbar{gap:8px!important}.lh-table{font-size:92%}.lh-stamp-full{display:none}.lh-stamp-mini{display:inline}.lh-panel{padding:10px 12px;margin-top:18px}.lh-card-hd{padding:8px 12px}.lh-card-flow{padding:8px 12px}.lh-card-ft{padding:6px 12px}}'
].join('\n');

var CATCOLOR = {
	'视频': '#e53935', '音乐': '#8e24aa', '聊天': '#1e88e5', '社交': '#00897b',
	'购物': '#fb8c00', '游戏': '#5e35b1', '办公': '#3949ab', '系统服务': '#546e7a',
	'开发': '#00acc1', '广告统计': '#9e9e9e', '未识别IP': '#bdbdbd', '其他': '#cfd8dc'
};

function catBar(sums, total) {
	var segs = [], legend = [];

	(sums || []).forEach(function(s) {
		var pct = total > 0 ? (Number(s.down) || 0) / total * 100 : 0;
		if (pct <= 0) return;

		segs.push(E('div', {
			style: 'width:' + pct.toFixed(1) + '%;background:' + (CATCOLOR[s.cat] || '#cfd8dc'),
			title: s.cat + ' ' + fmtBytes(s.down) + '（' + pct.toFixed(0) + '%）'
		}));
		legend.push(s.cat + ' ' + pct.toFixed(0) + '%（' + fmtBytes(s.down) + '）');
	});

	if (!segs.length) return null;

	return E([], [
		E('div', {
			style: 'display:flex;height:10px;border-radius:5px;overflow:hidden;margin:8px 10px 4px;background:#eee'
		}, segs),
		E('div', { style: 'padding:0 10px 6px;font-size:85%;color:#666' }, [ legend.join('　·　') ])
	]);
}

return view.extend({
	exec: function(args) {
		return fs.exec('/usr/sbin/lan-devices', args).then(function(r) {
			return r.stdout || '';
		}).catch(function() {
			return '';
		});
	},

	loadData: function() {
		var that = this;

		return Promise.all([
			that.exec([ 'json' ]),
			that.exec([ 'traffic' ]),
			that.exec([ 'hosts' ]),
			that.exec([ 'daily' ]),
			that.exec([ 'dns' ])
		]);
	},

	renderDaily: function() {
		var that = this;
		var ip = that.dailySel.value;
		var n = Number(that.dailyRange.value) || 30;
		var dev = (((that.dailyData || {}).devices) || {})[ip] || {};
		var days = Object.keys(dev).sort().reverse().slice(0, n);
		var box = that.dailyBox;

		box.innerHTML = '';

		if (!ip) {
			box.appendChild(E('p', { style: 'color:#999' }, [ '暂无设备' ]));
			return;
		}

		if (!days.length) {
			box.appendChild(E('p', { style: 'color:#999' }, [
				'该设备还没有按天记录。每天 00:00 后结算一次，第二天开始就有数据。'
			]));
			return;
		}

		var sumDown = 0, sumUp = 0;
		days.forEach(function(d) {
			sumDown += Number(dev[d].down) || 0;
			sumUp += Number(dev[d].up) || 0;
		});

		var rows = days.map(function(d) {
			var v = dev[d] || {}, cats = v.cats || {};
			var parts = Object.keys(cats)
				.sort(function(a, b) { return (Number(cats[b].down) || 0) - (Number(cats[a].down) || 0); })
				.filter(function(c) { return Number(cats[c].down) > 0; })
				.map(function(c) { return c + ' ' + fmtBytes(cats[c].down); });

			return E('tr', {}, [
				E('td', { style: 'white-space:nowrap' }, [ d ]),
				E('td', { style: 'text-align:right' }, [ fmtBytes(v.down) ]),
				E('td', { style: 'text-align:right' }, [ fmtBytes(v.up) ]),
				E('td', { style: 'font-size:80%;color:#666' }, [ parts.join(' / ') || '—' ])
			]);
		});

		box.appendChild(E([], [
			E('div', { style: 'padding:6px 0;font-size:90%;color:#555' }, [
				'近 ' + days.length + ' 天合计：下载 ' + fmtBytes(sumDown) + ' / 上传 ' + fmtBytes(sumUp)
			]),
			E('table', { class: 'table' }, [
				E('thead', {}, [ E('tr', {}, [
					E('th', {}, [ '日期' ]),
					E('th', { style: 'text-align:right' }, [ '下载' ]),
					E('th', { style: 'text-align:right' }, [ '上传' ]),
					E('th', {}, [ '类别构成' ])
				]) ]),
				E('tbody', {}, rows)
			])
		]));
	},

	detailBody: function(ip) {
		var hosts = (this.hostsData && this.hostsData.devices && this.hostsData.devices[ip]) || [];
		var dnsRows = (this.dnsData && this.dnsData.devices && this.dnsData.devices[ip]) || [];

		if (!hosts.length && !dnsRows.length)
			return E('div', { style: 'padding:10px;color:#888' }, [
				'暂无流量明细。数据有两个来源：Clash 连接记录（经代理的域名）与 dnsmasq 查询日志（直连 / IPv6 / 内网）。设备空闲时为空。'
			]);

		var out = [];

		if (hosts.length) {
			var totalDown = 0, totalUp = 0;
			hosts.forEach(function(h) { totalDown += Number(h.down) || 0; totalUp += Number(h.up) || 0; });

			var rows = hosts.map(function(h) {
				var chain = (h.policy || '').split('>');
				var gw = (chain.length && chain[0]) ? chain[0] : '';
				if (gw === 'DIRECT') gw = '直连';
				if (!gw) gw = '直连';
				var cat = h.cat || '';

				return E('tr', {}, [
					E('td', { style: 'font-size:85%;word-break:break-all' }, [ h.host ]),
					E('td', { style: 'text-align:right;font-size:85%' }, [ fmtBytes(h.down) ]),
					E('td', { style: 'text-align:right;font-size:85%' }, [ fmtBytes(h.up) ]),
					E('td', { style: 'font-size:80%' }, [
						cat ? E('span', { style: 'color:' + (CATCOLOR[cat] || '#666') + ';font-weight:600' }, [ cat ]) : '—'
					]),
					E('td', { style: 'font-size:80%;color:#666' }, [ clip(gw, 18) ]),
					E('td', { style: 'font-size:80%;color:#666;white-space:nowrap' }, [ lastSeen(h.last) ])
				]);
			});

			out.push(E('div', { style: 'padding:6px 10px;color:#555;font-size:90%' }, [
				'经代理的域名流量：下载 ' + fmtBytes(totalDown) + ' / 上传 ' + fmtBytes(totalUp)
			]));

			var bar = catBar((this.hostsData.sums || {})[ip], totalDown);
			if (bar) out.push(bar);

			out.push(E('table', { class: 'table', style: 'margin:0' }, [
				E('thead', {}, [ E('tr', {}, [
					E('th', {}, [ '域名' ]),
					E('th', { style: 'text-align:right' }, [ '下载' ]),
					E('th', { style: 'text-align:right' }, [ '上传' ]),
					E('th', {}, [ '类别' ]),
					E('th', {}, [ '出口' ]),
					E('th', {}, [ '最近访问' ])
				]) ]),
				E('tbody', {}, rows)
			]));
		}

		if (dnsRows.length) {
			var sorted = dnsRows.slice().sort(function(a, b) { return (Number(b.down) || 0) - (Number(a.down) || 0); });
			var dDown = 0, dUp = 0;
			sorted.forEach(function(h) { dDown += Number(h.down) || 0; dUp += Number(h.up) || 0; });

			var LIMIT = 15;
			var drows = sorted.slice(0, LIMIT).map(function(h) {
				var nm = h.host || '';
				var isIp = /^[0-9a-fA-F:.]+$/.test(nm);
				return E('tr', {}, [
					E('td', { style: 'font-size:85%;word-break:break-all;color:' + (isIp ? '#999' : '#333') }, [ nm ]),
					E('td', { style: 'text-align:right;font-size:85%' }, [ fmtBytes(h.down) ]),
					E('td', { style: 'text-align:right;font-size:85%' }, [ fmtBytes(h.up) ]),
					E('td', { style: 'font-size:80%;color:#666;white-space:nowrap' }, [ lastSeen(h.last) ])
				]);
			});

			out.push(E('div', {
				style: 'padding:6px 10px;color:#555;font-size:90%;border-top:1px solid #e0e0e0;margin-top:6px'
			}, [
				'未经代理的流量（DNS 反查）：下载 ' + fmtBytes(dDown) + ' / 上传 ' + fmtBytes(dUp)
					+ ' — 覆盖直连、IPv6 与内网互访'
			]));

			out.push(E('table', { class: 'table', style: 'margin:0' }, [
				E('thead', {}, [ E('tr', {}, [
					E('th', {}, [ '对端域名 / IP' ]),
					E('th', { style: 'text-align:right' }, [ '下载' ]),
					E('th', { style: 'text-align:right' }, [ '上传' ]),
					E('th', {}, [ '最近访问' ])
				]) ]),
				E('tbody', {}, drows)
			]));

			if (sorted.length > LIMIT)
				out.push(E('div', { style: 'padding:4px 10px;color:#999;font-size:85%' }, [
					'另有 ' + (sorted.length - LIMIT) + ' 个对端未列出'
				]));
		}

		return E('div', { class: 'lh-detail-content' }, out);
	},

	headRow: function() {
		var that = this;

		function sh(text, key) {
			var on = (that.sortKey === key);
			var mark = on ? (that.sortDir < 0 ? ' ▼' : ' ▲') : ' ⇅';

			return E('th', {
				style: 'text-align:right;cursor:pointer;white-space:nowrap;user-select:none'
					+ (on ? ';color:#1565c0;background:#eaf3fe' : ''),
				title: '点击按「' + text + '」大小排序：第一下降序，第二下升序，第三下恢复默认',
				click: function(ev) {
					ev.preventDefault();
					that.setSort(key);
				}
			}, [ text + mark ]);
		}

		return E('tr', {}, [
			E('th', {}, [ '名称' ]),
			E('th', {}, [ 'IP' ]),
			E('th', { class: 'lh-col-opt' }, [ 'MAC' ]),
			sh('实时下载', 'rt_d'),
			sh('实时上传', 'rt_u'),
			sh('累计下载', 'cum_d'),
			sh('累计上传', 'cum_u'),
			E('th', { class: 'lh-col-opt' }, [ '类型' ]),
			E('th', {}, [ '状态' ]),
			E('th', { class: 'lh-col-opt' }, [ '品牌' ])
		]);
	},

	setSort: function(key) {
		if (this.sortKey !== key) {
			this.sortKey = key;
			this.sortDir = -1;
		}
		else if (this.sortDir < 0) {
			this.sortDir = 1;
		}
		else {
			this.sortKey = null;
			this.sortDir = -1;
		}

		return this.refresh();
	},

	applyMode: function() {
		var w = window.innerWidth || 1280;

		this.mode = w < 700 ? 'card' : (w < 1100 ? 'mid' : 'wide');

		if (this.root)
			this.root.classList.toggle('lh-cardmode', this.mode === 'card');
	},

	renderList: function(list, traffic) {
		var that = this;

		list = list || [];
		traffic = traffic || {};

		if (that.mode === 'card') {
			that.cards.innerHTML = '';

			if (!list.length) {
				that.cards.appendChild(E('div', { class: 'lh-empty' }, [ '暂无数据，点「立即扫描」' ]));
				return;
			}

			list.forEach(function(d) {
				var card = that.cardOf(d, traffic[d.ip] || {});

				that.cards.appendChild(card);

				if (that.expanded === d.ip)
					that.toggleCardDetail(d.ip, card);
			});

			return;
		}

		that.tbody.innerHTML = '';

		if (!list.length) {
			that.tbody.appendChild(E('tr', {}, [ E('td', { colspan: 10, style: 'text-align:center;color:#999' }, [ '暂无数据，点「立即扫描」' ]) ]));
			return;
		}

		list.forEach(function(d) {
			var t = traffic[d.ip] || {};
			var name = (d.host && d.host !== '-' && d.host !== '*') ? d.host : '—';
			var hostCount = ((that.hostsData.devices || {})[d.ip] || []).length;
			var devSums = (that.hostsData.sums || {})[d.ip] || [];
			var mainCat = (devSums[0] && Number(devSums[0].down) > 0) ? devSums[0].cat : '';

			var row = E('tr', {
				style: 'cursor:pointer',
				title: '点击查看详情' + (hostCount ? '（' + hostCount + ' 个域名）' : ''),
				click: function(ev) {
					if (ev.target && ev.target.closest && (ev.target.closest('.lh-detail') || ev.target.closest('button')))
						return;

					that.toggleDetail(d.ip, row);
				}
			}, [
				E('td', { style: 'white-space:nowrap' }, [
					E('strong', {}, [ name ])
				].concat(mainCat ? [
					E('span', {
						style: 'font-size:72%;color:#fff;background:' + (CATCOLOR[mainCat] || '#999')
							+ ';padding:1px 5px;border-radius:8px;margin-left:5px;vertical-align:middle'
					}, [ mainCat ])
				] : [])),
				E('td', { style: 'white-space:nowrap' }, [ d.ip ]),
				E('td', { class: 'lh-col-opt', style: 'font-family:monospace;font-size:90%' }, [ d.mac ]),
				E('td', { class: 'lh-num', style: 'text-align:right;color:#1565c0' }, [ fmtRate(t.rxrate) ]),
				E('td', { class: 'lh-num', style: 'text-align:right;color:#6a1b9a' }, [ fmtRate(t.txrate) ]),
				E('td', { class: 'lh-num', style: 'text-align:right' }, [ fmtBytes(t.rx) ]),
				E('td', { class: 'lh-num', style: 'text-align:right' }, [ fmtBytes(t.tx) ]),
				E('td', { class: 'lh-col-opt', style: 'white-space:nowrap' }, [ d.type || '—' ]),
				E('td', { style: 'white-space:nowrap' }, [ d.online
					? E('span', { style: 'color:#2e7d32;font-weight:600' }, [
						E('span', { class: 'lh-dot', style: 'background:#2e7d32' }), '在线' ])
					: E('span', { style: 'color:#9aa4ab' }, [
						E('span', { class: 'lh-dot', style: 'background:#c7d0d6' }), '离线' ]) ]),
				E('td', { class: 'lh-col-opt', title: d.brand || '' }, [ clip(d.brand, 18) || '?' ])
			]);

			that.tbody.appendChild(row);

			if (that.expanded === d.ip)
				that.toggleDetail(d.ip, row);
		});
	},

	cardOf: function(d, t) {
		var that = this;
		var name = (d.host && d.host !== '-' && d.host !== '*') ? d.host : '—';
		var hostCount = ((that.hostsData.devices || {})[d.ip] || []).length;
		var devSums = (that.hostsData.sums || {})[d.ip] || [];
		var mainCat = (devSums[0] && Number(devSums[0].down) > 0) ? devSums[0].cat : '';

		var card = E('div', {
			class: 'lh-card ' + (d.online ? 'lh-on' : 'lh-off'),
			style: 'cursor:pointer',
			title: '点击查看详情' + (hostCount ? '（' + hostCount + ' 个域名）' : ''),
			click: function(ev) {
				if (ev.target && ev.target.closest && ev.target.closest('.lh-card-body'))
					return;

				that.toggleCardDetail(d.ip, card);
			}
		}, [
			E('div', { class: 'lh-card-hd' }, [
				E('div', { style: 'flex:1;min-width:0' }, [
					E('div', { class: 'lh-card-name' }, [
						E('strong', { style: 'font-size:105%' }, [ name ])
					].concat(mainCat ? [
						E('span', {
							style: 'font-size:70%;color:#fff;background:' + (CATCOLOR[mainCat] || '#999')
								+ ';padding:1px 6px;border-radius:8px'
						}, [ mainCat ])
					] : [])),
					E('div', { class: 'lh-card-sub' }, [
						E('span', {}, [ d.ip ])
					].concat(d.mac ? [
						E('span', { style: 'color:#aaa;margin-left:8px;font-size:92%' }, [ d.mac ])
					] : []))
				]),
				E('span', {
					style: d.online
						? 'color:#2e7d32;font-weight:600;font-size:88%;white-space:nowrap'
						: 'color:#999;font-size:88%;white-space:nowrap'
				}, [ d.online ? '在线' : '离线' ])
			]),
			E('div', { class: 'lh-card-flow' }, [
				E('div', { class: 'lh-flow-item' }, [
					E('span', { class: 'lh-flow-k' }, [ '实时下载' ]),
					E('span', { style: 'color:#1565c0' }, [ fmtRate(t.rxrate) ])
				]),
				E('div', { class: 'lh-flow-item' }, [
					E('span', { class: 'lh-flow-k' }, [ '实时上传' ]),
					E('span', { style: 'color:#6a1b9a' }, [ fmtRate(t.txrate) ])
				]),
				E('div', { class: 'lh-flow-item' }, [
					E('span', { class: 'lh-flow-k' }, [ '累计下载' ]),
					E('span', { style: 'font-weight:600' }, [ fmtBytes(t.rx) ])
				]),
				E('div', { class: 'lh-flow-item' }, [
					E('span', { class: 'lh-flow-k' }, [ '累计上传' ]),
					E('span', { style: 'font-weight:600' }, [ fmtBytes(t.tx) ])
				])
			]),
			E('div', { class: 'lh-card-ft' }, [
				E('span', { class: 'lh-card-type' }, [
					(d.type || '未知')
				]),
				E('span', { class: 'lh-card-arrow' }, [ '›' ])
			]),
			E('div', { class: 'lh-card-body' })
		]);

		return card;
	},

	toggleCardDetail: function(ip, card) {
		var box = card.querySelector('.lh-card-body');

		if (!box)
			return;

		if (box.firstChild) {
			box.innerHTML = '';
			box.style.display = 'none';
			card.classList.remove('lh-open');

			if (this.expanded === ip)
				this.expanded = null;

			return;
		}

		box.style.display = 'block';
		box.appendChild(this.detailBody(ip));
		card.classList.add('lh-open');
		this.expanded = ip;
	},

	toggleDetail: function(ip, tr) {
		var next = tr.nextSibling;

		if (next && next.classList && next.classList.contains('lh-detail')) {
			next.parentNode.removeChild(next);
			this.expanded = (this.expanded === ip) ? null : this.expanded;
			return;
		}

		var dr = E('tr', { class: 'lh-detail' }, [
			E('td', { colspan: 10, style: 'background:#fafafa;padding:0' }, [ this.detailBody(ip) ])
		]);

		tr.parentNode.insertBefore(dr, tr.nextSibling);
		this.expanded = ip;
	},

	refresh: function() {
		var that = this;

		return that.loadData().then(function(r) {
			var inv = null, tr = null, hd = null, dl = null, dn = null;
			try { inv = JSON.parse(r[0]); } catch (e) {}
			try { tr = JSON.parse(r[1]); } catch (e) {}
			try { hd = JSON.parse(r[2]); } catch (e) {}
			try { dl = JSON.parse(r[3]); } catch (e) {}
			try { dn = JSON.parse(r[4]); } catch (e) {}

			that.hostsData = hd || {};
			that.dnsData = dn || {};
			var traffic = (tr && tr.devices) || {};
			var list = (inv && inv.devices) || [];

			if (that.thead) {
				that.thead.innerHTML = '';
				that.thead.appendChild(that.headRow());
			}

			var sk = that.sortKey, sd = that.sortDir;

			list.sort(function(a, b) {
				var fa = a.ip.split('.').pop() * 1, fb = b.ip.split('.').pop() * 1;

				if (!sk)
					return fa - fb;

				var ta = traffic[a.ip] || {}, tb = traffic[b.ip] || {};
				var va, vb;

				if (sk === 'rt_d') { va = ta.rxrate; vb = tb.rxrate; }
				else if (sk === 'rt_u') { va = ta.txrate; vb = tb.txrate; }
				else if (sk === 'cum_d') { va = ta.rx; vb = tb.rx; }
				else { va = ta.tx; vb = tb.tx; }

				va = Number(va) || 0;
				vb = Number(vb) || 0;

				if (va !== vb)
					return (va - vb) * sd;

				return fa - fb;
			});

			that.lastList = list;
			that.lastTraffic = traffic;
			that.applyMode();
			that.renderList(list, traffic);

			var online = list.filter(function(d) { return d.online; }).length;

			that.statEl.innerHTML = '';
			that.statEl.appendChild(E('span', {}, [ '共 ', E('b', {}, [ String(list.length) ]), ' 台' ]));
			that.statEl.appendChild(E('span', { style: 'color:#2e7d32;margin-left:10px' }, [ '● 在线 ' + online ]));
			that.statEl.appendChild(E('span', { style: 'color:#9aa4ab;margin-left:8px' }, [ '● 离线 ' + (list.length - online) ]));

			var scanTs = (inv && inv.ts) ? new Date(inv.ts * 1000).toLocaleString() : '未扫描';
			var nowTs = new Date().toLocaleTimeString();

			that.stampEl.innerHTML = '';
			that.stampEl.appendChild(E('span', { class: 'lh-stamp-full' }, [ '上次扫描：' + scanTs + '　·　表格刷新：' + nowTs ]));
			that.stampEl.appendChild(E('span', { class: 'lh-stamp-mini' }, [ '刷新 ' + nowTs ]));

			that.dailyData = dl || {};

			if (!that.dailySel.children.length && list.length) {
				list.forEach(function(d) {
					var nm = (d.host && d.host !== '-' && d.host !== '*') ? d.host : d.ip;
					that.dailySel.appendChild(E('option', { value: d.ip }, [ nm + '（' + d.ip + '）' ]));
				});
			}

			if (!that.dailyRendered && list.length) {
				that.dailyRendered = true;
				that.renderDaily();
			}
		});
	},

	scanNow: function() {
		var that = this;

		this.btn.disabled = true;
		this.btn.textContent = '扫描中…';
		ui.addNotification(null, E('p', {}, '正在扫描局域网（约 30-40 秒）'), 'info');

		return this.exec([ 'scan' ]).then(function(out) {
			that.btn.disabled = false;
			that.btn.textContent = '立即扫描';
			return that.refresh().then(function() {
				ui.addNotification(null, E('p', {}, out || '扫描完成'), 'info');
			});
		});
	},

	render: function() {
		var that = this;

		that.hostsData = {};
		that.dnsData = {};
		that.expanded = null;
		that.dailyData = {};
		that.dailyRendered = false;
		that.sortKey = null;
		that.sortDir = -1;
		that.mode = '';
		that.lastList = [];
		that.lastTraffic = {};
		that.tbody = E('tbody', {});
		that.thead = E('thead', {});
		that.tableEl = E('table', { class: 'table lh-table' }, [ that.thead, that.tbody ]);
		that.cards = E('div', { class: 'lh-cards' });
		that.root = null;
		that.dailyBox = E('div', { class: 'lh-dailybox', style: 'overflow-x:auto' });
		that.dailySel = E('select', {
			class: 'cbi-input-select',
			style: 'min-width:180px',
			change: function() { that.renderDaily(); }
		}, []);
		that.dailyRange = E('select', {
			class: 'cbi-input-select',
			change: function() { that.renderDaily(); }
		}, [
			E('option', { value: '30' }, [ '最近 30 天' ]),
			E('option', { value: '60' }, [ '最近 60 天' ]),
			E('option', { value: '90' }, [ '最近 90 天' ])
		]);
		that.stampEl = E('span', { style: 'color:#666;font-size:90%' }, [ '加载中…' ]);
		that.statEl = E('span', { class: 'lh-stat' }, [ '加载中…' ]);
		that.btn = E('button', {
			class: 'cbi-button cbi-button-apply',
			click: function() { that.scanNow(); }
		}, [ '立即扫描' ]);

		window.setInterval(function() { that.refresh(); }, 5000);
		this.refresh();

		window.addEventListener('resize', function() {
			that.applyMode();
			that.renderList(that.lastList, that.lastTraffic);
		});

		that.root = E('div', { class: 'lh-root' }, [
			E('style', {}, [ LH_CSS ]),
			E('h2', { style: 'margin-bottom:8px' }, [ '局域网设备' ]),
			E('div', { class: 'lh-toolbar', style: 'display:flex;gap:10px;align-items:center;margin:10px 0;flex-wrap:wrap' }, [
				that.btn,
				that.statEl,
				that.stampEl
			]),
			E('div', {}, [
				E('div', { class: 'lh-wrap' }, [ that.tableEl ]),
				that.cards
			]),
			E('div', { class: 'lh-panel' }, [
				E('h3', {}, [ '按天汇总' ]),
				E('p', { style: 'color:#666;margin:0 0 10px' }, [
					'每天 00:00 自动结算一次，数据保留 90 天。选设备与时间范围查看每日流量和类别构成。'
				]),
				E('div', { style: 'display:flex;gap:10px;align-items:center;margin-bottom:10px;flex-wrap:wrap' }, [
					that.dailySel,
					that.dailyRange
				]),
				that.dailyBox
			])
		]);

		return that.root;
	},

	handleSaveApply: null,
	handleSave: null,
	handleReset: null
});
