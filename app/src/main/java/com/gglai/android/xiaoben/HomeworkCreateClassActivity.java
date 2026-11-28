package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 创建班级（对应 CreateClassActivity / CreateOutsideClassActivity）。 */
public class HomeworkCreateClassActivity extends BaseActivity {

    private EditText nameInput, schoolInput;
    private String grade = "八年级";
    private final String[] GRADES = {"七年级", "八年级", "九年级"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "创建班级", null, null);

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 14, 14, 20);

        p.addView(label("学校"));
        schoolInput = input("请输入学校名称", "实验中学");
        p.addView(schoolInput);

        p.addView(Ui.spacer(this, 16));
        p.addView(label("年级"));
        LinearLayout grades = Ui.row(this);
        final TextView[] gs = new TextView[3];
        for (int i = 0; i < GRADES.length; i++) {
            final String g = GRADES[i];
            TextView chip = Ui.tv(this, g, 13, 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(9), 0, dp(9));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                grade = g;
                for (int j = 0; j < gs.length; j++) {
                    boolean on = GRADES[j].equals(grade);
                    gs[j].setTextColor(on ? Color.WHITE : 0xFF4A4F59);
                    gs[j].setBackground(on ? Ui.round(this, Ui.PRI, 14)
                            : Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(0, 0, dp(8), 0);
            grades.addView(chip, lp);
            gs[i] = chip;
            if (i == 2) {
                chip.setTextColor(Color.WHITE);
                chip.setBackground(Ui.round(this, Ui.PRI, 14));
            }
        }
        ((TextView) grades.getChildAt(2)).setTextColor(Color.WHITE);
        p.addView(grades);

        p.addView(Ui.spacer(this, 16));
        p.addView(label("班级名称"));
        nameInput = input("如：九年级 3 班", "九年级 3 班");
        p.addView(nameInput);

        p.addView(Ui.spacer(this, 16));
        LinearLayout notice = Ui.col(this);
        notice.setBackground(Ui.round(this, 0xFFF6F8FC, 12));
        Ui.pad(notice, this, 12, 12, 12, 12);
        notice.addView(Ui.strong(this, "创建后你可以", 13, Ui.TXT));
        notice.addView(Ui.spacer(this, 6));
        notice.addView(Ui.tv(this, "· 邀请学生加入班级（生成班级口令）\n· 一键布置知识点练习与试卷\n· 查看全班提交与批改情况", 12, Ui.SUB));
        p.addView(notice);

        p.addView(Ui.spacer(this, 24));
        p.addView(Ui.btn(this, "创建班级", Ui.PRI, Color.WHITE, 50, v -> create()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));

        sv.addView(p);
    }

    private String str(EditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }

    private void create() {
        String name = str(nameInput);
        String school = str(schoolInput);
        if (name.isEmpty()) {
            toast("请填写班级名称");
            return;
        }
        Data.CLASSES.add(new Data.Klass(String.valueOf(Data.CLASSES.size() + 1), name, grade,
                school.isEmpty() ? "实验中学" : school, 0));
        toast("班级已创建，口令 6 位已生成");
        finish();
    }

    private View label(String s) {
        TextView t = Ui.strong(this, s, 13, Ui.TXT);
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    private EditText input(String hint, String def) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(def);
        e.setTextSize(14);
        e.setHintTextColor(0xFFB4BAC5);
        e.setTextColor(Ui.TXT);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setSingleLine(true);
        e.setBackground(Ui.roundStroke(this, Color.WHITE, 12, 0xFFE6E9F0));
        e.setPadding(dp(14), dp(13), dp(14), dp(13));
        e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }
}
