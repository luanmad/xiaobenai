package com.gglai.android.xiaoben;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** 用系统 PdfDocument 生成错题本 PDF（无需第三方库），支持按学科/章节挑选后的任意子集。 */
public class PdfExport {

    private static final int W = 595, H = 842;   // A4 @72dpi
    private static final int M = 40;             // 页边距
    private static final int CW = W - M * 2;     // 正文宽度

    public static File export(Context ctx, List<WrongBook.E> items, String subtitle) throws Exception {
        File dir = new File(ctx.getCacheDir(), "export");
        if (!dir.exists()) dir.mkdirs();
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmm").format(new Date());
        File out = new File(dir, "xiaoben_wrongbook_" + stamp + ".pdf");

        PdfDocument doc = new PdfDocument();
        Paint title = paint(18, 0xFF1B1D22, true);
        Paint sub = paint(9.5f, 0xFF8B909A, false);
        Paint meta = paint(9.5f, 0xFF2F6BFF, false);
        Paint stem = paint(11.5f, 0xFF26292F, true);
        Paint body = paint(10.5f, 0xFF3A3F47, false);
        Paint ana = paint(10, 0xFF6B7280, false);
        Paint line = new Paint();
        line.setColor(0xFFE8EBF0);

        int pageNo = 0, i = 0;
        int total = Math.max(1, items.size());
        while (i < items.size() || pageNo == 0) {
            pageNo++;
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(W, H, pageNo).create();
            PdfDocument.Page pg = doc.startPage(info);
            Canvas cv = pg.getCanvas();
            cv.drawColor(Color.WHITE);

            // 页眉
            cv.drawText("小笨AI · 错题本", M, 46, title);
            String head = (subtitle == null || subtitle.trim().length() == 0 ? "全部错题" : subtitle.trim());
            cv.drawText(head + " · 共 " + items.size() + " 道", M, 66, sub);
            cv.drawText("第 " + pageNo + " 页", W - M - 50, 46, sub);
            cv.drawLine(M, 78, W - M, 78, line);

            int y = 100;
            boolean drewAny = false;
            while (i < items.size()) {
                WrongBook.E e = items.get(i);
                Bitmap fig = (e.image != null && e.image.length() > 0) ? Ui.figureSync(ctx, e.image) : null;
                int figH = fig == null ? 0 : (int) (CW * fig.getHeight() / (float) fig.getWidth());
                if (figH > 300) figH = 300;
                // 预算高度：题干 + 配图 + 选项 + 答案 + 解析
                int need = 22 + lines(stem, e.stem, CW) * 15;
                if (fig != null) need += figH + 12;
                if (e.options != null && e.options.length > 0) need += e.options.length * 14;
                need += 14;
                if (e.analysis != null && e.analysis.length() > 0) need += Math.min(8, lines(ana, e.analysis, CW)) * 13;
                need += 26;
                if (y + need > H - 40 && drewAny) break;

                // 标签行
                String tag = (e.subject == null || e.subject.isEmpty() ? "" : e.subject + " · ")
                        + ("人教版".equals(WrongBook.editionOf(e)) ? "" : WrongBook.editionOf(e) + " · ")
                        + (e.knowledge == null ? "" : e.knowledge + " · ")
                        + (WrongBook.isChapter(e) ? "章节测试" : "练习")
                        + (e.last == null ? "" : " · " + e.last);
                cv.drawText(clip(meta, tag, CW), M, y, meta);
                y += 16;

                y = drawWrapped(cv, stem, e.stem, M, y, CW, 15);
                if (fig != null) {
                    y += 6;
                    Rect dst = new Rect(M, y, M + CW, y + figH);
                    cv.drawBitmap(fig, null, dst, null);
                    y += figH + 6;
                }
                y += 3;
                if (e.options != null) {
                    for (int k = 0; k < e.options.length; k++) {
                        String o = e.options[k];
                        boolean ok = e.type == 1 && e.correctArr != null
                                ? contains(e.correctArr, k) : (e.correct == k);
                        String mark = ok ? "✔ " : "   ";
                        cv.drawText(clip(body, mark + o, CW), M + 4, y + 11, body);
                        y += 14;
                    }
                }
                String ans = answerOf(e);
                if (ans.length() > 0) {
                    cv.drawText("正确答案：" + ans, M + 4, y + 13, meta);
                    y += 16;
                }
                if (e.analysis != null && e.analysis.length() > 0) {
                    y += 2;
                    int before = y;
                    y = drawWrapped(cv, ana, e.analysis, M + 4, y + 12, CW - 4, 13);
                    int maxAna = 8 * 13;
                    if (y - before > maxAna) y = before + maxAna;
                }
                y += 8;
                cv.drawLine(M, y, W - M, y, line);
                y += 18;
                i++;
                drewAny = true;
            }
            if (!drewAny) {
                cv.drawText(items.isEmpty() ? "没有符合条件的错题" : "本页无内容", M, y + 20, body);
            }
            doc.finishPage(pg);
            if (items.isEmpty()) break;
        }
        FileOutputStream fos = new FileOutputStream(out);
        try {
            doc.writeTo(fos);
        } finally {
            fos.close();
            doc.close();
        }
        return out;
    }

    private static boolean contains(int[] arr, int k) {
        for (int i : arr) if (i == k) return true;
        return false;
    }

    private static String answerOf(WrongBook.E e) {
        if (e.options == null || e.options.length == 0) return "";
        if (e.type == 1 && e.correctArr != null) {
            StringBuilder sb = new StringBuilder();
            for (int i : e.correctArr) {
                if (sb.length() > 0) sb.append("、");
                sb.append((char) ('A' + i));
            }
            return sb.toString();
        }
        if (e.correct >= 0 && e.correct < e.options.length) return String.valueOf((char) ('A' + e.correct));
        return "";
    }

    private static Paint paint(float size, int color, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        if (bold) p.setTypeface(Typeface.DEFAULT_BOLD);
        return p;
    }

    private static int lines(Paint p, String text, int width) {
        if (text == null || text.length() == 0) return 1;
        int n = 0, start = 0;
        while (start < text.length()) {
            int c = p.breakText(text, start, text.length(), true, width, null);
            if (c <= 0) c = 1;
            start += c;
            n++;
        }
        return Math.max(1, n);
    }

    private static String clip(Paint p, String text, int width) {
        if (text == null) return "";
        while (text.length() > 0 && p.measureText(text) > width) text = text.substring(0, text.length() - 1);
        return text;
    }

    private static int drawWrapped(Canvas cv, Paint p, String text, int x, int baseline, int width, int leading) {
        if (text == null || text.length() == 0) return baseline;
        int start = 0;
        int y = baseline;
        while (start < text.length()) {
            int c = p.breakText(text, start, text.length(), true, width, null);
            if (c <= 0) c = 1;
            String seg = text.substring(start, Math.min(text.length(), start + c));
            cv.drawText(seg, x, y, p);
            start += c;
            y += leading;
        }
        return y;
    }
}
