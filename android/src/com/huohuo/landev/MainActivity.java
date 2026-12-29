package com.huohuo.landev;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    // 首次运行默认只带网关地址；令牌必须由用户在「设置」里填写
    // （路由器 /etc/lan-devices/api.env 的 LAND_TOKEN），源码里不保存任何令牌
    static final String DEF_HOST = "192.168.3.1";
    static final String DEF_TOKEN = "";

    SharedPreferences sp;
    Handler ui = new Handler(Looper.getMainLooper());

    boolean dark;
    int cBg, cCard, cText, cSub, cAccent, cGreen, cDivider, cChip;

    LinearLayout root, listBox, topBar;
    ScrollView listScroll;
    TextView hint, tabDev, tabSum, btnRefresh;
    Spinner spinDev, spinDays;

    JSONArray devices = new JSONArray();
    JSONObject lastResp = null;
    String tab = "dev";
    volatile boolean loading = false;
    int reqSeq = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("landev", MODE_PRIVATE);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        colors();
        tick = new Runnable() {
            public void run() {
                if (!visible) return;
                if ("dev".equals(tab)) loadDevices(false);
                ui.postDelayed(this, 5000);
            }
        };
        buildUi();
        loadDevices(false);
    }

    void colors() {
        if (dark) {
            cBg = 0xFF101214; cCard = 0xFF1B1F22; cText = 0xFFEDEFF1; cSub = 0xFF9AA4AE;
            cAccent = 0xFF5B9DFF; cGreen = 0xFF4CD07D; cDivider = 0xFF2A3035; cChip = 0xFF262C31;
        } else {
            cBg = 0xFFF2F4F7; cCard = 0xFFFFFFFF; cText = 0xFF15191D; cSub = 0xFF68737D;
            cAccent = 0xFF2F6BFF; cGreen = 0xFF12A150; cDivider = 0xFFE6EAEF; cChip = 0xFFEDF1F6;
        }
    }

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    TextView tv(String s, float sizeSp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        return t;
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(cBg);

        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(18), dp(14), dp(12), dp(6));
        TextView title = tv("局域网设备", 19, cText);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(title, tlp);

        btnRefresh = tv("刷新", 14, cAccent);
        btnRefresh.setPadding(dp(10), dp(8), dp(10), dp(8));
        btnRefresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                loadDevices(true);
            }
        });
        topBar.addView(btnRefresh);

        TextView btnSet = tv("设置", 14, cSub);
        btnSet.setPadding(dp(10), dp(8), dp(4), dp(8));
        btnSet.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showSettings();
            }
        });
        topBar.addView(btnSet);
        root.addView(topBar);

        // 分段控件
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(round(cChip, 10));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.leftMargin = dp(16);
        segLp.rightMargin = dp(16);
        segLp.bottomMargin = dp(4);
        tabDev = tv("设备", 13, cText);
        tabDev.setGravity(Gravity.CENTER);
        tabDev.setPadding(0, dp(9), 0, dp(9));
        tabSum = tv("按天汇总", 13, cSub);
        tabSum.setGravity(Gravity.CENTER);
        tabSum.setPadding(0, dp(9), 0, dp(9));
        seg.addView(tabDev, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(tabSum, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabDev.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                switchTab("dev");
            }
        });
        tabSum.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                switchTab("sum");
            }
        });
        root.addView(seg, segLp);

        hint = tv("读取中…", 11, cSub);
        hint.setPadding(dp(20), dp(8), dp(20), dp(2));
        root.addView(hint);

        listScroll = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(8), dp(4), dp(8), dp(28));
        listScroll.addView(listBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(listScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    void switchTab(String t) {
        tab = t;
        if ("dev".equals(t)) {
            tabDev.setTextColor(cText);
            tabDev.setTypeface(null, android.graphics.Typeface.BOLD);
            tabSum.setTextColor(cSub);
            tabSum.setTypeface(null, android.graphics.Typeface.NORMAL);
        } else {
            tabSum.setTextColor(cText);
            tabSum.setTypeface(null, android.graphics.Typeface.BOLD);
            tabDev.setTextColor(cSub);
            tabDev.setTypeface(null, android.graphics.Typeface.NORMAL);
        }
        if ("dev".equals(t)) {
            renderDevices();
        } else {
            renderSummary();
        }
    }

    // ---------- 网络 ----------

    String base() {
        String h = sp.getString("host", DEF_HOST);
        if (h == null || h.trim().length() == 0) h = DEF_HOST;
        h = h.trim();
        if (h.startsWith("http://")) h = h.substring(7);
        if (h.startsWith("https://")) h = h.substring(8);
        if (h.endsWith("/")) h = h.substring(0, h.length() - 1);
        return "http://" + h + "/cgi-bin/landev.cgi";
    }

    String api(String query) {
        String token = sp.getString("token", DEF_TOKEN);
        String url = base() + "?t=" + token + "&" + query;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(12000);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) throw new RuntimeException("HTTP " + code);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            if (c != null) c.disconnect();
        }
    }

    void loadDevices(final boolean manual) {
        if (loading && !manual) return;
        loading = true;
        final int seq = ++reqSeq;
        hint.setText("读取中…");
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                JSONObject obj = null;
                try {
                    obj = new JSONObject(api("what=devices"));
                    if (obj.has("error")) err = obj.optString("error");
                } catch (final Exception e) {
                    err = e.getMessage();
                }
                final String fErr = err;
                final JSONObject fObj = obj;
                ui.post(new Runnable() {
                    public void run() {
                        loading = false;
                        if (seq != reqSeq) return;
                        if (fErr != null || fObj == null) {
                            hint.setText("连接失败：" + (fErr == null ? "无响应" : fErr)
                                    + "  ·  点右上角“设置”检查地址与令牌");
                            hint.setTextColor(0xFFE5484D);
                            return;
                        }
                        hint.setTextColor(cSub);
                        lastResp = fObj;
                        devices = fObj.optJSONArray("devices");
                        if (devices == null) devices = new JSONArray();
                        long ts = fObj.optLong("ts", 0);
                        String when = ts > 0 ? new java.text.SimpleDateFormat("HH:mm:ss",
                                Locale.getDefault()).format(new java.util.Date(ts * 1000)) : "-";
                        hint.setText("扫描 " + when + " · 共 " + devices.length() + " 台 · 每 5 秒自动刷新");
                        if ("dev".equals(tab)) renderDevices();
                        else renderSummary();
                    }
                });
            }
        }).start();
    }

    // ---------- 设备列表 ----------

    String s(JSONObject o, String k) {
        String v = o.optString(k, "");
        return v == null ? "" : v.trim();
    }

    String fmt(long v) {
        if (v < 0) v = 0;
        if (v < 1024) return v + " B";
        if (v < 1024L * 1024) return String.format(Locale.US, "%.1f KB", v / 1024.0);
        if (v < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", v / 1048576.0);
        return String.format(Locale.US, "%.2f GB", v / 1073741824.0);
    }

    String fmtSpeed(long bps) {
        if (bps < 1024) return bps + " B/s";
        if (bps < 1048576) return String.format(Locale.US, "%.0f KB/s", bps / 1024.0);
        return String.format(Locale.US, "%.1f MB/s", bps / 1048576.0);
    }

    String nameOf(JSONObject d) {
        String h = s(d, "host");
        if (h.length() == 0 || "-".equals(h)) return s(d, "ip");
        return h;
    }

    void renderDevices() {
        final int sy = listScroll == null ? 0 : listScroll.getScrollY();
        listBox.removeAllViews();
        if (devices.length() == 0) {
            TextView t = tv("还没有设备数据，稍等片刻或点“刷新”。", 13, cSub);
            t.setPadding(dp(12), dp(20), dp(12), dp(20));
            listBox.addView(t);
            return;
        }
        List<JSONObject> arr = new ArrayList<JSONObject>();
        for (int i = 0; i < devices.length(); i++) {
            JSONObject o = devices.optJSONObject(i);
            if (o != null) arr.add(o);
        }
        java.util.Collections.sort(arr, new java.util.Comparator<JSONObject>() {
            public int compare(JSONObject a, JSONObject b) {
                int oa = a.optInt("online", 0), ob = b.optInt("online", 0);
                if (oa != ob) return ob - oa;
                return ipKey(a).compareTo(ipKey(b));
            }
        });
        for (int i = 0; i < arr.size(); i++) listBox.addView(deviceCard(arr.get(i)));
        if (listScroll != null && sy > 0) {
            listScroll.post(new Runnable() {
                public void run() {
                    listScroll.scrollTo(0, sy);
                }
            });
        }
    }

    String ipKey(JSONObject o) {
        String ip = s(o, "ip");
        String[] p = ip.split("\\.");
        try {
            return String.format(Locale.US, "%03d.%03d.%03d.%03d",
                    Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        } catch (Exception e) {
            return ip;
        }
    }

    View deviceCard(final JSONObject d) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(cCard, 14));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        card.setLayoutParams(lp);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        TextView nm = tv(nameOf(d), 15, cText);
        nm.setTypeface(nm.getTypeface(), android.graphics.Typeface.BOLD);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row1.addView(nm, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        boolean on = d.optInt("online", 0) == 1;
        TextView st = tv(on ? "● 在线" : "○ 离线", 11, on ? cGreen : cSub);
        row1.addView(st);
        card.addView(row1);

        String brand = s(d, "brand"), type = s(d, "type"), model = s(d, "model");
        StringBuilder meta = new StringBuilder();
        if (brand.length() > 0) meta.append(brand);
        if (type.length() > 0 && !"未知".equals(type)) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(type);
        }
        if (model.length() > 0) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(model);
        }
        if (meta.length() == 0) meta.append("厂商未识别");
        TextView sub = tv(meta.toString(), 11.5f, cSub);
        sub.setPadding(0, dp(3), 0, 0);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(sub);

        TextView ipmac = tv(s(d, "ip") + "   " + s(d, "mac"), 10.5f, cSub);
        ipmac.setPadding(0, dp(2), 0, dp(7));
        card.addView(ipmac);

        JSONObject rate = d.optJSONObject("rate");
        JSONObject total = d.optJSONObject("total");
        long rt = rate == null ? 0 : rate.optLong("rxrate", 0);
        long ru = rate == null ? 0 : rate.optLong("txrate", 0);
        long tt = total == null ? 0 : total.optLong("rx", 0);
        long tu = total == null ? 0 : total.optLong("tx", 0);
        if (tt == 0 && rate != null) { tt = rate.optLong("rx", 0); tu = rate.optLong("tx", 0); }
        long dnsb = d.optLong("dnsbytes", 0);

        LinearLayout row3 = new LinearLayout(this);
        row3.setOrientation(LinearLayout.HORIZONTAL);
        row3.setGravity(Gravity.CENTER_VERTICAL);
        TextView live = tv("↓ " + fmtSpeed(rt) + "   ↑ " + fmtSpeed(ru), 12, cAccent);
        row3.addView(live, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String extra = "累计 " + fmt(tt) + " / " + fmt(tu);
        if (dnsb > 0) extra += "   反查 " + fmt(dnsb);
        row3.addView(tv(extra, 11, cSub));
        card.addView(row3);

        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showDetail(d);
            }
        });
        return card;
    }

    // ---------- 详情 ----------

    void showDetail(final JSONObject d) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView sc = new ScrollView(this);
        sc.setBackground(round(cCard, 18));
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(18));
        sc.addView(box);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tv(nameOf(d), 17, cText);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        head.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = tv("关闭", 13, cAccent);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        head.addView(close);
        box.addView(head);

        box.addView(tv(s(d, "ip") + " · " + s(d, "mac"), 11, cSub));
        StringBuilder meta = new StringBuilder();
        if (s(d, "brand").length() > 0) meta.append(s(d, "brand"));
        if (s(d, "type").length() > 0) meta.append(" · ").append(s(d, "type"));
        if (s(d, "model").length() > 0) meta.append(" · ").append(s(d, "model"));
        if (meta.length() > 0) box.addView(tv(meta.toString(), 12, cText));
        if (s(d, "ports").length() > 0) box.addView(tv("开放端口 " + s(d, "ports"), 11, cSub));
        JSONObject rate = d.optJSONObject("rate");
        if (rate != null) {
            box.addView(tv("实时   ↓ " + fmtSpeed(rate.optLong("rxrate", 0))
                    + "   ↑ " + fmtSpeed(rate.optLong("txrate", 0)), 12, cAccent));
        }

        final TextView loading = tv("正在读取该设备的域名明细…", 12, cSub);
        loading.setPadding(0, dp(14), 0, 0);
        box.addView(loading);

        dlg.setContentView(sc);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams p = w.getAttributes();
            p.width = WindowManager.LayoutParams.MATCH_PARENT;
            p.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(p);
        }
        dlg.show();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }

        new Thread(new Runnable() {
            public void run() {
                String err = null;
                JSONObject o = null;
                try {
                    o = new JSONObject(api("what=detail&ip=" + s(d, "ip")));
                    if (o.has("error")) err = o.optString("error");
                } catch (final Exception e) {
                    err = e.getMessage();
                }
                final String fErr = err;
                final JSONObject fo = o;
                ui.post(new Runnable() {
                    public void run() {
                        box.removeView(loading);
                        if (fErr != null || fo == null) {
                            box.addView(tv("明细读取失败：" + fErr, 12, 0xFFE5484D));
                            return;
                        }
                        JSONObject total = fo.optJSONObject("total");
                        long tt = total == null ? 0 : total.optLong("rx", 0);
                        long tu = total == null ? 0 : total.optLong("tx", 0);
                        if (tt > 0 || tu > 0) {
                            box.addView(tv("累计   ↓ " + fmt(tt) + "   ↑ " + fmt(tu), 12, cText));
                        }
                        long dnsTotal = fo.optLong("dns_total", 0);
                        if (dnsTotal > 0) {
                            box.addView(tv("未经代理流量（DNS 反查）合计 " + fmt(dnsTotal), 12,
                                    cSub));
                        }
                        section(box, "代理流量 · 分类");
                        JSONArray cats = fo.optJSONArray("cats");
                        if (cats == null || cats.length() == 0) {
                            box.addView(tv("无代理流量记录", 11, cSub));
                        } else {
                            long sum = 0;
                            for (int i = 0; i < cats.length(); i++) {
                                JSONObject c = cats.optJSONObject(i);
                                if (c != null) sum += c.optLong("down", 0) + c.optLong("up", 0);
                            }
                            for (int i = 0; i < cats.length(); i++) {
                                JSONObject c = cats.optJSONObject(i);
                                if (c == null) continue;
                                long dd = c.optLong("down", 0), uu = c.optLong("up", 0);
                                int pct = sum > 0 ? (int) Math.round((dd + uu) * 100.0 / sum) : 0;
                                box.addView(barRow(c.optString("cat"), fmt(dd) + " / " + fmt(uu),
                                        pct));
                            }
                        }

                        section(box, "代理流量 · 域名明细");
                        JSONArray clash = fo.optJSONArray("clash");
                        if (clash == null || clash.length() == 0) {
                            box.addView(tv("无（该设备流量未经过代理）", 11, cSub));
                        } else {
                            for (int i = 0; i < clash.length() && i < 40; i++) {
                                JSONObject c = clash.optJSONObject(i);
                                if (c == null) continue;
                                box.addView(hostRow(c.optString("host"),
                                        c.optLong("down", 0), c.optLong("up", 0)));
                            }
                        }

                        section(box, "直连 / 内网 / IPv6 · 对端明细");
                        JSONArray dns = fo.optJSONArray("dns");
                        if (dns == null || dns.length() == 0) {
                            box.addView(tv("无记录", 11, cSub));
                        } else {
                            for (int i = 0; i < dns.length() && i < 40; i++) {
                                JSONObject c = dns.optJSONObject(i);
                                if (c == null) continue;
                                box.addView(hostRow(c.optString("host"),
                                        c.optLong("down", 0), c.optLong("up", 0)));
                            }
                        }
                    }
                });
            }
        }).start();
    }

    void section(LinearLayout box, String title) {
        View div = new View(this);
        div.setBackgroundColor(cDivider);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dlp.topMargin = dp(14);
        dlp.bottomMargin = dp(8);
        box.addView(div, dlp);
        TextView t = tv(title, 12, cSub);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        box.addView(t);
    }

    View hostRow(String host, long down, long up) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(4));
        TextView h = tv(host, 11.5f, cText);
        h.setSingleLine(true);
        h.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        r.addView(h, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(tv("↓ " + fmt(down) + "  ↑ " + fmt(up), 10.5f, cSub));
        return r;
    }

    View barRow(String cat, String val, int pct) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(0, dp(4), 0, dp(5));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(tv(cat, 11.5f, cText), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(tv(val + "   " + pct + "%", 10.5f, cSub));
        r.addView(top);
        LinearLayout track = new LinearLayout(this);
        track.setBackground(round(cChip, 3));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(5));
        tlp.topMargin = dp(4);
        r.addView(track, tlp);
        View fill = new View(this);
        fill.setBackground(round(cAccent, 3));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, dp(5),
                Math.max(0.02f, pct / 100f));
        track.addView(fill, flp);
        return r;
    }

    // ---------- 按天汇总 ----------

    void renderSummary() {
        listBox.removeAllViews();
        LinearLayout ctl = new LinearLayout(this);
        ctl.setOrientation(LinearLayout.HORIZONTAL);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        ctl.setPadding(dp(6), dp(4), dp(6), dp(8));

        spinDev = new Spinner(this);
        List<String> names = new ArrayList<String>();
        List<String> ips = new ArrayList<String>();
        for (int i = 0; i < devices.length(); i++) {
            JSONObject o = devices.optJSONObject(i);
            if (o == null) continue;
            names.add(nameOf(o));
            ips.add(s(o, "ip"));
        }
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item, names);
        spinDev.setAdapter(ad);
        ctl.addView(spinDev, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));

        spinDays = new Spinner(this);
        ArrayAdapter<String> da = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"30 天", "60 天", "90 天"});
        spinDays.setAdapter(da);
        ctl.addView(spinDays, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        listBox.addView(ctl);

        final LinearLayout out = new LinearLayout(this);
        out.setOrientation(LinearLayout.VERTICAL);
        listBox.addView(out);

        final List<String> fip = ips;
        AdapterView.OnItemSelectedListener lis = new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos < fip.size()) loadDaily(fip.get(pos), out);
            }

            public void onNothingSelected(AdapterView<?> p) {
            }
        };
        spinDev.setOnItemSelectedListener(lis);
        spinDays.setOnItemSelectedListener(lis);
        if (fip.size() > 0) loadDaily(fip.get(0), out);
        else out.addView(tv("没有设备数据", 12, cSub));
    }

    int daysSel() {
        int p = spinDays == null ? 0 : spinDays.getSelectedItemPosition();
        return p == 1 ? 60 : (p == 2 ? 90 : 30);
    }

    void loadDaily(final String ip, final LinearLayout out) {
        out.removeAllViews();
        out.addView(tv("读取中…", 12, cSub));
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                JSONObject o = null;
                try {
                    o = new JSONObject(api("what=daily&days=" + daysSel() + "&ip=" + ip));
                    if (o.has("error")) err = o.optString("error");
                } catch (final Exception e) {
                    err = e.getMessage();
                }
                final String fErr = err;
                final JSONObject fo = o;
                ui.post(new Runnable() {
                    public void run() {
                        out.removeAllViews();
                        if (fErr != null || fo == null) {
                            out.addView(tv("读取失败：" + fErr, 12, 0xFFE5484D));
                            return;
                        }
                        JSONArray days = fo.optJSONArray("days");
                        JSONArray cats = fo.optJSONArray("cats");
                        int limit = daysSel();
                        if (days == null || days.length() == 0) {
                            out.addView(tv("还没有按天数据。每天 00:00 结算一次，第二天起可见。",
                                    12, cSub));
                            return;
                        }
                        List<JSONObject> rows = new ArrayList<JSONObject>();
                        for (int i = days.length() - 1; i >= 0 && rows.size() < limit; i--) {
                            JSONObject d = days.optJSONObject(i);
                            if (d != null) rows.add(d);
                        }
                        long sumD = 0, sumU = 0;
                        for (int i = 0; i < rows.size(); i++) {
                            sumD += rows.get(i).optLong("down", 0);
                            sumU += rows.get(i).optLong("up", 0);
                        }
                        LinearLayout tot = new LinearLayout(MainActivity.this);
                        tot.setOrientation(LinearLayout.HORIZONTAL);
                        tot.setPadding(dp(10), dp(8), dp(10), dp(10));
                        tot.addView(tv("最近 " + rows.size() + " 天合计", 12, cSub),
                                new LinearLayout.LayoutParams(0,
                                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        tot.addView(tv("↓ " + fmt(sumD) + "   ↑ " + fmt(sumU), 12, cText));
                        out.addView(tot);

                        for (int i = 0; i < rows.size(); i++) {
                            JSONObject d = rows.get(i);
                            LinearLayout r = new LinearLayout(MainActivity.this);
                            r.setOrientation(LinearLayout.HORIZONTAL);
                            r.setGravity(Gravity.CENTER_VERTICAL);
                            r.setBackground(round(cCard, 10));
                            r.setPadding(dp(12), dp(10), dp(12), dp(10));
                            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT);
                            rlp.bottomMargin = dp(6);
                            r.setLayoutParams(rlp);
                            r.addView(tv(d.optString("date"), 12, cText),
                                    new LinearLayout.LayoutParams(0,
                                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                            r.addView(tv("↓ " + fmt(d.optLong("down", 0)) + "   ↑ "
                                    + fmt(d.optLong("up", 0)), 11, cSub));
                            out.addView(r);
                        }

                        if (cats != null && cats.length() > 0) {
                            out.addView(tv("按类别（全部天数）", 12, cSub));
                            java.util.HashMap<String, long[]> agg = new java.util.HashMap<String, long[]>();
                            for (int i = 0; i < cats.length(); i++) {
                                JSONObject c = cats.optJSONObject(i);
                                if (c == null) continue;
                                String k = c.optString("cat");
                                long[] v = agg.get(k);
                                if (v == null) { v = new long[]{0, 0}; agg.put(k, v); }
                                v[0] += c.optLong("down", 0);
                                v[1] += c.optLong("up", 0);
                            }
                            long tot2 = 0;
                            for (long[] v : agg.values()) tot2 += v[0] + v[1];
                            for (java.util.Map.Entry<String, long[]> e : agg.entrySet()) {
                                long[] v = e.getValue();
                                int pct = tot2 > 0 ? (int) Math.round((v[0] + v[1]) * 100.0 / tot2) : 0;
                                out.addView(barRow(e.getKey(), fmt(v[0]) + " / " + fmt(v[1]), pct));
                            }
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- 设置 ----------

    void showSettings() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(round(cCard, 18));
        box.setPadding(dp(20), dp(18), dp(20), dp(16));

        TextView t = tv("连接设置", 16, cText);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        box.addView(t);

        box.addView(tv("路由器地址（可带端口）", 11, cSub));
        final EditText etHost = new EditText(this);
        etHost.setText(sp.getString("host", DEF_HOST));
        etHost.setSingleLine(true);
        etHost.setTextSize(13);
        etHost.setTextColor(cText);
        etHost.setInputType(InputType.TYPE_CLASS_TEXT);
        box.addView(etHost);

        box.addView(tv("访问令牌", 11, cSub));
        final EditText etToken = new EditText(this);
        etToken.setText(sp.getString("token", DEF_TOKEN));
        etToken.setSingleLine(true);
        etToken.setTextSize(13);
        etToken.setTextColor(cText);
        box.addView(etToken);

        TextView tip = tv("令牌在路由器 /etc/lan-devices/api.env 的 LAND_TOKEN，"
                + "或用 lan-devices token 查看。", 10.5f, cSub);
        tip.setPadding(0, dp(6), 0, dp(10));
        box.addView(tip);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        TextView cancel = tv("取消", 13, cSub);
        cancel.setPadding(dp(14), dp(8), dp(14), dp(8));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        TextView save = tv("保存并刷新", 13, cAccent);
        save.setPadding(dp(14), dp(8), dp(4), dp(8));
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String h = etHost.getText().toString().trim();
                String k = etToken.getText().toString().trim();
                sp.edit().putString("host", h.length() == 0 ? DEF_HOST : h)
                        .putString("token", k).apply();
                dlg.dismiss();
                loadDevices(true);
            }
        });
        btns.addView(cancel);
        btns.addView(save);
        box.addView(btns);

        dlg.setContentView(box);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }
        dlg.show();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    // ---------- 生命周期 ----------

    boolean visible = false;
    Runnable tick;

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 5000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        visible = false;
        ui.removeCallbacks(tick);
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
