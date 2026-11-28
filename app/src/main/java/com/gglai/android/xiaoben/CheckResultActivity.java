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

/** 批改报告页：整页作业 → 逐题对错 → 错题一键进错题本。 */
public class CheckResultActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "批改报告", "重拍", v -> {
            go(CameraActivity.class, "check", "1");
            finish();
        });

        String err = getIntent().getStringExtra("error");
        String photo = getIntent().getStringExtra("photo");
        VisionCheck.Result r = VisionCheck.pending;
        VisionCheck.pending = null;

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

        if (err != null || r == null) {
            LinearLayout e = Ui.col(this);
            e.setBackground(Ui.round(this, 0xFFFFF1F0, 14));
            Ui.pad(e, this, 14, 12, 14, 12);
            e.addView(Ui.strong(this, "批改失败", 13, Ui.RED));
            e.addView(Ui.spacer(this, 4));
            e.addView(Ui.tv(this, err == null ? "没有拿到批改结果，请重拍" : err, 12, 0xFF7A4A45));
            p.addView(e);
            p.addView(Ui.spacer(this, 12));

            LinearLayout tip = Ui.card(this);
            tip.addView(Ui.strong(this, "怎么拍更准", 14, Ui.TXT));
            tip.addView(Ui.spacer(this, 8));
            String[] ts = {"整页拍全，别裁掉题号", "光线足，别开闪光反光", "本子放平，别斜着拍", "铅笔字尽量写清楚"};
            for (String s : ts) tip.addView(Ui.tv(this, "· " + s, 12, Ui.SUB));
            p.addView(tip);
            sv.addView(p);
            return;
        }

        int rate = r.total <= 0 ? 0 : (int) Math.round(r.correct * 100.0 / r.total);

        // 总览
        LinearLayout sum = Ui.card(this);
        LinearLayout h = Ui.row(this);
        LinearLayout left = Ui.col(this);
        left.addView(Ui.strong(this, "正确率 " + rate + "%", 20, rate >= 80 ? Ui.GREEN : (rate >= 60 ? 0xFFF5A623 : Ui.RED)));
        left.addView(Ui.spacer(this, 4));
        left.addView(Ui.tv(this, "共 " + r.total + " 题 · 对 " + r.correct + " · 错 " + r.wrong()
                + (r.subject.length() > 0 ? " · " + r.subject : ""), 12, Ui.SUB));
        h.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView badge = Ui.text(this, rate >= 80 ? "很棒" : (rate >= 60 ? "还行" : "要订正"), 13,
                rate >= 80 ? Ui.GREEN : (rate >= 60 ? 0xFFF5A623 : Ui.RED), true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(12), dp(6), dp(12), dp(6));
        badge.setBackground(Ui.round(this, 0xFFF3F5FA, 12));
        h.addView(badge);
        sum.addView(h);
        sum.addView(Ui.spacer(this, 12));
        LinearLayout barRow = Ui.row(this);
        barRow.addView(Ui.progress(this, rate, rate >= 80 ? Ui.GREEN : (rate >= 60 ? 0xFFF5A623 : Ui.RED), 6),
                new LinearLayout.LayoutParams(0, dp(6), 1f));
        sum.addView(barRow);
        p.addView(sum);
        p.addView(Ui.spacer(this, 14));

        // 逐题
        for (VisionCheck.Item it : r.items) {
            LinearLayout card = Ui.card(this);
            LinearLayout head = Ui.row(this);
            TextView no = Ui.text(this, it.no, 12, Color.WHITE, true);
            no.setGravity(Gravity.CENTER);
            no.setBackground(Ui.round(this, it.right ? Ui.GREEN : Ui.RED, 18));
            head.addView(no, new LinearLayout.LayoutParams(dp(30), dp(30)));
            head.addView(Ui.hspacer(this, 8));
            TextView mark = Ui.text(this, it.right ? "✓ 正确" : "✗ 错误", 13, it.right ? Ui.GREEN : Ui.RED, true);
            head.addView(mark, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            mark.setGravity(Gravity.RIGHT);
            card.addView(head);
            card.addView(Ui.spacer(this, 8));

            if (it.stem.length() > 0) {
                TextView stem = Ui.tv(this, it.stem, 14, Ui.TXT);
                stem.setLineSpacing(dp(5), 1f);
                card.addView(stem);
                card.addView(Ui.spacer(this, 8));
            }

            LinearLayout ans = Ui.row(this);
            ans.setBackground(Ui.round(this, 0xFFF7F8FB, 10));
            Ui.pad(ans, this, 10, 8, 10, 8);
            LinearLayout a1 = Ui.col(this);
            a1.addView(Ui.tv(this, "学生写的", 10, Ui.SUB));
            a1.addView(Ui.tv(this, it.student.length() == 0 ? "（空）" : it.student, 13, it.right ? Ui.GREEN : Ui.RED));
            ans.addView(a1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout a2 = Ui.col(this);
            a2.addView(Ui.tv(this, "正确答案", 10, Ui.SUB));
            a2.addView(Ui.tv(this, it.answer.length() == 0 ? "—" : it.answer, 13, Ui.TXT));
            ans.addView(a2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(ans);

            if (!it.right && it.reason.length() > 0) {
                card.addView(Ui.spacer(this, 8));
                TextView re = Ui.tv(this, "错因：" + it.reason, 12, 0xFF8A6D2E);
                re.setLineSpacing(dp(4), 1f);
                card.addView(re);
            }

            p.addView(card);
            p.addView(Ui.spacer(this, 10));
        }

        sv.addView(p);

        // 底部：错题归档 / 问 AI
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        TextView add = Ui.text(this, "错题加入错题本", 15, Ui.PRI, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(Ui.roundStroke(this, Color.WHITE, 24, Ui.PRI));
        final VisionCheck.Result fr = r;
        add.setOnClickListener(v -> {
            int n = 0;
            for (VisionCheck.Item it : fr.items) {
                if (it.right) continue;
                WrongBook.addCheck(this, it.no, fr.subject, it.stem, it.student, it.answer, it.reason);
                n++;
            }
            if (n == 0) {
                toast("全部正确，没有错题要收");
                return;
            }
            toast("已加入错题本 " + n + " 题（当前共 " + WrongBook.total(this) + " 题）");
            add.setText("已加入 · 去错题本 ›");
            add.setOnClickListener(x -> go(WrongBookActivity.class));
        });
        bar.addView(add, new LinearLayout.LayoutParams(0, dp(48), 1f));
        bar.addView(Ui.hspacer(this, 10));
        TextView ask = Ui.btn(this, "问 AI 讲解", Ui.PRI, Color.WHITE, 48, v -> {
            VisionCheck.Item first = null;
            for (VisionCheck.Item it : fr.items) if (!it.right) { first = it; break; }
            String q = first != null
                    ? ("这道题我写的是「" + first.student + "」，正确答案是「" + first.answer + "」，帮我讲讲为什么错：" + first.stem)
                    : "帮我总结一下这一页作业的薄弱点";
            go(AIChatActivity.class, "question", q);
        });
        bar.addView(ask, new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(bar);
    }
}
