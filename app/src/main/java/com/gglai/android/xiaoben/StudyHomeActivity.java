package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 知识学习首页：按当前年级展示上下册 · 学科入口（教材版本随年级可用集合切换） */
public class StudyHomeActivity extends BaseActivity {

    private LinearLayout gridBox;
    private LinearLayout chipRow;
    private LinearLayout editionBox;
    private String grade = Grade.G8;
    private String term = Grade.termOf(Grade.G8);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        grade = Grade.current(this);
        String t = getIntent().getStringExtra("term");
        if (t != null && t.length() > 0 && Grade.isTermOf(t, grade)) term = t;
        else term = Grade.termOf(grade);

        LinearLayout root = root();
        header(root, "知识学习", null, null);

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        LinearLayout hero = Ui.col(this);
        hero.setBackground(Ui.gradient(this, new int[]{0xFFFFC53D, 0xFFFFA726}, 18));
        Ui.pad(hero, this, 16, 16, 16, 16);
        hero.addView(Ui.strong(this, grade + " · 知识精讲", 20, Color.WHITE));
        hero.addView(Ui.spacer(this, 6));
        String subLine = Grade.G7.equals(grade)
                ? "按教材目录排列 · 全科 7 门 · 人教版 · 讲解 / 考点 / 易错点 / 例题"
                : "按教材目录排列 · 数学可切北师大版 · 英语可切沪教版 · 讲解 / 考点 / 易错点 / 例题";
        hero.addView(Ui.tv(this, subLine, 12, 0xE6FFFFFF));
        hero.addView(Ui.spacer(this, 6));
        hero.addView(Ui.tv(this, "内容包 v1.49.0 · " + grade + " " + Knowledge.countForGrade(grade) + " 个考点 · "
                + Bank.countForGrade(grade) + " 道练习 + " + ChapterBank.countForGrade(grade) + " 道章节测试", 11, 0xCCFFFFFF));
        p.addView(hero);

