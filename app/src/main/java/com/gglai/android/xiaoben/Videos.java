package com.gglai.android.xiaoben;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.net.URLEncoder;
import java.util.List;

/**
 * 知识点讲解视频位。
 * 目前没有签约的视频源，先提供两种落法：
 * 1) 已人工整理好抖音链接的考点，直接展示「标题 / 作者 / 去抖音观看」；
 * 2) 还没挂视频的考点，给一个抖音搜索直达链接（搜索目标是「考点 title + 讲解」），
 *    点开就能看到相关的讲解视频，不假装是本 App 自带的视频。
 * 后续要补真实链接，只改 CURATED 这张表即可。
 */
public class Videos {

    public static class V {
        public String title = "";
        public String author = "";
        public String url = "";
        public long like = 0;
        public String kid = "";
        public String platform = "douyin";

        public V(String t, String a, String u) {
            title = t; author = a; url = u;
        }

        public V(String t, String a, String u, long l) {
            title = t; author = a; url = u; like = l;
        }
    }

    /** 该考点挂了几个视频 */
    public static int count(String kid) {
        int n = 0;
        for (V v : Store.VIDEOS) if (v.kid != null && v.kid.equals(kid) && v.url.length() > 0) n++;
        return n;
    }

    /** 取点赞数最高的那条（抖音不公开播放量，用点赞数当热度口径） */
    public static V forKid(String kid, String title) {
        V best = null;
        for (V v : Store.VIDEOS) {
            if (v.kid == null || !v.kid.equals(kid) || v.url.length() == 0) continue;
            if (best == null || v.like > best.like) best = v;
        }
        if (best != null) return best;
        return new V("抖音搜「" + title + " 讲解」", "还没有挂本考点的精选视频，先用搜索直达", searchUrl(title + " 讲解"));
    }

    /** 是否已经挂了真实视频（决定文案口吻） */
    public static boolean curated(String kid) {
        return count(kid) > 0;
    }

    /** 点赞数转口语：1864357 → 186.4万 */
    public static String likeText(long n) {
        if (n <= 0) return "";
        if (n < 10000) return String.valueOf(n);
        double w = n / 10000.0;
        return (w >= 100 ? String.valueOf(Math.round(w)) : String.format("%.1f", w)) + "万";
    }

    public static String searchUrl(String kw) {
        String q;
        try {
            q = URLEncoder.encode(kw, "UTF-8");
        } catch (Throwable t) {
            q = kw;
        }
        return "https://search.bilibili.com/all?keyword=" + q;
    }

    /** 从抖音分享链接里抠出视频 id（iesdouyin / douyin.com / v.douyin 都适用） */
    public static String videoId(String url) {
        if (url == null) return "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:video/|/share/video/|aweme/detail/)(\\d{6,})").matcher(url);
        if (m.find()) return m.group(1);
        java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("(\\d{15,})").matcher(url);
        return m2.find() ? m2.group(1) : "";
    }

    /** B 站 bvid → 可内嵌的播放页 */
    public static String playUrl(String url) {
        if (url == null) return "";
        if (url.contains("bilibili.com")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(BV[0-9A-Za-z]{10})").matcher(url);
            if (m.find()) return "https://player.bilibili.com/player.html?bvid=" + m.group(1)
                    + "&autoplay=0&danmaku=0&high_quality=1";
        }
        return url;
    }

    /** 站内播放：B 站用 embed 播放器，抖音用桌面 UA 网页 */
    public static void open(Context c, String url) {
        try {
            Intent i = new Intent(c, WebPlayerActivity.class);
            i.putExtra("url", url);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return;
        } catch (Throwable ignore) {
            // 落到外部打开
        }
        openExternal(c, url);
    }

    /** 装了抖音就走 App 深链（这是唯一能稳定播放的路径） */
    public static boolean openInApp(Context c, String url) {
        String id = videoId(url);
        if (id.length() == 0) return false;
        Intent app = new Intent(Intent.ACTION_VIEW, Uri.parse("snssdk1128://aweme/detail/" + id + "?refer=web"));
        app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!resolvable(c, app)) return false;
        try { c.startActivity(app); return true; } catch (Throwable t) { return false; }
    }

    public static void openExternal(Context c, String url) {
        String id = videoId(url);
        boolean launched = false;
        if (id.length() > 0) {
            Intent app = new Intent(Intent.ACTION_VIEW, Uri.parse("snssdk1128://aweme/detail/" + id + "?refer=web"));
            app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (resolvable(c, app)) {
                try { c.startActivity(app); launched = true; } catch (Throwable ignore) { launched = false; }
            }
        }
        if (launched) return;
        String web = id.length() > 0 ? "https://www.douyin.com/video/" + id : url;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(web));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
        } catch (Throwable t) {
            if (c instanceof BaseActivity) ((BaseActivity) c).toast("没有可打开链接的应用，先复制链接到浏览器");
        }
    }

    /** 有 App 能接这个 intent 才跳，避免兜底异常 */
    private static boolean resolvable(Context c, Intent i) {
        try {
            PackageManager pm = c.getPackageManager();
            ResolveInfo r = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            return r != null;
        } catch (Throwable t) {
            return false;
        }
    }
}
