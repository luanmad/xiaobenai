package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 批改结果 / 报告（对应 HomeworkCheckResultActivity、HomeworkArrangeErrorListActivity）。 */
public class HomeworkCheckResultActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "批改报告", "分享", v -> toast("已生成分享链接（演示）"));

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        // 概览
        LinearLayout head = Ui.col(this);
        head.setBackground(Ui.gradient(this, new int[]{0xFF5C8DFF, 0xFF2F6BFF}, 18));
        Ui.pad(head, this, 16, 16, 16, 16);
        LinearLayout who = Ui.row(this);
        who.addView(Ui.tv(this, "八年级 3 班 · 王老师批改", 12, 0xE6FFFFFF), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        who.addView(Ui.tag(this, "已完成", Color.WHITE));
        head.addView(who);
        head.addView(Ui.spacer(this, 10));
        head.addView(Ui.strong(this, "答对 3 / 5 题", 22, Color.WHITE));
        head.addView(Ui.spacer(this, 6));
        head.addView(Ui.tv(this, "正确率 60% · 用时 4 分 12 秒 · 超越班级 41% 的同学", 12, 0xE6FFFFFF));
        head.addView(Ui.spacer(this, 12));
        head.addView(Ui.progress(this, 60, 0xFFFFC53D, 6),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
        p.addView(head);

        p.addView(Ui.spacer(this, 16));
        p.addView(Ui.strong(this, "逐题批改", 15, Ui.TXT));
        p.addView(Ui.spacer(this, 10));

        for (int i = 0; i < Data.QUESTIONS.size(); i++) {
            Data.Q q = Data.QUESTIONS.get(i);
            boolean right = i % 2 == 0;
            LinearLayout card = Ui.card(this);
            LinearLayout h = Ui.row(this);
            TextView num = Ui.strong(this, String.valueOf(i + 1), 11, Color.WHITE);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.round(this, Ui.PRI, 9));
            h.addView(num, new LinearLayout.LayoutParams(dp(18), dp(18)));
            h.addView(Ui.hspacer(this, 8));
            h.addView(Ui.tv(this, q.stem, 13, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            h.addView(Ui.text(this, right ? "✓" : "✗", 16, right ? Ui.GREEN : Ui.RED, true));
            card.addView(h);
            card.addView(Ui.spacer(this, 8));

            TextView detail = Ui.tv(this, right ? "作答正确：" + q.options[q.correct]
                    : "你的作答：" + q.options[(q.correct + 1) % q.options.length] + "　正确答案：" + q.options[q.correct],
                    12, right ? Ui.GREEN : Ui.RED);
            card.addView(detail);

            if (!right) {
                card.addView(Ui.spacer(this, 8));
                TextView ana = Ui.tv(this, "解析：" + q.analysis, 12, 0xFF5A606B);
                ana.setLineSpacing(dp(4), 1f);
                card.addView(ana);
                card.addView(Ui.spacer(this, 8));
                LinearLayout acts = Ui.row(this);
                TextView add = Ui.text(this, "加入错题本", 11, Ui.PRI, true);
                add.setBackground(Ui.round(this, Ui.SOFT, 12));
                add.setPadding(dp(12), dp(6), dp(12), dp(6));
                final int idx = i;
                add.setOnClickListener(v -> toast("第 " + (idx + 1) + " 题已加入错题本"));
                acts.addView(add);
                acts.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                TextView ask = Ui.text(this, "问 AI 讲这题 ›", 11, 0xFF7A5CFF, false);
                ask.setOnClickListener(v -> go(AIChatActivity.class, "question", q.stem));
                acts.addView(ask);
                card.addView(acts);
            }
            p.addView(card);
            p.addView(Ui.spacer(this, 10));
        }

        p.addView(Ui.spacer(this, 6));
        LinearLayout tip = Ui.row(this);
        tip.setBackground(Ui.round(this, 0xFFFFF6E3, 12));
        Ui.pad(tip, this, 12, 10, 12, 10);
        tip.addView(Ui.tv(this, "💡 老师在「第 2 题」提到：通分后别忘了约分。", 12, 0xFF8A6D2E),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        p.addView(tip);

        sv.addView(p);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        TextView addAll = Ui.text(this, "错题全部加入", 14, Ui.PRI, true);
        addAll.setGravity(Gravity.CENTER);
        addAll.setBackground(Ui.roundStroke(this, Color.WHITE, 24, Ui.PRI));
        addAll.setOnClickListener(v -> {
            toast("2 道错题已加入错题本");
            go(WrongBookActivity.class);
        });
        bar.addView(addAll, new LinearLayout.LayoutParams(0, dp(46), 1f));
        bar.addView(Ui.hspacer(this, 10));
        bar.addView(Ui.btn(this, "看知识点讲解", Ui.PRI, Color.WHITE, 46, v -> go(AIChatActivity.class)),
                new LinearLayout.LayoutParams(0, dp(46), 1f));
        root.addView(bar);
    }
}
