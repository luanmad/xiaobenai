package com.gglai.android.xiaoben;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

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
 * 拍照检查（作业批改）：把整页已做完的作业交给方舟视觉理解模型，直接返回逐题批改结果。
 * 和 OCR 的区别：这里要的不是文字，而是「第几题 / 学生写了什么 / 正确答案 / 对不对」，所以必须用
 * 多模态理解模型（默认 doubao-seed-2-1-lite-260915），通用文字识别做不了。
 */
public class VisionCheck {

    public static final String ENDPOINT = ArkOcr.ENDPOINT;

    public static class Item {
        public String no = "";
        public String stem = "";
        public String student = "";
        public String answer = "";
        public String reason = "";
        public boolean right = false;
    }

    public static class Result {
        public String subject = "";
        public int total = 0;
        public int correct = 0;
        public List<Item> items = new ArrayList<Item>();
        public String raw = "";
        public long cost = 0;

        public int wrong() {
            int n = 0;
            for (Item i : items) if (!i.right) n++;
            return n;
        }
    }

    public interface Cb {
        void onResult(Result r, String err, long cost);

        /** 进度提示。注意：可能在后台线程回调，实现里必须切主线程再动 UI */
        void onStage(String stage);
    }

    /** 阶段提示统一切主线程（否则后台线程碰 View 会抛 CalledFromWrongThreadException） */
    private static void stage(final Cb cb, final String s) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                cb.onStage(s);
            }
        });
    }

    public static boolean configured(Context c) {
        return ArkOcr.configured(c);
    }

    /** 供 CheckResultActivity 取走结果（单进程内传对象，避免大 JSON 走 Intent） */
    public static Result pending;

    private static final String PROMPT =
            "你是一位中小学作业批改老师。图片是一页学生已经做完的作业或试卷（含学生手写答案）。\n"
                    + "请逐题批改，并且只输出一个 JSON 对象，不要输出任何解释、不要加代码块标记。\n"
                    + "JSON 结构如下：\n"
                    + "{\"subject\":\"学科\",\"total\":题数,\"correct\":答对题数,\"items\":["
                    + "{\"no\":\"题号\",\"stem\":\"题干精简版\",\"student\":\"学生手写答案\","
                    + "\"answer\":\"正确答案\",\"correct\":true或false,\"reason\":\"错因，20字以内\"}]}\n"
                    + "批改规则：\n"
                    + "1. 只批改能看到题号或能明确区分出来的题，无关的页眉、姓名、分数不要算进去。\n"
                    + "2. 学生手写答案照实记录；没有作答写「未作答」；字迹完全看不清写「?」，并判 false，reason 写「字迹不清，建议重拍」。\n"
                    + "3. 选择题写学生选的字母；填空/计算题写学生算出的结果，单位错也算错。\n"
                    + "4. 解答题思路正确但结果错，判 false，reason 说明错在哪一步。\n"
                    + "5. correct 字段必须是 JSON 布尔值 true / false，不要写成字符串。\n"
                    + "6. 所有题都判完后 self-check 一遍：items 数量要和 total 一致。";

    public static void run(final Context ctx, final String path, final Cb cb) {
        if (!ArkOcr.configured(ctx)) {
            cb.onResult(null, "未配置方舟 API Key（设置 → 学习设置 → 方舟 API Key）", 0);
            return;
        }
        cb.onStage("正在上传作业照片…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                Result r = null;
                String err = null;
                long t0 = System.currentTimeMillis();
                try {
                    r = grade(ctx, path, cb);
                } catch (Throwable t) {
                    String msg = t.getMessage();
                    err = (msg == null || msg.trim().length() == 0) ? t.getClass().getSimpleName() : msg;
                }
                final Result fr = r;
                final String fe = err;
                final long cost = System.currentTimeMillis() - t0;
                if (fr != null) fr.cost = cost;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onResult(fr, fe, cost);
                    }
                });
            }
        }).start();
    }

    private static Result grade(Context c, String path, Cb cb) throws Exception {
        String img = ArkOcr.dataUri(path);
        stage(cb, "AI 正在逐题批改，整页约需 10-30 秒…");

        JSONObject text = new JSONObject();
        text.put("type", "text");
        text.put("text", PROMPT);

        JSONObject image = new JSONObject();
        image.put("type", "image_url");
        JSONObject u = new JSONObject();
        u.put("url", img);
        image.put("image_url", u);

        JSONArray content = new JSONArray();
        content.put(image);
        content.put(text);

        JSONObject msg = new JSONObject();
        msg.put("role", "user");
        msg.put("content", content);

        JSONObject body = new JSONObject();
        body.put("model", ArkOcr.model(c));
        body.put("messages", new JSONArray().put(msg));
        body.put("temperature", 0);
        body.put("max_tokens", 3000);

        String resp = post(c, body.toString());
        String out = contentOf(resp);
        if (out.trim().length() == 0) throw new Exception("模型没有返回批改结果（可能图片太大或模型拒绝），请换一张再试");

        Result r = parse(out);
        r.raw = out;
        if (r.items.isEmpty()) throw new Exception("模型没有识别出任何题目，请把整页拍正、拍全后重试");
        stage(cb, "已批改 " + r.items.size() + " 题");
        return r;
    }

    /** 深度思考默认开着会很慢，先带 thinking=disabled；若接口不认这个参数（400）再退回原始请求 */
    private static String post(Context c, String body) throws Exception {
        String first;
        try {
            JSONObject b = new JSONObject(body);
            JSONObject thinking = new JSONObject();
            thinking.put("type", "disabled");
            b.put("thinking", thinking);
            first = request(c, b.toString());
            return first;
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            if (!m.contains("400")) throw e;
            return request(c, body);
        }
    }

    private static String request(Context c, String body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(90000);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Authorization", "Bearer " + ArkOcr.key(c));
        OutputStream out = conn.getOutputStream();
        out.write(body.getBytes("UTF-8"));
        out.close();

        int code = conn.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        ByteArrayOutputStream rb = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) rb.write(buf, 0, n);
        in.close();
        String resp = rb.toString("UTF-8");

        if (code < 200 || code >= 300) throw new Exception(describe(code, resp));
        return resp;
    }

    private static String describe(int code, String resp) {
        String msg = resp;
        try {
            JSONObject jo = new JSONObject(resp);
            msg = jo.optString("message", jo.toString());
            JSONObject e = jo.optJSONObject("error");
            if (e != null) {
                String code2 = e.optString("code", "");
                msg = e.optString("message", msg);
                if (code2.length() > 0) msg = code2 + "：" + msg;
            }
        } catch (Throwable ignored) {
        }
        if (msg.length() > 240) msg = msg.substring(0, 240);
        String hint = "";
        if (code == 404) hint = "\n（模型不存在：把「方舟模型」改成 doubao-seed-2-1-lite-260915）";
        else if (msg.contains("ModelNotOpen") || msg.contains("not activated") || msg.contains("未开通"))
            hint = "\n（模型未开通：去方舟控制台模型广场点「开通服务」）";
        else if (code == 401) hint = "\n（API Key 无效：重新复制完整 key）";
        return "方舟返回 " + code + "：" + msg + hint;
    }

    private static String contentOf(String resp) throws Exception {
        JSONObject jo = new JSONObject(resp);
        JSONArray choices = jo.optJSONArray("choices");
        if (choices == null || choices.length() == 0) throw new Exception("方舟没有返回 choices");
        JSONObject m0 = choices.getJSONObject(0).optJSONObject("message");
        if (m0 == null) throw new Exception("方舟返回结构异常");
        return m0.optString("content", "");
    }

    /** 从模型输出里抠出 JSON（防它包了 ```json 或前后说话） */
    static Result parse(String text) throws Exception {
        String t = text.replace("```json", "").replace("```", "").trim();
        int s = t.indexOf('{'), e = t.lastIndexOf('}');
        if (s < 0 || e <= s) throw new Exception("模型返回的不是 JSON：" + t.substring(0, Math.min(60, t.length())));
        JSONObject o = new JSONObject(t.substring(s, e + 1));

        Result r = new Result();
        r.subject = o.optString("subject", "");
        JSONArray arr = o.optJSONArray("items");
        if (arr == null) arr = o.optJSONArray("questions");
        if (arr == null) return r;

        for (int i = 0; i < arr.length(); i++) {
            JSONObject j = arr.optJSONObject(i);
            if (j == null) continue;
            Item it = new Item();
            it.no = j.optString("no", String.valueOf(i + 1));
            it.stem = j.optString("stem", j.optString("question", ""));
            it.student = j.optString("student", j.optString("student_answer", ""));
            it.answer = j.optString("answer", j.optString("correct_answer", ""));
            it.reason = j.optString("reason", "");
            Object c = j.opt("correct");
            if (c instanceof Boolean) it.right = (Boolean) c;
            else {
                String cs = String.valueOf(c).trim().toLowerCase();
                it.right = cs.equals("true") || cs.equals("1") || cs.equals("对") || cs.equals("正确");
            }
            r.items.add(it);
        }

        r.total = o.optInt("total", r.items.size());
        if (r.total <= 0) r.total = r.items.size();
        int correct = o.optInt("correct", -1);
        if (correct < 0) {
            correct = 0;
            for (Item it : r.items) if (it.right) correct++;
        }
        r.correct = correct;
        return r;
    }
}
