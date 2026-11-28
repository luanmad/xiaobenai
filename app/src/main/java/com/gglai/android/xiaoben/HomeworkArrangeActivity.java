package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 布置作业：选内容 → 选班级 → 设截止 → 发布（对应 HomeworkSetExerciseContentActivity / HomeworkSelectClassListActivity / HomeworkPreviewActivity）。 */
public class HomeworkArrangeActivity extends BaseActivity {

    private final List<Integer> picked = new ArrayList<Integer>();
    private final List<Integer> pickedClass = new ArrayList<Integer>();
    private String deadline = "今晚 20:00";
    private LinearLayout rootBox;
    private TextView summary;

    private static final String[] DEADLINES = {"今晚 20:00", "明晚 20:00", "本周日 20:00"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        rootBox = root();
        header(rootBox, "布置作业", null, null);

        ScrollView sv = scroll(rootBox);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 14, 14, 20);

        p.addView(Ui.strong(this, "① 选择练习内容", 15, Ui.TXT));
        p.addView(Ui.spacer(this, 10));
        for (int i = 0; i < Data.KNOWLEDGE.length; i++) {
            p.addView(contentRow(i));
            p.addView(Ui.spacer(this, 8));
        }

        p.addView(Ui.spacer(this, 10));
        p.addView(Ui.strong(this, "② 选择班级", 15, Ui.TXT));
        p.addView(Ui.spacer(this, 10));
        for (int i = 0; i < Data.CLASSES.size(); i++) {
            p.addView(classRow(i));
            p.addView(Ui.spacer(this, 8));
        }

        p.addView(Ui.spacer(this, 10));
        p.addView(Ui.strong(this, "③ 截止时间", 15, Ui.TXT));
        p.addView(Ui.spacer(this, 10));
        LinearLayout ds = Ui.row(this);
        final TextView[] dv = new TextView[DEADLINES.length];
        for (int i = 0; i < DEADLINES.length; i++) {
            final String d = DEADLINES[i];
            TextView chip = Ui.tv(this, d, 12, 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(9), 0, dp(9));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                deadline = d;
                paintDeadline(dv);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(0, 0, dp(8), 0);
            ds.addView(chip, lp);
            dv[i] = chip;
        }
        paintDeadline(dv);
        p.addView(ds);

        p.addView(Ui.spacer(this, 20));
        summary = Ui.tv(this, "", 12, Ui.SUB);
        summary.setGravity(Gravity.CENTER);
        p.addView(summary);
        p.addView(Ui.spacer(this, 8));
        p.addView(Ui.btn(this, "预览并发布", Ui.PRI, Color.WHITE, 50, v -> publish()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));

        sv.addView(p);
        updateSummary();
    }

    private void paintDeadline(TextView[] dv) {
        for (int i = 0; i < dv.length; i++) {
            boolean on = DEADLINES[i].equals(deadline);
            dv[i].setTextColor(on ? Color.WHITE : 0xFF4A4F59);
            dv[i].setBackground(on ? Ui.round(this, Ui.PRI, 14)
                    : Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
        }
    }

    private View contentRow(final int idx) {
        final String[] k = Data.KNOWLEDGE[idx];
        LinearLayout row = Ui.row(this);
        row.setBackground(Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
        Ui.pad(row, this, 12, 12, 12, 12);

        final TextView box = Ui.text(this, "○", 16, Ui.SUB, false);
        row.addView(box);
        row.addView(Ui.hspacer(this, 10));

        LinearLayout info = Ui.col(this);
        info.addView(Ui.strong(this, k[0], 14, Ui.TXT));
        info.addView(Ui.spacer(this, 3));
        info.addView(Ui.tv(this, k[1] + " · " + k[2], 11, Ui.SUB));
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(v -> {
            if (picked.contains(idx)) {
                picked.remove(Integer.valueOf(idx));
                box.setText("○");
                box.setTextColor(Ui.SUB);
                row.setBackground(Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
            } else {
                picked.add(idx);
                box.setText("●");
                box.setTextColor(Ui.PRI);
                row.setBackground(Ui.roundStroke(this, 0xFFF4F8FF, 14, 0xFFC9D9FF));
            }
            updateSummary();
        });
        return row;
    }

    private View classRow(final int idx) {
        Data.Klass k = Data.CLASSES.get(idx);
        LinearLayout row = Ui.row(this);
        row.setBackground(Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
        Ui.pad(row, this, 12, 12, 12, 12);

        final TextView box = Ui.text(this, "○", 16, Ui.SUB, false);
        row.addView(box);
        row.addView(Ui.hspacer(this, 10));
        LinearLayout info = Ui.col(this);
        info.addView(Ui.strong(this, k.name, 14, Ui.TXT));
        info.addView(Ui.spacer(this, 3));
        info.addView(Ui.tv(this, k.students + " 名学生 · " + k.school, 11, Ui.SUB));
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(v -> {
            if (pickedClass.contains(idx)) {
                pickedClass.remove(Integer.valueOf(idx));
                box.setText("○");
                box.setTextColor(Ui.SUB);
                row.setBackground(Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
            } else {
                pickedClass.add(idx);
                box.setText("●");
                box.setTextColor(Ui.PRI);
                row.setBackground(Ui.roundStroke(this, 0xFFF4F8FF, 14, 0xFFC9D9FF));
            }
            updateSummary();
        });
        return row;
    }

    private void updateSummary() {
        if (summary == null) return;
        int students = 0;
        for (Integer c : pickedClass) students += Data.CLASSES.get(c).students;
        summary.setText("已选 " + picked.size() + " 个内容 · " + pickedClass.size()
                + " 个班级（" + students + " 人）· " + deadline + " 截止");
    }

    private void publish() {
        if (picked.isEmpty() || pickedClass.isEmpty()) {
            toast("请至少选择 1 个练习内容和 1 个班级");
            return;
        }
        String[] k = Data.KNOWLEDGE[picked.get(0)];
        Data.CLASSES.get(pickedClass.get(0));
        Data.HOMEWORKS.add(0, new Data.Hw("hw_new_" + System.currentTimeMillis(), "数学", "王老师",
                k[0] + " 专项练习", k[1], deadline + " 截止", 10, 0, 0, 0));

        rootBox.removeAllViews();
        header(rootBox, "发布成功", null, null);
        LinearLayout box = Ui.col(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(box, this, 24, 50, 24, 20);

        TextView ok = Ui.strong(this, "✓", 40, Color.WHITE);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(Ui.round(this, Ui.GREEN, 34));
        box.addView(ok, new LinearLayout.LayoutParams(dp(68), dp(68)));
        box.addView(Ui.spacer(this, 18));
        box.addView(Ui.strong(this, "作业已发布", 22, Ui.TXT));
        box.addView(Ui.spacer(this, 8));
        int students = 0;
        for (Integer c : pickedClass) students += Data.CLASSES.get(c).students;
        box.addView(Ui.tv(this, "已同步给 " + pickedClass.size() + " 个班级、" + students + " 名学生", 13, Ui.SUB));
        box.addView(Ui.spacer(this, 24));
        box.addView(Ui.btn(this, "回到作业中心", Ui.PRI, Color.WHITE, 48, v -> finish()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        rootBox.addView(box);
    }
}
