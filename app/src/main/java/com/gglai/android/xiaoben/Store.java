package com.gglai.android.xiaoben;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 题库数据仓库：优先读本地缓存，其次读 assets/seed.json，解析后填充 Knowledge/Bank/背诵材料。 */
public class Store {

    public static final String CACHE = "bank_cache.json";
    public static int version = 0;
    public static String source = "内置题库";
    public static final Map<String, String[][]> STUDY = new HashMap<String, String[][]>();
    /** 考点讲解视频（来自 seed 的 videos 段，后台发布时随题库一起下发） */
    public static final List<Videos.V> VIDEOS = new ArrayList<Videos.V>();

    private static boolean dirty = false;

    public static File cacheFile(Context c) {
        return new File(c.getFilesDir(), CACHE);
    }

    public static void init(Context c) {
        try {
            // 先读内置包，拿到内置版本号；只有缓存版本 >= 内置版本才采纳缓存，
            // 否则（缓存是旧题库）直接以内置为准并覆盖缓存，避免新版本被旧数据顶掉。
            String builtin = readAll(asset(c));
            int builtinVer = new JSONObject(builtin).optInt("version", 0);
            File f = cacheFile(c);
            if (f.exists()) {
                try {
                    String cached = readAll(f);
                    if (new JSONObject(cached).optInt("version", 0) >= builtinVer && apply(cached, "本地缓存")) return;
                } catch (Throwable ignored) {
                }
            }
            if (apply(builtin, "内置题库")) {
                try {
                    File tmp = new File(c.getFilesDir(), CACHE + ".tmp");
                    FileOutputStream fo = new FileOutputStream(tmp);
                    fo.write(builtin.getBytes("UTF-8"));
                    fo.close();
                    if (f.exists() && !f.delete()) { /* ignore */ }
                    tmp.renameTo(f);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 测试/外部注入用：直接应用一份题库 JSON（跳过内置包与缓存的比较） */
    public static boolean applyJson(Context c, String json) {
        try {
            return apply(json, "注入JSON");
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean consumeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    /** 远端更新完成后调用：写缓存 + 重新加载 */
    public static void saveAndReload(Context c, JSONObject merged) {
        try {
            File f = cacheFile(c);
            File tmp = new File(c.getFilesDir(), CACHE + ".tmp");
            FileOutputStream fo = new FileOutputStream(tmp);
            fo.write(merged.toString().getBytes("UTF-8"));
            fo.close();
            if (f.exists() && !f.delete()) { /* ignore */ }
            tmp.renameTo(f);
        } catch (Throwable ignored) {
        }
        dirty = true;
        init(c);
    }

    public static String[][] studyRows(Context c, String type, String[][] fallback) {
        String[][] v = STUDY.get(type);
        return (v != null && v.length > 0) ? v : fallback;
    }

    private static InputStream asset(Context c) throws Exception {
        return c.getAssets().open("seed.json");
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private static String readAll(File f) throws Exception {
        return readAll(new FileInputStream(f));
    }

    private static boolean apply(String json, String srcName) throws Exception {
        JSONObject o = new JSONObject(json);
        version = o.optInt("version", 0);

        List<Knowledge> ks = new ArrayList<Knowledge>();
        JSONArray ka = o.optJSONArray("knowledge");
        if (ka != null) {
            for (int i = 0; i < ka.length(); i++) {
                JSONObject k = ka.getJSONObject(i);
                ks.add(new Knowledge(k.optString("id"), k.optString("subject"), k.optString("term"),
                        k.optString("title"), k.optString("level", "中等"), k.optString("tags"),
                        k.optString("intro"), k.optString("points"), k.optString("teach"),
                        k.optString("example"), k.optString("exSolve", k.optString("ex_solve")),
                        k.optString("extend"), k.optString("mistakes"), k.optInt("mastery", 60)));
                ks.get(ks.size() - 1).edition = k.optString("edition", "");
            }
        }

        List<Data.Q> qs = new ArrayList<Data.Q>();
        ChapterBank.clearDynamic();
        JSONArray qa = o.optJSONArray("questions");
        if (qa != null) {
            for (int i = 0; i < qa.length(); i++) {
                JSONObject q = qa.getJSONObject(i);
                JSONArray oa = q.optJSONArray("options");
                String[] opts = new String[oa == null ? 0 : oa.length()];
                for (int j = 0; j < opts.length; j++) opts[j] = oa.optString(j);
                String kid = q.optString("kid", "");
                Data.Q item = new Data.Q(q.optString("stem"), opts, q.optInt("correct", 0),
                        q.optString("analysis"), kid, q.optString("level", "中等"),
                        q.optString("extend", ""));
                item.image = q.optString("image", "");
                item.subject = q.optString("subject", "");
                String typeName = q.optString("type", "");
                if ("multi".equals(typeName)) item.type = Data.Q.MULTI;
                else if ("judge".equals(typeName)) item.type = Data.Q.JUDGE;
                org.json.JSONArray ca = q.optJSONArray("correct");
                if (ca != null) {
                    item.type = Data.Q.MULTI;
                    item.correctArr = new int[ca.length()];
                    for (int j = 0; j < ca.length(); j++) item.correctArr[j] = ca.optInt(j);
                }
                if (kid.startsWith("@")) {
                    String ck = kid.substring(1);
                    String cterm = q.optString("term", "");
                    String cchapter = q.optString("chapter", "");
                    // seed 里带 term/chapter 的章节题，自动注册章节元信息，新增年级无需改 Java
                    if (cterm.length() > 0 && cchapter.length() > 0) {
                        ChapterBank.meta(ck, item.subject, cterm, cchapter, q.optString("edition", ""));
                    }
                    ChapterBank.putDynamic(ck, item);   // 章节测试题单列
                } else qs.add(item);
            }
        }

        if (ks.isEmpty() || qs.isEmpty()) return false;

        Knowledge.ALL.clear();
        Knowledge.ALL.addAll(ks);
        Bank.ALL.clear();
        Bank.ALL.addAll(qs);

        JSONArray va = o.optJSONArray("videos");
        if (va != null) {
            VIDEOS.clear();
            for (int i = 0; i < va.length(); i++) {
                JSONObject v = va.getJSONObject(i);
                Videos.V item = new Videos.V(v.optString("title"), v.optString("author"), v.optString("url"),
                        v.optLong("like", 0));
                item.kid = v.optString("kid", "");
                item.platform = v.optString("platform", v.optString("url", "").contains("bilibili") ? "bilibili" : "douyin");
                VIDEOS.add(item);
            }
        }

        STUDY.clear();
        JSONObject st = o.optJSONObject("study");
        if (st != null) {
            java.util.Iterator<String> it = st.keys();
            while (it.hasNext()) {
                String type = it.next();
                JSONArray rows = st.optJSONArray(type);
                if (rows == null) continue;
                String[][] data = new String[rows.length()][];
                for (int i = 0; i < rows.length(); i++) {
                    JSONArray r = rows.optJSONArray(i);
                    if (r == null) { data[i] = new String[0]; continue; }
                    String[] row = new String[r.length()];
                    for (int j = 0; j < r.length(); j++) row[j] = r.optString(j);
                    data[i] = row;
                }
                STUDY.put(type, data);
            }
        }
        source = srcName;
        return true;
    }
}
