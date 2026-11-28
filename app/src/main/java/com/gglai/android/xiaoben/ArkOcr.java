package com.gglai.android.xiaoben;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * 用火山方舟（Ark）的视觉大模型做 OCR：Bearer API Key，比视觉 OCR 的 AK/SK 签名简单得多，
 * 方舟控制台「API Key」页面拿到的就是这种 key。
 */
public class ArkOcr {

    public static final String ENDPOINT = "https://ark.cn-beijing.volces.com/api/v3/chat/completions";

    public static String key(Context c) {
        return Profile.get(c, "ark_key", "");
    }

    public static String model(Context c) {
        String m = Profile.get(c, "ark_model", "");
        return m.length() == 0 ? "doubao-seed-2-1-lite-260915" : m;
    }

    public static boolean configured(Context c) {
        return key(c).length() >= 8;
    }

    static String dataUri(String path) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int scale = 1;
        while (Math.max(o.outWidth, o.outHeight) / scale > 2200) scale *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = scale;
        o2.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bm = BitmapFactory.decodeFile(path, o2);
        if (bm == null) throw new Exception("图片解码失败");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.JPEG, 85, bos);
        byte[] data = bos.toByteArray();
        int q = 85;
        while (data.length > 3000000 && q > 40) {
            bos = new ByteArrayOutputStream();
            q -= 15;
            bm.compress(Bitmap.CompressFormat.JPEG, q, bos);
            data = bos.toByteArray();
        }
        return "data:image/jpeg;base64," + Base64.encodeToString(data, Base64.NO_WRAP);
    }

    public static String recognizeText(Context c, String path) throws Exception {
        if (!configured(c)) throw new Exception("未配置方舟 API Key（设置 → OCR 引擎）");
        String img = dataUri(path);

        JSONArray content = new JSONArray();
        JSONObject imgPart = new JSONObject();
        imgPart.put("type", "image_url");
        JSONObject urlObj = new JSONObject();
        urlObj.put("url", img);
        imgPart.put("image_url", urlObj);
        content.put(imgPart);

        JSONObject txtPart = new JSONObject();
        txtPart.put("type", "text");
        txtPart.put("text", "请把图片里的所有文字逐行原样抄写出来，按从上到下、从左到右的顺序，保留题号与 A/B/C/D 选项。"
                + "不要翻译，不要总结，不要解释，不要补全，直接输出文字本身。");
        content.put(txtPart);

        JSONObject msg = new JSONObject();
        msg.put("role", "user");
        msg.put("content", content);

        JSONObject body = new JSONObject();
        body.put("model", model(c));
        body.put("messages", new JSONArray().put(msg));
        body.put("temperature", 0);
        body.put("max_tokens", 1500);

        HttpURLConnection conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(60000);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Authorization", "Bearer " + key(c));
        OutputStream out = conn.getOutputStream();
        out.write(body.toString().getBytes("UTF-8"));
        out.close();

        int code = conn.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        ByteArrayOutputStream rb = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) rb.write(buf, 0, n);
        in.close();
        String resp = rb.toString("UTF-8");

        if (code < 200 || code >= 300) {
            String msg2 = resp;
            try {
                JSONObject err = new JSONObject(resp);
                msg2 = err.optString("message", err.toString());
                JSONObject e2 = err.optJSONObject("error");
                if (e2 != null) msg2 = e2.optString("message", msg2);
            } catch (Throwable ignored) {
            }
            String hint = code == 404
                    ? "\n（模型不存在：把「方舟模型」填成 doubao-seed-2-1-lite-260915）"
                    : "";
            throw new Exception("方舟返回 " + code + "：" + (msg2.length() > 200 ? msg2.substring(0, 200) : msg2) + hint);
        }

        JSONObject jo = new JSONObject(resp);
        JSONArray choices = jo.optJSONArray("choices");
        if (choices == null || choices.length() == 0) throw new Exception("方舟没有返回 choices");
        JSONObject m0 = choices.getJSONObject(0).optJSONObject("message");
        String text = m0 == null ? "" : m0.optString("content", "");
        if (text.trim().length() == 0) throw new Exception("模型没有输出文字");
        return text.trim();
    }

    public static List<Ocr.Line> recognize(Context c, String path) throws Exception {
        String text = recognizeText(c, path);
        List<Ocr.Line> lines = new ArrayList<Ocr.Line>();
        for (String s : text.split("\n")) {
            if (s.trim().length() == 0) continue;
            Ocr.Line l = new Ocr.Line();
            l.text = s.trim();
            l.score = 1f;
            lines.add(l);
        }
        return lines;
    }
}
