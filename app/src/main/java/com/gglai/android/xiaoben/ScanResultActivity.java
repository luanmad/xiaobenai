package com.gglai.android.xiaoben;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashSet;
import java.util.Set;

/** 搜题结果页：云 OCR 识别文字 → 匹配题库原题 → 解析/举一反三/收录错题。 */
public class ScanResultActivity extends BaseActivity {

    private Data.Q matched;
    private String ocrText = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "搜题结果", "重新拍", v -> {
            go(CameraActivity.class);
            finish();
        });

        ocrText = getIntent().getStringExtra("ocr");
        String err = getIntent().getStringExtra("ocrError");
        String photo = getIntent().getStringExtra("photo");
        if (ocrText != null) matched = match(ocrText);

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        if (photo != null) {
            try {
                Bitmap bm = BitmapFactory.decodeFile(photo);
                if (bm != null) {
                    ImageView iv = new ImageView(this);
                    iv.setImageBitmap(bm);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    p.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130)));
                    p.addView(Ui.spacer(this, 10));
                }
            } catch (Throwable ignored) {
            }
        }

        if (err != null) {
            LinearLayout e = Ui.col(this);
            e.setBackground(Ui.round(this, 0xFFFFF1F0, 14));
            Ui.pad(e, this, 14, 12, 14, 12);
            e.addView(Ui.strong(this, "识别失败：", 13, Ui.RED));
            e.addView(Ui.spacer(this, 4));
            e.addView(Ui.tv(this, err, 12, 0xFF7A4A45));
            p.addView(e);
            p.addView(Ui.spacer(this, 12));
        }

        if (ocrText != null && ocrText.trim().length() > 0) {
            LinearLayout card = Ui.card(this);
            LinearLayout h = Ui.row(this);
            h.addView(Ui.tag(this, "云 OCR", Ui.PRI));
            h.addView(Ui.hspacer(this, 8));
            h.addView(Ui.tag(this, "火山引擎", 0xFF7A5CFF));
            h.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            h.addView(Ui.tv(this, "在线识别", 10, 0xFFB4BAC5));
            card.addView(h);
            card.addView(Ui.spacer(this, 10));
            TextView t = Ui.tv(this, ocrText.trim(), 13, 0xFF4A4F59);
            t.setLineSpacing(dp(5), 1f);
            t.setMaxLines(8);
            card.addView(t);
            p.addView(card);
            p.addView(Ui.spacer(this, 12));
        }

        if (matched != null) {
            p.addView(banner("已在题库中匹配到原题", 0xFFEAF1FF, 0xFF2F6BFF));
            p.addView(Ui.spacer(this, 12));

            LinearLayout qCard = Ui.card(this);
            qCard.addView(Ui.tag(this, "匹配题目", Ui.PRI));
            qCard.addView(Ui.spacer(this, 10));
            TextView stem = Ui.strong(this, matched.stem, 16, Ui.TXT);
            stem.setLineSpacing(dp(6), 1f);
            qCard.addView(stem);
            qCard.addView(Ui.spacer(this, 12));
            for (int i = 0; i < matched.options.length; i++) {
                boolean right = i == matched.correct;
                TextView o = Ui.tv(this, matched.options[i], 14, right ? Ui.GREEN : Ui.TXT);
                o.setPadding(dp(12), dp(10), dp(12), dp(10));
                o.setBackground(right ? Ui.roundStroke(this, 0xFFE9FBF2, 12, Ui.GREEN) : Ui.round(this, 0xFFF7F8FB, 12));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, dp(8));
                qCard.addView(o, lp);
            }
            p.addView(qCard);

            p.addView(Ui.spacer(this, 12));
            LinearLayout eCard = Ui.card(this);
            eCard.addView(Ui.strong(this, "答案与解析", 15, Ui.TXT));
            eCard.addView(Ui.spacer(this, 8));
            eCard.addView(Ui.strong(this, "正确答案：" + "ABCD".charAt(matched.correct), 14, Ui.GREEN));
            eCard.addView(Ui.spacer(this, 8));
            TextView a = Ui.tv(this, matched.analysis, 13, 0xFF4A4F59);
            a.setLineSpacing(dp(6), 1f);
            eCard.addView(a);
            p.addView(eCard);

            if (matched.extend != null && matched.extend.length() > 0) {
                p.addView(Ui.spacer(this, 12));
                LinearLayout x = Ui.col(this);
                x.setBackground(Ui.round(this, 0xFFFFF6E3, 12));
                Ui.pad(x, this, 12, 12, 12, 12);
                x.addView(Ui.strong(this, "举一反三", 13, 0xFF8A6D2E));
                x.addView(Ui.spacer(this, 6));
                TextView xe = Ui.tv(this, matched.extend, 12, 0xFF8A6D2E);
                xe.setLineSpacing(dp(5), 1f);
                x.addView(xe);
                p.addView(x);
            }

            p.addView(Ui.spacer(this, 12));
            View kb = banner("看这个考点的完整讲解与举一反三", 0xFFF3F0FF, 0xFF5C3DFF);
            kb.setOnClickListener(v -> go(KnowledgeActivity.class, "kid", matched.kid));
            p.addView(kb);
        } else if (ocrText != null && ocrText.trim().length() > 0) {
            p.addView(banner("题库里没有匹配到原题，可以点「问 AI 讲解」按识别文字拆解思路", 0xFFFFF6E3, 0xFF8A6D2E));
        } else if (err != null) {
            LinearLayout demo = Ui.card(this);
            demo.addView(Ui.tag(this, "示例结果", 0xFF9AA0AA));
            demo.addView(Ui.spacer(this, 10));
            demo.addView(Ui.strong(this, Data.WRONG.get(0).question, 16, Ui.TXT));
            demo.addView(Ui.spacer(this, 10));
            demo.addView(Ui.tv(this, Data.WRONG.get(0).analysis, 12, 0xFF4A4F59));
            p.addView(demo);
        }

        sv.addView(p);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        TextView add = Ui.text(this, "加入错题本", 15, Ui.PRI, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(Ui.roundStroke(this, Color.WHITE, 24, Ui.PRI));
        add.setOnClickListener(v -> {
            if (matched == null) {
                toast("没有匹配到原题，先用「问 AI 讲解」");
                return;
            }
            WrongBook.add(this, matched);
            toast("已加入错题本，可在「高频错题」里重练");
        });
        bar.addView(add, new LinearLayout.LayoutParams(0, dp(48), 1f));
        bar.addView(Ui.hspacer(this, 10));
        TextView ask = Ui.btn(this, "问 AI 讲解", Ui.PRI, Color.WHITE, 48, v -> {
            String q = matched != null ? matched.stem : (ocrText != null && ocrText.length() > 0 ? ocrText : Data.WRONG.get(0).question);
            go(AIChatActivity.class, "question", q);
        });
        bar.addView(ask, new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(bar);
    }

    /**
     * 匹配题库原题：算「题干里的 2-gram 有多少出现在 OCR 文本里」（题干覆盖率）。
     * 之前的算法用 hit/min(两边大小)，识别文本一长，随便一道短题干都能刷出高分，
     * 才会出现数学试卷匹配到生物题的情况。现在要求题干 80% 以上被覆盖，且重合片段足够多。
     */
    private Data.Q match(String text) {
        Set<String> ocr = grams(text);
        if (ocr.size() < 8) return null;
        Data.Q best = null;
        double bestScore = 0;
        for (Data.Q q : Bank.ALL) {
            Set<String> stem = grams(q.stem);
            if (stem.size() < 6) continue;
            int hit = 0;
            for (String s : stem) if (ocr.contains(s)) hit++;
            double coverage = hit / (double) stem.size();
            if (hit < 6) continue;
            if (coverage > bestScore) {
                bestScore = coverage;
                best = q;
            }
        }
        // 还要过一道门槛：题干八成以上出现在 OCR 里，才认为是"同一道题"
        return bestScore >= 0.8 ? best : null;
    }

    private Set<String> grams(String s) {
        Set<String> set = new HashSet<String>();
        StringBuilder clean = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (Character.isLetterOrDigit(ch) || (ch >= 0x4E00 && ch <= 0x9FFF)) clean.append(ch);
        }
        String t = clean.toString();
        for (int i = 0; i + 1 < t.length(); i++) set.add(t.substring(i, i + 2));
        return set;
    }

    private View banner(String text, int bg, int fg) {
        LinearLayout l = Ui.row(this);
        l.setBackground(Ui.round(this, bg, 12));
        Ui.pad(l, this, 12, 10, 12, 10);
        l.addView(Ui.text(this, "✨", 14, fg, false));
        l.addView(Ui.hspacer(this, 8));
        l.addView(Ui.tv(this, text, 12, fg), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        l.addView(Ui.tv(this, "›", 16, fg));
        return l;
    }
}
