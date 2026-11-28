package com.gglai.android.xiaoben;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 学情报告：总评、四项指标、各科成绩趋势与掌握度、已学知识点、提分建议（可一键生成巩固练习）。
 * 全部数据来自 Stats / WrongBook 的本地真实记录，不伪造分数。
 */
public class ReportActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "学情报告", "复制周报", v -> copyReport());

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 24);

        int answered = Stats.answered(this);
        int correct = Stats.correct(this);
        int rate = answered == 0 ? 0 : (int) Math.round(correct * 100.0 / answered);
        int pending = WrongBook.pending(this);
        int learned = Stats.learnedPoints(this);
        int totalPoints = Knowledge.count();

        // ---------- 总评 ----------
        LinearLayout hero = Ui.col(this);
        hero.setBackground(Ui.gradient(this, new int[]{0xFFFFC53D, 0xFFF5A623}, 18));
        Ui.pad(hero, this, 18, 18, 18, 18);
        hero.addView(Ui.tv(this, "学习总评", 13, 0x99000000));
        hero.addView(Ui.spacer(this, 4));
        LinearLayout scoreRow = Ui.row(this);
        scoreRow.setGravity(Gravity.BOTTOM);
        scoreRow.addView(Ui.strong(this, String.valueOf(rate), 40, Color.WHITE));
        scoreRow.addView(Ui.hspacer(this, 6));
        scoreRow.addView(Ui.tv(this, "分", 16, Color.WHITE));
        hero.addView(scoreRow);
        hero.addView(Ui.spacer(this, 6));
        hero.addView(Ui.tv(this, answered == 0
                ? "还没有作答记录，先做一组练习就能看到分数"
                : ("综合正确率 · 已作答 " + answered + " 题 · 连续 " + Stats.streak(this) + " 天"), 12, 0xCC000000));
        p.addView(hero);

        // ---------- 四项指标 ----------
        p.addView(Ui.spacer(this, 10));
        LinearLayout metrics = Ui.card(this);
        LinearLayout mr = Ui.row(this);
        mr.addView(metric(String.valueOf(answered), "做题数"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mr.addView(metric(rate + "%", "正确率"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mr.addView(metric(String.valueOf(pending), "待攻克错题"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mr.addView(metric(String.valueOf(Stats.streak(this)), "连续天数"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metrics.addView(mr);
        p.addView(metrics);

        // ---------- 成绩趋势（按学科） ----------
        Map<String, int[]> bySubject = Stats.perSubject(this);
        p.addView(Ui.spacer(this, 16));
        p.addView(sectionTitle("📈", "成绩趋势"));
        p.addView(Ui.spacer(this, 8));
        LinearLayout trend = Ui.card(this);
        if (bySubject.isEmpty()) {
            trend.addView(Ui.tv(this, "还没有分学科记录，做完练习后这里会出现每科的正确率。", 12, Ui.SUB));
        } else {
            List<String[]> rows = new ArrayList<String[]>();
            for (Map.Entry<String, int[]> e : bySubject.entrySet()) {
                int a = e.getValue()[0], ok = e.getValue()[1];
                rows.add(new String[]{e.getKey(), String.valueOf(a), String.valueOf(a == 0 ? 0 : Math.round(ok * 100f / a))});
            }
            Collections.sort(rows, new Comparator<String[]>() {
                @Override
                public int compare(String[] x, String[] y) {
                    return Integer.parseInt(y[1]) - Integer.parseInt(x[1]);
                }
            });
            for (String[] r : rows) trend.addView(barRow(r[0], Integer.parseInt(r[2]), r[1] + " 题"));
        }
        p.addView(trend);

        // ---------- 各科掌握度 ----------
        p.addView(Ui.spacer(this, 16));
        p.addView(sectionTitle("📚", "各科掌握度"));
        p.addView(Ui.spacer(this, 8));
        LinearLayout mastery = Ui.card(this);
        for (String s : Knowledge.SUBJECTS) {
            int[] v = bySubject.get(s);
            int pct = v == null || v[0] == 0 ? 0 : (int) Math.round(v[1] * 100.0 / v[0]);
            mastery.addView(barRow(s, pct, v == null || v[0] == 0 ? "未练习" : ("练 " + v[0] + " 题")));
        }
        p.addView(mastery);

        // ---------- 已学知识点 ----------
        p.addView(Ui.spacer(this, 16));
        LinearLayout learnedCard = Ui.card(this);
        LinearLayout lh = Ui.row(this);
        lh.addView(Ui.strong(this, "已学知识点", 14, Ui.TXT));
        lh.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        lh.addView(Ui.tv(this, learned + " / " + totalPoints, 13, 0xFFF5A623));
        learnedCard.addView(lh);
        learnedCard.addView(Ui.spacer(this, 10));
        View lp = Ui.progress(this, totalPoints == 0 ? 0 : Math.min(100, learned * 100 / totalPoints), 0xFFF5A623, 7);
        learnedCard.addView(lp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(7)));
        learnedCard.addView(Ui.spacer(this, 8));
        learnedCard.addView(Ui.tv(this, learned == 0
                ? "还没开始系统学，去「知识学习」按人教版目录挑一章开始。"
                : "还有 " + (totalPoints - learned) + " 个知识点没练过，优先补没练过的章节更快提分。", 12, Ui.SUB));
        p.addView(learnedCard);

        // ---------- 提分建议 ----------
        p.addView(Ui.spacer(this, 16));
        p.addView(sectionTitle("💡", "提分建议"));
        p.addView(Ui.spacer(this, 8));
        LinearLayout advice = Ui.card(this);
        List<String[]> weak = weakPoints();
        if (weak.isEmpty()) {
            advice.addView(Ui.tv(this, "暂无足够数据（每个考点至少练 2 题才会判定薄弱）。先抽一组题热身，建议从数学「一次函数」或物理「密度及其测量」开始。", 12, Ui.SUB));
            advice.addView(Ui.spacer(this, 10));
            LinearLayout btns = Ui.row(this);
            btns.addView(Ui.btn(this, "练数学一组", Ui.PRI, Color.WHITE, 42, v -> go(PracticeActivity.class, "subject", "数学")),
                    new LinearLayout.LayoutParams(0, dp(42), 1f));
            btns.addView(Ui.hspacer(this, 8));
            btns.addView(Ui.btn(this, "练物理一组", Color.WHITE, Ui.PRI, 42, v -> go(PracticeActivity.class, "subject", "物理")),
                    new LinearLayout.LayoutParams(0, dp(42), 1f));
            advice.addView(btns);
        } else {
            for (String[] w : weak) {   // {kid, title, subject, tried, correctRate}
                advice.addView(adviceRow(w));
                advice.addView(Ui.spacer(this, 10));
            }
            advice.addView(Ui.tv(this, "按正确率从低到高排；点「生成巩固练习」会按该考点抽 10 道题，做完自动记入本报告。", 11, Ui.SUB));
        }
        p.addView(advice);

        // ---------- 底部 ----------
        p.addView(Ui.spacer(this, 18));
        LinearLayout acts = Ui.row(this);
        acts.addView(Ui.btn(this, "复制周报", Color.WHITE, Ui.PRI, 46, v -> copyReport()),
                new LinearLayout.LayoutParams(0, dp(46), 1f));
        acts.addView(Ui.hspacer(this, 10));
        acts.addView(Ui.btn(this, "导出错题 PDF", 0xFFF0F4FF, Ui.PRI, 46, v -> go(PdfExportActivity.class)),
                new LinearLayout.LayoutParams(0, dp(46), 1f));
        p.addView(acts);

        sv.addView(p);
    }

    private View metric(String num, String label) {
        LinearLayout l = Ui.col(this);
        l.addView(Ui.strong(this, num, 18, 0xFFF5A623));
        l.addView(Ui.tv(this, label, 11, Ui.SUB));
        return l;
    }

    private View sectionTitle(String emoji, String title) {
        LinearLayout h = Ui.row(this);
        h.addView(Ui.text(this, emoji, 14, Ui.TXT, false));
        h.addView(Ui.hspacer(this, 6));
        h.addView(Ui.strong(this, title, 15, Ui.TXT));
        return h;
    }

    /** 一行：名称 + 进度条 + 右侧数值 */
    private View barRow(String name, int pct, String right) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, dp(7), 0, dp(7));
        r.addView(Ui.tv(this, name, 13, Ui.TXT), new LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT));
        View bar = Ui.progress(this, pct, pct >= 80 ? 0xFF3DBE7B : (pct >= 50 ? 0xFFF5A623 : 0xFFE85D5D), 6);
        r.addView(bar, new LinearLayout.LayoutParams(0, dp(6), 1f));
        r.addView(Ui.tv(this, pct + "%", 12, Ui.SUB), new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(Ui.tv(this, right, 11, 0xFFB4BAC5), new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    /** 薄弱考点：练过 ≥2 题、正确率升序，取前 3 */
    private List<String[]> weakPoints() {
        List<String[]> r = new ArrayList<String[]>();
        for (Map.Entry<String, int[]> e : Stats.perKid(this).entrySet()) {
            Knowledge k = Knowledge.byId(e.getKey());
            if (k == null) continue;
            int a = e.getValue()[0], ok = e.getValue()[1];
            if (a < 2) continue;
            int pct = (int) Math.round(ok * 100.0 / a);
            r.add(new String[]{k.id, k.title, k.subject, String.valueOf(a), String.valueOf(pct)});
        }
        Collections.sort(r, new Comparator<String[]>() {
            @Override
            public int compare(String[] x, String[] y) {
                return Integer.parseInt(x[4]) - Integer.parseInt(y[4]);
            }
        });
        return r.size() > 3 ? r.subList(0, 3) : r;
    }

    private View adviceRow(String[] w) {
        final String kid = w[0];
        int pct = Integer.parseInt(w[4]);
        LinearLayout c = Ui.col(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.tag(this, w[2], Ui.PRI));
        h.addView(Ui.hspacer(this, 6));
        h.addView(Ui.strong(this, w[1], 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(Ui.tv(this, pct + "%", 13, 0xFFE85D5D));
        c.addView(h);
        c.addView(Ui.spacer(this, 5));
        String tip;
        if (pct < 40) tip = "基础还比较虚：先回看这个知识点的讲解 + 易错点，再做同类题，别直接刷难题。";
        else if (pct < 70) tip = "会一半但容易掉坑：重点看易错点，把错题重练到连续答对。";
        else tip = "基本会了，做变式题拉开难度，注意书写与检验。";
        c.addView(Ui.tv(this, "已练 " + w[3] + " 题 · 正确率 " + pct + "%。" + tip, 12, Ui.SUB));
        c.addView(Ui.spacer(this, 8));
        LinearLayout btns = Ui.row(this);
        btns.addView(Ui.btn(this, "生成巩固练习", Ui.PRI, Color.WHITE, 40,
                v -> go(PracticeActivity.class, "kid", kid)), new LinearLayout.LayoutParams(0, dp(40), 1f));
        btns.addView(Ui.hspacer(this, 8));
        btns.addView(Ui.btn(this, "回看知识点", Color.WHITE, Ui.PRI, 40,
                v -> go(KnowledgeActivity.class, "kid", kid)), new LinearLayout.LayoutParams(0, dp(40), 1f));
        c.addView(btns);
        return c;
    }

    private void copyReport() {
        int answered = Stats.answered(this);
        int rate = answered == 0 ? 0 : (int) Math.round(Stats.correct(this) * 100.0 / answered);
        StringBuilder sb = new StringBuilder();
        sb.append("【小笨AI 学情报告】").append(new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date())).append("\n");
        sb.append("总评 ").append(rate).append(" 分（已作答 ").append(answered).append(" 题）\n");
        sb.append("待攻克错题 ").append(WrongBook.pending(this)).append(" 道 · 连续学习 ").append(Stats.streak(this)).append(" 天\n");
        sb.append("已学知识点 ").append(Stats.learnedPoints(this)).append(" / ").append(Knowledge.count()).append("\n");
        Map<String, int[]> sub = Stats.perSubject(this);
        if (!sub.isEmpty()) {
            sb.append("各科正确率：");
            for (String s : Knowledge.SUBJECTS) {
                int[] v = sub.get(s);
                if (v == null || v[0] == 0) continue;
                sb.append(s).append(" ").append(Math.round(v[1] * 100f / v[0])).append("%；");
            }
            sb.append("\n");
        }
        List<String[]> w = weakPoints();
        if (!w.isEmpty()) {
            sb.append("优先补：");
            for (String[] x : w) sb.append(x[1]).append("（").append(x[4]).append("%）、");
            sb.append("\n");
        }
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("学情报告", sb.toString()));
            toast("周报已复制，可以直接发给家长或老师");
        } catch (Throwable t) {
            toast("复制失败，稍后再试");
        }
    }
}
