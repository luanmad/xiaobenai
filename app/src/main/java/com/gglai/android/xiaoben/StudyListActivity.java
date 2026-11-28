package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Map;

/** 某学科某学期的教材目录页：按所选教材版本章节列出考点，点开就是知识点精讲 */
public class StudyListActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        String subject = getIntent().getStringExtra("subject");
        String term = getIntent().getStringExtra("term");
        if (subject == null || subject.length() == 0) subject = "数学";
        String g = Grade.current(this);
        if (term == null || term.length() == 0 || !Grade.isTermOf(term, g)) term = Grade.termOf(g);
        String ed = getIntent().getStringExtra("edition");
        if (ed == null) ed = Profile.editionCode(this, subject);
        String edName = ed.length() == 0 ? "人教版" : ed;

        LinearLayout root = root();
        header(root, subject + " · " + edName + " " + term, null, null);

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 24);

        int points = Textbook.pointCount(subject, term, ed);
        int chapters = Textbook.filledChapters(subject, term, ed);
        LinearLayout hero = Ui.col(this);
        hero.setBackground(Ui.round(this, 0xFFFFF6E0, 16));
        Ui.pad(hero, this, 14, 14, 14, 14);
        hero.addView(Ui.strong(this, edName + " · " + term, 14, 0xFF7A5600));
        hero.addView(Ui.spacer(this, 4));
        int secAll = Textbook.sectionCount(subject, term, ed);
        int secOk = Textbook.filledSections(subject, term, ed);
        if (secAll > 0) {
            hero.addView(Ui.tv(this, "共 " + chapters + " 章 · " + secOk + " 个小节有精讲 · " + points + " 个知识点 · 全部免费", 12, 0xFF8A6D2E));
        } else {
            hero.addView(Ui.tv(this, "共 " + chapters + " 章有精讲 · " + points + " 个知识点 · 全部免费", 12, 0xFF8A6D2E));
        }
        int plan = Textbook.planCount(subject, term, ed);
        if (secAll > 0 && secAll > secOk) {
            hero.addView(Ui.spacer(this, 4));
            hero.addView(Ui.tv(this, edName + "本册共 " + secAll + " 个小节，其余 " + (secAll - secOk) + " 个小节精讲整理中", 11, 0xFF9C8452));
        } else if (secAll == 0 && plan > chapters) {
            hero.addView(Ui.spacer(this, 4));
            hero.addView(Ui.tv(this, edName + "本册目录共 " + plan + " 章，其余 " + (plan - chapters) + " 章精讲整理中", 11, 0xFF9C8452));
        }
        p.addView(hero);

        List<String[]> secs = Textbook.sections(subject, term, ed);
        List<Textbook.Chapter> cs = Textbook.chapters(subject, term, ed);
        Map<String, int[]> per = Stats.perKid(this);
        for (Textbook.Chapter c : cs) {
            p.addView(Ui.spacer(this, 16));
            p.addView(chapterRow(c.name, subject, term));
            p.addView(Ui.spacer(this, 8));
            boolean hadSec = false;
            for (String[] r : secs) {
                if (!r[0].equals(c.name)) continue;
                hadSec = true;
                List<Knowledge> ks = Textbook.pointsOfSection(subject, term, r[1], ed);
                p.addView(sectionHead(r[1], r[2], ks.size()));
                p.addView(Ui.spacer(this, 6));
                if (ks.isEmpty()) {
                    TextView empty = Ui.tv(this, "本小节精讲整理中，可先用「拍照检查」拍课本页做批改", 11, 0xFFB4BAC5);
                    empty.setPadding(dp(4), dp(2), dp(4), dp(10));
                    p.addView(empty);
                    continue;
                }
                for (Knowledge k : ks) {
                    p.addView(pointCard(k, per));
                    p.addView(Ui.spacer(this, 8));
                }
            }
            if (!hadSec) {
                if (c.points.isEmpty()) {
                    TextView empty = Ui.tv(this, "本章精讲整理中，可先用「拍照检查」拍课本页做批改", 11, 0xFFB4BAC5);
                    empty.setPadding(dp(4), dp(2), dp(4), dp(6));
                    p.addView(empty);
                    continue;
                }
                for (Knowledge k : c.points) {
                    p.addView(pointCard(k, per));
                    p.addView(Ui.spacer(this, 8));
                }
            }
        }

        p.addView(Ui.spacer(this, 6));
        p.addView(Ui.tv(this, "内容为本机内置的教学示意，按人教版目录归类；视频为抖音外链，点开由抖音/浏览器播放。", 11, 0xFFB4BAC5));

        sv.addView(p);
    }

    /** 章标题卡：整张卡都可点，右侧「开始测试 ›」，下面一行写清本章测试题量 */
    private View chapterRow(final String name, final String subject, final String term) {
        final String ck = ChapterBank.keyOf(subject, term, name);
        int n = ChapterBank.countOf(ck);
        LinearLayout card = Ui.card(this);
        LinearLayout r = Ui.row(this);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout col = Ui.col(this);
        col.addView(Ui.strong(this, name, 14, Ui.TXT));
        col.addView(Ui.spacer(this, 4));
        if (n > 0) {
            col.addView(Ui.tv(this, "本章测试 " + n + " 题 · 覆盖整章，不是小节原题", 11, 0xFFB07A00));
        } else {
            col.addView(Ui.tv(this, "本章测试整理中", 11, 0xFFB4BAC5));
        }
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (n > 0) {
            TextView btn = Ui.tv(this, "开始测试 ›", 12, 0xFFFFFFFF);
            btn.setPadding(dp(12), dp(7), dp(12), dp(7));
            btn.setBackground(Ui.round(this, 0xFFF5A623, 16));
            r.addView(btn);
        }
        card.addView(r);
        if (n > 0) card.setOnClickListener(v -> go(PracticeActivity.class, "ckey", ck));
        return card;
    }

    /** 小节标题行：节号 + 节名 + 该节知识点数 */
    private View sectionHead(String no, String title, int n) {
        LinearLayout r = Ui.row(this);
        r.setPadding(dp(4), dp(4), dp(4), 0);
        r.addView(Ui.strong(this, no + "  " + title, 13, 0xFF3A3F4A),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(Ui.tv(this, n > 0 ? (n + " 个知识点") : "整理中", 11, n > 0 ? 0xFFB07A00 : 0xFFB4BAC5));
        return r;
    }

    private View pointCard(final Knowledge k, Map<String, int[]> per) {
        LinearLayout c = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.strong(this, k.title, 15, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(Ui.tag(this, k.level, lvColor(k.level)));
        c.addView(h);

        c.addView(Ui.spacer(this, 6));
        c.addView(Ui.tv(this, (k.tags == null || k.tags.length() == 0 ? k.intro : k.tags), 11, Ui.SUB));

        int[] v = per.get(k.id);
        c.addView(Ui.spacer(this, 9));
        LinearLayout mv = Ui.row(this);
        mv.addView(Ui.tv(this, v == null || v[0] == 0 ? "还没练习" : ("练过 " + v[0] + " 题 · 正确率 " + Math.round(v[1] * 100f / v[0]) + "%"), 11, Ui.SUB),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View bar = Ui.progress(this, v == null || v[0] == 0 ? 0 : (int) Math.round(v[1] * 100f / v[0]), 0xFFF5A623, 5);
        mv.addView(bar, new LinearLayout.LayoutParams(dp(90), dp(6)));
        c.addView(mv);

        c.addView(Ui.spacer(this, 10));
        c.addView(Ui.text(this, "知识点讲解 + 例题 + 举一反三 ›", 12, 0xFFB07A00, true));
        c.setOnClickListener(vw -> go(KnowledgeActivity.class, "kid", k.id));
        return c;
    }

    private int lvColor(String level) {
        if ("较易".equals(level) || "基础".equals(level)) return 0xFF3DBE7B;
        if ("较难".equals(level)) return 0xFFE85D5D;
        return 0xFFF5A623;
    }
}
