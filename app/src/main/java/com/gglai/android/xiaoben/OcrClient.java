package com.gglai.android.xiaoben;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/**
 * OCR 统一入口（纯云，已移除本地 PaddleOCR）：
 * 方舟视觉模型（Bearer API Key）或火山视觉 OCR（AK/SK），自动模式下一个失败会换另一个重试。
 */
public class OcrClient {

    public interface Cb {
        void onResult(String text, String err, long cost);

        /** 进度提示（"正在上传/识别中"），只用于更新界面文字 */
        void onStage(String stage);
    }

    public static final String ENGINE_ARK = "ark";
    public static final String ENGINE_VOLC = "volc";

    /** 实际使用的引擎：ark 或 volc */
    public static String engine(Context c) {
        String mode = Profile.get(c, "ocr_mode", "auto");
        if (ENGINE_ARK.equals(mode)) return ENGINE_ARK;
        if (ENGINE_VOLC.equals(mode) || "cloud".equals(mode)) return ENGINE_VOLC;
        return ArkOcr.configured(c) ? ENGINE_ARK : ENGINE_VOLC;
    }

    public static String modeLabel(Context c) {
        String mode = Profile.get(c, "ocr_mode", "auto");
        String prefix = "auto".equals(mode) ? "自动 → " : "";
        return prefix + (ENGINE_ARK.equals(engine(c)) ? "方舟视觉模型" : "视觉 OCR（AK/SK）");
    }

    public static void run(final Context ctx, final String path, final Cb cb) {
        String e = engine(ctx);
        cb.onStage(ENGINE_ARK.equals(e) ? "方舟视觉模型识别中…" : "视觉 OCR 识别中（火山引擎）…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String text = null, err = null;
                long t0 = System.currentTimeMillis();
                try {
                    text = runCloud(ctx, path);
                    if (text == null || text.trim().length() == 0) {
                        text = null;
                        err = "没有识别到文字（图片可能太糊、太大或只有图形）";
                    }
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName() + ": " + t.getMessage();
                }
                final String fText = text, fErr = err;
                final long cost = System.currentTimeMillis() - t0;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onResult(fText, fErr, cost);
                    }
                });
            }
        }).start();
    }

    /** 自动模式下，主引擎失败会用另一个已配置的引擎再试一次 */
    private static String runCloud(Context c, String path) throws Exception {
        String e = engine(c);
        try {
            return request(c, e, path);
        } catch (Exception first) {
            if (!"auto".equals(Profile.get(c, "ocr_mode", "auto"))) throw first;
            String alt = ENGINE_ARK.equals(e) ? ENGINE_VOLC : ENGINE_ARK;
            if (ENGINE_ARK.equals(alt) && !ArkOcr.configured(c)) throw first;
            if (ENGINE_VOLC.equals(alt) && !CloudOcr.configured(c)) throw first;
            try {
                return request(c, alt, path);
            } catch (Exception second) {
                throw new Exception(first.getMessage() + "\n备用引擎也失败：" + second.getMessage());
            }
        }
    }

    private static String request(Context c, String engine, String path) throws Exception {
        return ENGINE_ARK.equals(engine) ? ArkOcr.recognizeText(c, path) : CloudOcr.recognizeText(c, path);
    }
}