        p.addView(Ui.spacer(this, 14));
        p.addView(Ui.tv(this, "选择学期", 12, Ui.SUB));
        p.addView(Ui.spacer(this, 8));
        LinearLayout terms = Ui.row(this);
        for (final String t2 : Grade.terms(grade)) {
            final TextView chip = Ui.tv(this, t2, 13, t2.equals(term) ? Color.WHITE : 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(9), dp(16), dp(9));
            chip.setBackground(t2.equals(term) ? Ui.round(this, Ui.PRI, 18) : Ui.round(this, Color.WHITE, 18));
            chip.setOnClickListener(v -> {
                if (t2.equals(term)) return;
                term = t2;
                render();
                recreateChips(chip);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(0, 0, dp(8), 0);
            terms.addView(chip, lp);
            chipRow = terms;
        }
        p.addView(terms);

        p.addView(Ui.spacer(this, 14));
        p.addView(Ui.tv(this, Grade.G7.equals(grade)
                ? "教材版本（七年级全科按人教版整理，后续版本会在这里出现）"
                : "教材版本（数学 / 英语可切换，其它学科暂为人教版）", 12, Ui.SUB));
        p.addView(Ui.spacer(this, 8));
        editionBox = Ui.col(this);
        p.addView(editionBox);

        p.addView(Ui.spacer(this, 16));
        p.addView(Ui.tv(this, "选择科目开始学习 · 内容全部本地免费", 12, Ui.SUB));
        p.addView(Ui.spacer(this, 10));
        gridBox = Ui.col(this);
        p.addView(gridBox);

        sv.addView(p);
        render();
    }

    private void recreateChips(TextView ignored) {
        // 学期 chip 选中态：重建这一行
        if (chipRow == null) return;
        chipRow.removeAllViews();
        for (final String t2 : Grade.terms(grade)) {
            TextView chip = Ui.tv(this, t2, 13, t2.equals(term) ? Color.WHITE : 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(9), dp(16), dp(9));
            chip.setBackground(t2.equals(term) ? Ui.round(this, Ui.PRI, 18) : Ui.round(this, Color.WHITE, 18));
            chip.setOnClickListener(v -> {
                if (t2.equals(term)) return;
                term = t2;
                render();
                recreateChips(null);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(0, 0, dp(8), 0);
            chipRow.addView(chip, lp);
        }
    }

    private void renderEditions() {
        if (editionBox == null) return;
        editionBox.removeAllViews();
        for (final String subject : Grade.subjects(grade)) {
            LinearLayout row = Ui.row(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView lab = Ui.tv(this, subject, 12, 0xFF4A4F59);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.WRAP_CONTENT);
            row.addView(lab, llp);
            String cur = Profile.edition(this, subject);
            String[] eds = Grade.editions(grade, subject);
            for (final String ed : eds) {
                TextView chip = Ui.tv(this, ed, 12, ed.equals(cur) ? Color.WHITE : 0xFF4A4F59);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(12), dp(6), dp(12), dp(6));
                chip.setBackground(ed.equals(cur) ? Ui.round(this, Ui.PRI, 14) : Ui.round(this, Color.WHITE, 14));
                chip.setOnClickListener(v -> {
                    if (ed.equals(Profile.edition(this, subject))) return;
                    Profile.setEdition(this, subject, ed);
                    renderEditions();
                    render();
                    toast(subject + "已切换到「" + ed + "」");
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, dp(8), 0);
                row.addView(chip, lp);
            }
            editionBox.addView(row);
            editionBox.addView(Ui.spacer(this, 4));
        }
        editionBox.addView(Ui.tv(this, Grade.G7.equals(grade)
                ? "七年级当前只提供人教版；切到八年级可体验北师大版数学、沪教版英语"
                : "其它学科后续新增版本时，会在这里自动出现可切换的版本按钮", 10, 0xFF9AA1AC));
    }

    private void render() {
        gridBox.removeAllViews();
        renderEditions();
        String[] subjects = Grade.subjects(grade);
        for (int i = 0; i < subjects.length; i += 2) {
            LinearLayout row = Ui.row(this);
            row.addView(subjectCard(subjects[i]), new LinearLayout.LayoutParams(0, dp(120), 1f));
            if (i + 1 < subjects.length) {
                row.addView(new View(this), new LinearLayout.LayoutParams(dp(10), dp(120)));
                row.addView(subjectCard(subjects[i + 1]), new LinearLayout.LayoutParams(0, dp(120), 1f));
            } else {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(120), 1f));
            }
            gridBox.addView(row);
            gridBox.addView(Ui.spacer(this, 10));
        }
    }

    private View subjectCard(final String subject) {
        String ed = Profile.editionCode(this, subject);
        int chapters = Textbook.filledChapters(subject, term, ed);
        int points = Textbook.pointCount(subject, term, ed);
        int bg = colorOf(subject);
        LinearLayout c = Ui.col(this);
        c.setBackground(Ui.round(this, bg, 14));
        Ui.pad(c, this, 14, 14, 14, 12);
        c.addView(Ui.text(this, iconOf(subject), 18, Ui.TXT, false));
        c.addView(Ui.spacer(this, 6));
        c.addView(Ui.strong(this, subject, 16, Ui.TXT));
        c.addView(Ui.spacer(this, 3));
        c.addView(Ui.tv(this, points == 0 ? "内容整理中" : (chapters + " 章 · " + points + " 个知识点"), 11, 0xFF7A8190));
        c.addView(Ui.spacer(this, 8));
        c.addView(Ui.text(this, points == 0 ? "敬请期待" : "开始学习 →", 12, 0xFFB07A00, true));
        c.setOnClickListener(v -> {
            if (points == 0) {
                toast("「" + subject + "」" + term + "的目录还在整理，先看看其他科目");
                return;
            }
            go(StudyListActivity.class, "subject", subject, "term", term, "edition", ed);
        });
        return c;
    }

    private String iconOf(String subject) {
        if ("数学".equals(subject)) return "📐";
        if ("物理".equals(subject)) return "⚛️";
        if ("语文".equals(subject)) return "📖";
        if ("英语".equals(subject)) return "🔤";
        if ("生物".equals(subject)) return "🧬";
        if ("历史".equals(subject)) return "🏛️";
        if ("地理".equals(subject)) return "🌏";
        return "⚖️";
    }

    private int colorOf(String subject) {
        if ("数学".equals(subject)) return 0xFFFFF4DC;
        if ("物理".equals(subject)) return 0xFFE6F1FF;
        if ("语文".equals(subject)) return 0xFFFFECEC;
        if ("英语".equals(subject)) return 0xFFE7F7EE;
        if ("生物".equals(subject)) return 0xFFECF7E4;
        if ("历史".equals(subject)) return 0xFFFFF0DA;
        if ("地理".equals(subject)) return 0xFFE4F4F6;
        return 0xFFEFEBFF;
    }
}
