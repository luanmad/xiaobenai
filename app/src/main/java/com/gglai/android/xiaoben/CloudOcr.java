package com.gglai.android.xiaoben;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 云 OCR：火山引擎「通用文字识别」OCRNormal（Version=2020-08-26）。
 * 走 visual.volcengineapi.com，服务名 cv，区域 cn-north-1，V4 签名（HMAC-SHA256）。
 * 纯 Java 实现，App 内已不再内置本地 PaddleOCR。
 */
public class CloudOcr {

    public static final String HOST = "visual.volcengineapi.com";
    public static final String PATH = "/";
    public static final String ACTION = "OCRNormal";
    public static final String VERSION = "2020-08-26";
    public static final String REGION = "cn-north-1";
    public static final String SERVICE = "cv";

    public static String ak(Context c) {
        return Profile.get(c, "ocr_ak", "");
    }

    public static String sk(Context c) {
        return Profile.get(c, "ocr_sk", "");
    }

    public static boolean configured(Context c) {
        return ak(c).length() >= 8 && sk(c).length() >= 8;
    }

    /** 图片超过 5MB 上限时压缩，返回 JPEG 字节 */
    private static byte[] prepare(Context c, String path) throws Exception {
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
        while (data.length > 4500000 && q > 40) {
            bos = new ByteArrayOutputStream();
            q -= 15;
            bm.compress(Bitmap.CompressFormat.JPEG, q, bos);
            data = bos.toByteArray();
        }
        return data;
    }

    public static String recognizeText(Context c, String path) throws Exception {
        if (!configured(c)) throw new Exception("未配置火山引擎 AccessKey / SecretKey（设置 → OCR 引擎）");
        byte[] img = prepare(c, path);
        String body = "image_base64=" + URLEncoder.encode(Base64.encodeToString(img, Base64.NO_WRAP), "UTF-8")
                + "&filter_thresh=30&type=default";
        String query = "Action=" + ACTION + "&Version=" + VERSION;

        SimpleDateFormat df = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US);
        df.setTimeZone(TimeZone.getTimeZone("UTC"));
        String xDate = df.format(new Date());

        String contentType = "application/x-www-form-urlencoded";
        String bodyHash = hex(sha256(body.getBytes("UTF-8")));
        String canonicalHeaders = "content-type:" + contentType + "\n"
                + "host:" + HOST + "\n"
                + "x-content-sha256:" + bodyHash + "\n"
                + "x-date:" + xDate + "\n";
        String signedHeaders = "content-type;host;x-content-sha256;x-date";
        String canonicalRequest = "POST\n" + PATH + "\n" + query + "\n" + canonicalHeaders + "\n"
                + signedHeaders + "\n" + bodyHash;

        String shortDate = xDate.substring(0, 8);
        String scope = shortDate + "/" + REGION + "/" + SERVICE + "/request";
        String stringToSign = "HMAC-SHA256\n" + xDate + "\n" + scope + "\n"
                + hex(sha256(canonicalRequest.getBytes("UTF-8")));

        byte[] signKey = hmac(sk(c).getBytes("UTF-8"), shortDate.getBytes("UTF-8"));
        signKey = hmac(signKey, REGION.getBytes("UTF-8"));
        signKey = hmac(signKey, SERVICE.getBytes("UTF-8"));
        signKey = hmac(signKey, "request".getBytes("UTF-8"));
        String signature = hex(hmac(signKey, stringToSign.getBytes("UTF-8")));

        String auth = "HMAC-SHA256 Credential=" + ak(c) + "/" + scope
                + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

        HttpURLConnection conn = (HttpURLConnection) new URL("https://" + HOST + PATH + "?" + query).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("Content-Type", contentType);
        conn.setRequestProperty("Host", HOST);
        conn.setRequestProperty("X-Date", xDate);
        conn.setRequestProperty("X-Content-Sha256", bodyHash);
        conn.setRequestProperty("Authorization", auth);
        OutputStream out = conn.getOutputStream();
        out.write(body.getBytes("UTF-8"));
        out.close();

        int code = conn.getResponseCode();
        java.io.InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        ByteArrayOutputStream rb = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) rb.write(buf, 0, n);
        in.close();
        String resp = rb.toString("UTF-8");

        JSONObject jo = new JSONObject(resp);
        int bizCode = jo.optInt("code", -1);
        if (bizCode != 10000) {
            String msg = jo.optString("message", resp.length() > 160 ? resp.substring(0, 160) : resp);
            throw new Exception("火山 OCR 返回 " + code + "/" + bizCode + "：" + msg);
        }
        JSONObject data = jo.optJSONObject("data");
        JSONArray lines = data == null ? null : data.optJSONArray("line_texts");
        if (lines == null) throw new Exception("返回体里没有 line_texts");

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length(); i++) {
            String t = lines.optString(i, "").trim();
            if (t.length() == 0) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(t);
        }
        return sb.toString();
    }

    public static List<Ocr.Line> recognize(Context c, String path) throws Exception {
        String text = recognizeText(c, path);
        List<Ocr.Line> lines = new ArrayList<Ocr.Line>();
        for (String s : text.split("\n")) {
            if (s.trim().length() == 0) continue;
            Ocr.Line l = new Ocr.Line();
            l.text = s;
            l.score = 1f;
            lines.add(l);
        }
        return lines;
    }

    // ---------------- 加密工具 ----------------

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
