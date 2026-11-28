package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 作业详情（对应 HomeworkPreviewActivity / HomeworkSetExerciseContentActivity）。 */
public class HomeworkDetailActivity extends BaseActivity {

    private Data.Hw hw;
    private boolean submitted;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();

        String id = getIntent().getStringExtra("id");
        hw = Data.HOMEWORKS.get(0);
        for (Data.Hw h : Data.HOMEWORKS) if (h.id.equals(id)) hw = h;
        final Data.Hw fh = hw;
        submitted = prefs.getBoolean("hw_sub_" + hw.id, hw.status != 0);

        header(root, "作业详情", submitted ? "撤回" : "提交", v -> {
            if (!submitted) {
                go(HomeworkSubmitActivity.class, "id", fh.id);
                return;
            }
            prefs.edit().putBoolean("hw_sub_" + fh.id, false).apply();
            submitted = false;
            toast("已撤回提交");
            recreate();
        });

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        LinearLayout info = Ui.card(this);
        LinearLayout tags = Ui.row(this);
        tags.addView(Ui.tag(this, hw.subject, Ui.PRI));
        tags.addView(Ui.hspacer(this, 8));
        tags.addView(Ui.tag(this, submitted ? "已提交" : "待提交", submitted ? Ui.GREEN : 0xFFF5A623));
        info.addView(tags);
        info.addView(Ui.spacer(this, 12));
        info.addView(Ui.strong(this, hw.title, 17, Ui.TXT));
        info.addView(Ui.spacer(this, 8));
        info.addView(Ui.tv(this, hw.teacher + " 布置 · " + hw.scope, 12, Ui.SUB));
        info.addView(Ui.spacer(this, 4));
        info.addView(Ui.tv(this, hw.deadline + " · 共 " + hw.total + " 题", 12, 0xFFF5A623));
        p.addView(info);

        p.addView(Ui.spacer(this, 14));
        p.addView(Ui.strong(this, "题目（示例 5 题）", 15, Ui.TXT));
        p.addView(Ui.spacer(this, 10));

        for (int i = 0; i < Data.QUESTIONS.size(); i++) {
            Data.Q q = Data.QUESTIONS.get(i);
            LinearLayout card = Ui.card(this);
            LinearLayout h = Ui.row(this);
            TextView num = Ui.strong(this, String.valueOf(i + 1), 11, Color.WHITE);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.round(this, Ui.PRI, 9));
            h.addView(num, new LinearLayout.LayoutParams(dp(18), dp(18)));
            h.addView(Ui.hspacer(this, 8));
            h.addView(Ui.tv(this, "单选题", 11, Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            h.addView(Ui.tv(this, submitted ? "已作答" : "未作答", 11, submitted ? Ui.GREEN : 0xFFB4BAC5));
            card.addView(h);
            card.addView(Ui.spacer(this, 8));
            TextView stem = Ui.tv(this, q.stem, 14, Ui.TXT);
            stem.setLineSpacing(dp(4), 1f);
            card.addView(stem);
            p.addView(card);
            p.addView(Ui.spacer(this, 10));
        }

        sv.addView(p);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        String label = submitted ? "已提交，等待老师批改" : "拍照提交作业";
        bar.addView(Ui.btn(this, label, submitted ? 0xFFEAF1FF : Ui.PRI, submitted ? Ui.PRI : Color.WHITE, 48,
                v -> {
                    if (submitted) toast("老师批改后会推送通知");
                    else {
                        android.content.Intent i = new android.content.Intent(this, HomeworkSubmitActivity.class);
                        i.putExtra("id", fh.id);
                        startActivity(i);
                    }
                }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        root.addView(bar);
    }
}
