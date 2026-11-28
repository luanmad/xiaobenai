package com.gglai.android.xiaoben;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 错题本列表：数据来自本地错题库（练习答错自动收录）。 */
public class WrongBookActivity extends BaseActivity {

    private LinearLayout listBox;
    private LinearLayout statBox;
    private String filter = "全部";
    private boolean sortDesc = true;   // 默认按时间倒序（最新在前）
    private TextView sortChip;
    private final TextView[] chips = new TextView[FILTERS.length];
    /** 与考点学科保持一致，历史/地理/道德与法治的错题也能筛到 */
    private static final String[] FILTERS = buildFilters();
    private static String[] buildFilters() {
        String[] r = new String[Knowledge.SUBJECTS.length + 2];
        r[0] = "全部";
        for (int i = 0; i < Knowledge.SUBJECTS.length; i++) r[i + 1] = Knowledge.SUBJECTS[i];
        r[r.length - 1] = "综合";
        return r;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "错题本", "高频错题", v -> go(WrongFrequentActivity.class, "subject", "全部".equals(filter) ? "" : filter));

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        statBox = Ui.col(this);
        p.addView(statBox);

        p.addView(Ui.spacer(this, 14));

        // 学科 chips 自动换行：8 个学科 + 全部 + 综合 不再被屏幕右侧裁掉
        LinearLayout chipBox = Ui.col(this);
        int avail = getResources().getDisplayMetrics().widthPixels - dp(28);
        LinearLayout chipRow = Ui.row(this);
        int used = 0;
        for (int i = 0; i < FILTERS.length; i++) {
            final String f = FILTERS[i];
            TextView chip = Ui.tv(this, f, 13, Ui.TXT);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                filter = f;
                paintChips();
                renderStat();
                renderList();
            });
            int w = dp(28) + dp(14) * f.length();
            if (used > 0 && used + w > avail) {
                chipBox.addView(chipRow);
                chipRow = Ui.row(this);
                chipRow.setPadding(0, dp(8), 0, 0);
                used = 0;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            chipRow.addView(chip, lp);
            used += w;
            chips[i] = chip;
        }
        chipBox.addView(chipRow);
        p.addView(chipBox);
        paintChips();

        // 排序入口：整行浅蓝卡片，左边「排序」标签 + 胶囊，右边清空已掌握
        LinearLayout sortBar = Ui.row(this);
        sortBar.setGravity(Gravity.CENTER_VERTICAL);
        sortBar.setBackground(Ui.roundStroke(this, 0xFFF6F8FF, 12, 0xFFD9E2FF));
        Ui.pad(sortBar, this, 12, 8, 12, 8);
        sortBar.addView(Ui.tv(this, "排序", 12, Ui.SUB));
        sortBar.addView(Ui.hspacer(this, 8));
        sortChip = Ui.text(this, "", 12, Ui.PRI, true);
        sortChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        sortChip.setOnClickListener(v -> {
            sortDesc = !sortDesc;
            WrongBook.setSortDesc(this, sortDesc);
            paintSort();
            renderList();
        });
        sortBar.addView(sortChip);
        sortBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView clear = Ui.tv(this, "清空已掌握", 12, 0xFFB4BAC5);
        clear.setPadding(dp(10), dp(8), dp(4), dp(8));
        clear.setOnClickListener(v -> confirmClear());
        sortBar.addView(clear);
        p.addView(Ui.spacer(this, 10));
        p.addView(sortBar);

        p.addView(Ui.spacer(this, 14));
        listBox = Ui.col(this);
        p.addView(listBox);

        sv.addView(p);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        TextView pdf = Ui.text(this, "导出 PDF", 15, Ui.PRI, true);
        pdf.setGravity(Gravity.CENTER);
        pdf.setBackground(Ui.roundStroke(this, Color.WHITE, 24, Ui.PRI));
        pdf.setOnClickListener(v -> go(PdfExportActivity.class));
        bar.addView(pdf, new LinearLayout.LayoutParams(0, dp(48), 1f));
        bar.addView(Ui.hspacer(this, 10));
        bar.addView(Ui.btn(this, "错题重练", Ui.PRI, Color.WHITE, 48, v -> startRetrain("")),
                new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(bar);

        sortDesc = WrongBook.sortDesc(this);
        paintSort();
        renderStat();
        renderList();
    }

    private void paintSort() {
        if (sortChip == null) return;
        sortChip.setText(sortDesc ? "最新在前 ↓ 点此切换" : "最早在前 ↑ 点此切换");
        sortChip.setBackground(Ui.roundStroke(this, 0xFFEAF0FF, 14, 0xFFC9D8FF));
    }

    private void confirmClear() {
        int n = 0;
        for (WrongBook.E e : WrongBook.all(this)) if (e.mastered) n++;
        if (n == 0) {
            toast("还没有已掌握的错题");
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("清空已掌握")
                .setMessage("将删除 " + n + " 道已掌握的错题记录，待重练的错题不受影响。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> {
                    int k = WrongBook.clearMastered(this);
                    toast("已清空 " + k + " 道");
                    renderStat();
                    renderList();
                })
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderStat();
        renderList();
    }

    private void startRetrain(String kid) {
        String sc = "全部".equals(filter) ? "" : filter;
        if (WrongBook.pool(this, kid, sc).isEmpty()) {
            toast(("全部".equals(filter) ? "" : ("「" + filter + "」")) + "没有待重练的错题，去练几道新题吧");
            return;
        }
        go(PracticeActivity.class, "mode", "错题重练", "kid", kid, "subject", sc);
    }

    private void renderStat() {
        if (statBox == null) return;
        statBox.removeAllViews();
        String sc = "全部".equals(filter) ? "" : filter;
        int total = WrongBook.total(this, sc), pending = WrongBook.pending(this, sc);
        LinearLayout stat = Ui.col(this);
        stat.setBackground(Ui.gradient(this, new int[]{0xFF5C8DFF, 0xFF2F6BFF}, 18));
        Ui.pad(stat, this, 16, 16, 16, 16);
        stat.addView(Ui.tv(this, ("全部".equals(filter) ? "全部学科" : filter) + " · 答错自动收录，重练答对记为已掌握", 12, 0xE6FFFFFF));
        stat.addView(Ui.spacer(this, 6));
        stat.addView(Ui.strong(this, "共收录 " + total + " 道错题", 20, Color.WHITE));
        stat.addView(Ui.spacer(this, 14));
        LinearLayout rowStat = Ui.row(this);
        rowStat.addView(statCell(String.valueOf(pending), "待重练"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rowStat.addView(statCell(String.valueOf(WrongBook.weeklyNew(this)), "近 7 天新增"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rowStat.addView(statCell(WrongBook.masteredRate(this, sc) + "%", "掌握率"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stat.addView(rowStat);
        statBox.addView(stat);
    }

    private void paintChips() {
        for (int i = 0; i < chips.length; i++) {
            boolean on = FILTERS[i].equals(filter);
            chips[i].setTextColor(on ? Color.WHITE : 0xFF4A4F59);
            chips[i].setBackground(on ? Ui.round(this, Ui.PRI, 15) : Ui.roundStroke(this, Color.WHITE, 15, 0xFFE6E9F0));
        }
    }

    private void renderList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        List<WrongBook.E> items = WrongBook.sorted(this, sortDesc);
        int shown = 0;
        for (WrongBook.E e : items) {
            if (!"全部".equals(filter) && !filter.equals(subjectOf(e))) continue;
            shown++;
            listBox.addView(card(e));
            listBox.addView(Ui.spacer(this, 10));
        }
        if (shown == 0) {
            TextView empty = Ui.tv(this, "这个学科还没有错题，继续加油 ~", 13, Ui.SUB);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(30), 0, dp(30));
            listBox.addView(empty);
        }
    }

    private String subjectOf(WrongBook.E e) {
        if (e.subject != null && e.subject.length() > 0) return e.subject;
        if (WrongBook.isChapter(e)) {
            String s = ChapterBank.subjectOf(e.kid.substring(1));
            if (s.length() > 0) return s;
        }
        Knowledge k = Knowledge.byId(e.kid);
        return k == null ? "综合" : k.subject;
    }

    private View card(final WrongBook.E e) {
        LinearLayout c = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.tag(this, subjectOf(e), Ui.PRI));
        h.addView(Ui.hspacer(this, 6));
        if (WrongBook.isChapter(e)) {
            h.addView(Ui.tag(this, "章测试", 0xFFF5A623));
            h.addView(Ui.hspacer(this, 6));
        }
        if (!"人教版".equals(WrongBook.editionOf(e))) {
            h.addView(Ui.tag(this, WrongBook.editionOf(e), 0xFF7A5CFF));
            h.addView(Ui.hspacer(this, 6));
        }
        if ("作业批改".equals(e.source)) h.addView(Ui.tag(this, "作业批改", 0xFF7A5CFF));
        h.addView(Ui.hspacer(this, 8));
        if (e.mastered) {
            h.addView(Ui.tag(this, "已掌握", Ui.GREEN));
            h.addView(Ui.hspacer(this, 8));
        } else if (e.count > 1) {
            h.addView(Ui.tag(this, "错 " + e.count + " 次", Ui.RED));
            h.addView(Ui.hspacer(this, 8));
        }
        h.addView(Ui.tv(this, e.knowledge, 11, Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(h);
        // 时间单独一行、精确到秒（老数据只有日期时原样显示）
        c.addView(Ui.spacer(this, 6));
        c.addView(Ui.tv(this, e.last, 10, 0xFFB4BAC5));
        c.addView(Ui.spacer(this, 10));
        TextView q = Ui.tv(this, e.stem, 14, Ui.TXT);
        q.setMaxLines(3);
        q.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(q);
        c.addView(Ui.spacer(this, 10));
        c.addView(Ui.divider(this));
        c.addView(Ui.spacer(this, 8));
        LinearLayout f = Ui.row(this);
        f.addView(Ui.tv(this, "查看解析 ›", 12, Ui.PRI));
        f.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView retrain = Ui.tv(this, e.options == null ? "仅查看" : "重练这道题", 12, 0xFFF5A623);
        retrain.setOnClickListener(v -> {
            if (e.options == null) {
                toast("这道题只有文字记录，暂时不能重做");
                return;
            }
            if (e.mastered) {
                toast("已标记掌握，想再做这类题请点右上角「高频错题」");
                return;
            }
            go(PracticeActivity.class, "mode", "错题重练", "kid", e.kid, "subject", subjectOf(e));
        });
        f.addView(retrain);
        c.addView(f);
        c.setOnClickListener(v -> {
            Intent i = new Intent(this, WrongBookDetailActivity.class);
            i.putExtra("id", e.id);
            startActivity(i);
        });
        return c;
    }

    private View statCell(String num, String label) {
        LinearLayout l = Ui.col(this);
        l.addView(Ui.strong(this, num, 18, Color.WHITE));
        l.addView(Ui.tv(this, label, 11, 0xCCFFFFFF));
        return l;
    }
}
