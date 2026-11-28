package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * 高频错题：按知识点聚合错题，可按考点一键组卷重练。
 * 支持按学科过滤：从练习页带着学科进来时，只统计该学科的错题，
 * 「重练全部」也只组该学科的卷，不再把全学科混在一起。
 */
public class WrongFrequentActivity extends BaseActivity {

    private LinearLayout sumCard;
    private LinearLayout listBox;
    private LinearLayout chipRow;
    private LinearLayout chipBox;
    private TextView sortChip;
    private String subject = "";   // "" 或「全部」= 全部学科
    private boolean byTime = true;  // false=错误次数优先，true=最近错优先

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        subject = norm(getIntent().getStringExtra("subject"));

        LinearLayout root = root();
        header(root, "高频错题", "重练全部", v -> retrain(null));

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 24);

        p.addView(Ui.tv(this, "按学科查看", 12, Ui.SUB));
        p.addView(Ui.spacer(this, 8));
        chipBox = Ui.col(this);
        p.addView(chipBox);

        p.addView(Ui.spacer(this, 10));
        LinearLayout sortBar = Ui.row(this);
        sortBar.setGravity(Gravity.CENTER_VERTICAL);
        sortBar.setBackground(Ui.roundStroke(this, 0xFFF6F8FF, 12, 0xFFD9E2FF));
        Ui.pad(sortBar, this, 12, 8, 12, 8);
        sortBar.addView(Ui.tv(this, "排序", 12, Ui.SUB));
        sortBar.addView(Ui.hspacer(this, 8));
        sortChip = Ui.text(this, "", 12, Ui.PRI, true);
        sortChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        sortChip.setOnClickListener(v -> {
            byTime = !byTime;
            paintSortChip();
            render();
        });
        sortBar.addView(sortChip);
        sortBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        sortBar.addView(Ui.tv(this, "点考点即组卷", 11, 0xFFB4BAC5));
        p.addView(sortBar);
        paintSortChip();

        p.addView(Ui.spacer(this, 12));
        sumCard = Ui.col(this);
        p.addView(sumCard);

        p.addView(Ui.spacer(this, 14));
        p.addView(Ui.strong(this, "按考点聚合", 15, Ui.TXT));
        p.addView(Ui.spacer(this, 4));
        p.addView(Ui.tv(this, byTime ? "最近错的排在最前，点考点直接组卷重练" : "错误次数越多越靠前，点考点直接组卷重练", 11, Ui.SUB));
        p.addView(Ui.spacer(this, 12));

        listBox = Ui.col(this);
        p.addView(listBox);
        sv.addView(p);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private String norm(String s) {
        if (s == null) return "";
        s = s.trim();
        return "全部".equals(s) ? "" : s;
    }

    private void paintSortChip() {
        if (sortChip == null) return;
        sortChip.setText(byTime ? "最近错优先 ↓ 点此切换" : "错误次数优先 点此切换");
        sortChip.setBackground(Ui.roundStroke(this, 0xFFEAF0FF, 14, 0xFFC9D8FF));
    }

    private void paintChips() {
        if (chipBox == null) return;
        chipBox.removeAllViews();
        String[] all = new String[Knowledge.SUBJECTS.length + 1];
        all[0] = "全部";
        for (int i = 0; i < Knowledge.SUBJECTS.length; i++) all[i + 1] = Knowledge.SUBJECTS[i];
        chipRow = Ui.row(this);
        int col = 0;
        for (final String name : all) {
            final String real = "全部".equals(name) ? "" : name;
            boolean on = real.equals(subject);
            TextView chip = Ui.tv(this, name, 13, on ? Color.WHITE : 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(8), dp(16), dp(8));
            chip.setClickable(true);
            chip.setBackground(on ? Ui.round(this, Ui.PRI, 16) : Ui.round(this, Color.WHITE, 16));
            chip.setOnClickListener(v -> {
                if (real.equals(subject)) return;
                subject = real;
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            if (col == 5) {
                chipBox.addView(chipRow);
                chipRow = Ui.row(this);
                chipRow.setPadding(0, dp(8), 0, 0);
                col = 0;
            }
            chipRow.addView(chip, lp);
            col++;
        }
        chipBox.addView(chipRow);
    }

    private void render() {
        paintChips();
        List<WrongBook.Group> gs = WrongBook.groups(this, subject);
        if (byTime) {
            java.util.Collections.sort(gs, new java.util.Comparator<WrongBook.Group>() {
                @Override
                public int compare(WrongBook.Group a, WrongBook.Group b) {
                    String x = a.last == null ? "" : a.last, y = b.last == null ? "" : b.last;
                    return y.compareTo(x);
                }
            });
        }
        int totalQ = WrongBook.total(this, subject), pending = WrongBook.pending(this, subject);
        int rate = WrongBook.masteredRate(this, subject);

        sumCard.removeAllViews();
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.gradient(this, new int[]{0xFF7A5CFF, 0xFF5C3DFF}, 18));
        Ui.pad(card, this, 16, 16, 16, 16);
        card.addView(Ui.tv(this, (subject.length() == 0 ? "全部学科" : subject) + " · 累计收录 " + totalQ
                + " 道 · 待重练 " + pending + " 道", 12, 0xE6FFFFFF));
        card.addView(Ui.spacer(this, 6));
        card.addView(Ui.strong(this, gs.isEmpty()
                ? (subject.length() == 0 ? "还没有错题" : (subject + "还没有错题"))
                : ("集中在 " + gs.get(0).title), 19, Color.WHITE));
        card.addView(Ui.spacer(this, 14));
        LinearLayout row = Ui.row(this);
        row.addView(cell(String.valueOf(gs.size()), "涉及考点"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(cell(String.valueOf(pending), "待重练"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(cell(rate + "%", "掌握率"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
        sumCard.addView(card);

        listBox.removeAllViews();
        if (gs.isEmpty()) {
            TextView empty = Ui.tv(this, subject.length() == 0
                    ? "错题本是空的，先去练几道题 ~"
                    : "「" + subject + "」还没有错题，换个学科看看", 13, Ui.SUB);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(36), 0, dp(36));
            listBox.addView(empty);
            return;
        }
        for (WrongBook.Group g : gs) {
            listBox.addView(rowCard(g));
            listBox.addView(Ui.spacer(this, 10));
        }
    }

    private View rowCard(final WrongBook.Group g) {
        LinearLayout c = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.tag(this, g.subject == null || g.subject.isEmpty() ? "综合" : g.subject, Ui.PRI));
        h.addView(Ui.hspacer(this, 6));
        if (g.chapter) {
            h.addView(Ui.tag(this, "章测试", 0xFFF5A623));
            h.addView(Ui.hspacer(this, 6));
        }
        h.addView(Ui.hspacer(this, 2));
        h.addView(Ui.tv(this, "最近 " + (g.last == null ? "" : g.last), 11, 0xFFB4BAC5));
        c.addView(h);

        c.addView(Ui.spacer(this, 8));
        c.addView(Ui.strong(this, g.title == null || g.title.isEmpty() ? g.kid : g.title, 15, Ui.TXT));
        c.addView(Ui.spacer(this, 6));
        c.addView(Ui.tv(this, "错题 " + g.questions + " 道 · 累计答错 " + g.times + " 次 · 已掌握 " + g.mastered + " 道", 11, Ui.SUB));

        c.addView(Ui.spacer(this, 10));
        c.addView(progressLine(g), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        c.addView(Ui.spacer(this, 12));
        LinearLayout f = Ui.row(this);
        TextView start = Ui.text(this, "组卷重练 ›", 13, Ui.PRI, true);
        start.setOnClickListener(v -> retrain(g.kid));
        f.addView(start);
        f.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView kd = Ui.tv(this, g.chapter ? "去本章测试" : "看考点讲解", 12, 0xFF7A5CFF);
        kd.setOnClickListener(v -> {
            if (g.chapter) go(PracticeActivity.class, "ckey", g.kid.substring(1));
            else go(KnowledgeActivity.class, "kid", g.kid);
        });
        f.addView(kd);
        c.addView(f);

        c.setOnClickListener(v -> retrain(g.kid));
        return c;
    }

    private View progressLine(WrongBook.Group g) {
        int rate = g.questions == 0 ? 0 : (int) Math.round(g.mastered * 100.0 / g.questions);
        return Ui.progress(this, rate, 0xFF7A5CFF, 6f);
    }

    /** kid 为空 = 当前学科下的全部错题；subject 一起带进组卷，避免又跨学科 */
    private void retrain(String kid) {
        java.util.List<WrongBook.E> pool = WrongBook.pool(this, kid, subject);
        int n = pool.size();
        if (n == 0) {
            toast(kid == null
                    ? (subject.length() == 0 ? "没有待重练的错题，去练几道新题吧" : "「" + subject + "」没有待重练的错题，换个学科看看")
                    : "这个考点下的错题都已掌握啦");
            return;
        }
        // 「重练全部」按池子实际题量出卷（不再固定 10 道）；单考点仍按 10 道
        int limit = kid == null ? Math.max(10, Math.min(n, 60)) : 10;
        android.content.Intent it = new android.content.Intent(this, PracticeActivity.class);
        it.putExtra("mode", "错题重练");
        it.putExtra("kid", kid == null ? "" : kid);
        it.putExtra("subject", subject);
        it.putExtra("limit", limit);
        startActivity(it);
        finish();
    }

    private View cell(String num, String label) {
        LinearLayout l = Ui.col(this);
        l.addView(Ui.strong(this, num, 18, Color.WHITE));
        l.addView(Ui.tv(this, label, 11, 0xCCFFFFFF));
        return l;
    }
}
