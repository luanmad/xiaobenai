package com.gglai.android.xiaoben;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** 题库热更新：拉 manifest → 比对版本 → 按文件下载并校验哈希 → 合并写入本地缓存。断网/失败一律静默回退。 */
public class RemoteBank {

    private static final int TIMEOUT = 6000;

    public static void check(final Context ctx, final boolean feedback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg;
                try {
                    msg = sync(ctx);
                } catch (Throwable t) {
                    String m = t.getMessage();
                    msg = "题库更新失败：" + (m == null || m.isEmpty() ? t.getClass().getSimpleName() : m);
                }
                if (feedback) {
                    final String m = msg;
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(ctx, m, Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private static String base(Context c) {
        String b = Profile.get(c, "bank_server", "").trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        return b;
    }

    public static String sync(Context c) throws Exception {
        String base = base(c);
        if (base.isEmpty()) return "未配置题库服务器，当前使用" + Store.source;

        JSONObject man = fetchManifest(base);
        int rv = man.optInt("version", 0);
        boolean force = man.optBoolean("force", false);
        if (!force && rv <= Store.version) {
            return "已是最新题库 v" + Store.version + "（要以同版本强制覆盖，请在后台发布时勾选「强制更新」）";
        }

        List<String[]> files = new ArrayList<String[]>();
        JSONArray fa = man.optJSONArray("files");
        if (fa != null) {
            for (int i = 0; i < fa.length(); i++) {
                JSONObject f = fa.getJSONObject(i);
                files.add(new String[]{f.optString("file"), f.optString("sha256"), f.optString("url")});
            }
        }
        JSONObject sMeta = man.optJSONObject("study");
        if (sMeta != null) files.add(new String[]{sMeta.optString("file"), sMeta.optString("sha256"), sMeta.optString("url")});

        JSONArray allK = new JSONArray();
        JSONArray allQ = new JSONArray();
        JSONArray allV = new JSONArray();
        JSONObject study = new JSONObject();

        for (String[] f : files) {
            String url = (f.length > 2 && f[2].startsWith("http")) ? f[2] : base + "/bank/" + f[0];
            String body;
            try {
                body = get(url);
            } catch (Exception e) {
                body = get(base + "/bank/" + f[0]);
            }
            if (!f[1].isEmpty() && !f[1].equalsIgnoreCase(sha256(body))) {
                return "题库校验失败（" + f[0] + "），继续使用 v" + Store.version;
            }
            JSONObject o = new JSONObject(body);
            JSONArray k = o.optJSONArray("knowledge");
            if (k != null) for (int i = 0; i < k.length(); i++) allK.put(k.get(i));
            JSONArray q = o.optJSONArray("questions");
            if (q != null) for (int i = 0; i < q.length(); i++) allQ.put(q.get(i));
            JSONArray vv = o.optJSONArray("videos");
            if (vv != null) for (int i = 0; i < vv.length(); i++) allV.put(vv.get(i));
            JSONObject st = o.optJSONObject("study");
            if (st != null) {
                java.util.Iterator<String> it = st.keys();
                while (it.hasNext()) {
                    String t = it.next();
                    study.put(t, st.optJSONArray(t));
                }
            }
        }

        if (allK.length() == 0 || allQ.length() == 0) return "题库内容为空，已忽略";

        JSONObject merged = new JSONObject();
        merged.put("version", rv);
        merged.put("knowledge", allK);
        merged.put("questions", allQ);
        merged.put("study", study);
        if (allV.length() > 0) merged.put("videos", allV);
        Store.saveAndReload(c, merged);
        return "题库已更新到 v" + rv + "（" + allQ.length() + " 题）";
    }

    /** 兼容三种填法：manifest 直链 / 服务器根地址 / 带 /bank 的目录地址 */
    private static JSONObject fetchManifest(String base) throws Exception {
        List<String> cands = new ArrayList<String>();
        if (base.endsWith(".json")) cands.add(base);
        cands.add(base);
        if (!base.endsWith("/bank")) cands.add(base + "/bank/manifest.json");
        cands.add(base + "/manifest.json");
        Exception last = null;
        for (String u : cands) {
            try {
                String body = get(u);
                if (!body.trim().startsWith("{")) continue;
                JSONObject o = new JSONObject(body);
                if (o.has("files") || o.has("version")) return o;
            } catch (Exception e) {
                last = e;
            }
        }
        throw new Exception("manifest 拉取失败：" + (last == null ? "响应不是题库清单" : last.getMessage()));
    }

    private static String get(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(TIMEOUT);
        conn.setReadTimeout(TIMEOUT);
        conn.setRequestMethod("GET");
        InputStream in = conn.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        conn.disconnect();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private static String sha256(String s) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] d = md.digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
