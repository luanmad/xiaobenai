package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 错题详情：展示题干、选项（标出正确答案）、解析、举一反三。 */
public class WrongBookDetailActivity extends BaseActivity {

    private static class Holder { String rel = ""; }
    private final Holder progress = new Holder();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        final String id = getIntent().getStringExtra("id");
        final WrongBook.E e = WrongBook.byId(this, id);

        LinearLayout root = root();
        header(root, "错题详情", "删除", v -> {
            if (e == null) {
                finish();
                return;
            }
            WrongBook.delete(this, e.id);
            toast("已从错题本移除");
            finish();
        });

        if (e == null) {
            ScrollView sv0 = scroll(root);
            LinearLayout p0 = Ui.col(this);
            p0.addView(Ui.tv(this, "错题不存在或已被删除", 13, Ui.SUB));
            sv0.addView(p0);
            return;
        }

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        LinearLayout q = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.tag(this, e.subject.isEmpty() ? "综合" : e.subject, Ui.PRI));
        h.addView(Ui.hspacer(this, 8));
        h.addView(Ui.tag(this, e.knowledge.isEmpty() ? "未分类" : e.knowledge, 0xFF7A5CFF));
        h.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        h.addView(Ui.tv(this, e.mastered ? "已掌握" : ("错 " + e.count + " 次"), 11, e.mastered ? Ui.GREEN : Ui.RED));
        q.addView(h);
        q.addView(Ui.spacer(this, 12));
        TextView stem = Ui.strong(this, e.stem, 16, Ui.TXT);
        stem.setLineSpacing(dp(6), 1f);
        q.addView(stem);
        q.addView(Ui.spacer(this, 6));
        q.addView(Ui.tv(this, "来源 " + e.source + " · 难度 " + e.level + " · 最近 " + e.last, 11, Ui.SUB));
        p.addView(q);

        if (e.options != null && e.options.length > 0) {
            p.addView(Ui.spacer(this, 12));
            LinearLayout opts = Ui.card(this);
            opts.addView(Ui.strong(this, "选项", 14, Ui.TXT));
            opts.addView(Ui.spacer(this, 8));
            for (int i = 0; i < e.options.length; i++) {
                boolean right = i == e.correct;
                TextView o = Ui.tv(this, e.options[i], 14, right ? Ui.GREEN : Ui.TXT);
                o.setPadding(dp(12), dp(10), dp(12), dp(10));
                o.setBackground(right ? Ui.roundStroke(this, 0xFFE9FBF2, 12, Ui.GREEN)
                        : Ui.round(this, 0xFFF7F8FB, 12));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, 0, dp(8));
                opts.addView(o, lp);
            }
            p.addView(opts);
        }

        p.addView(Ui.spacer(this, 12));
        LinearLayout rightBox = Ui.card(this);
        rightBox.addView(Ui.strong(this, "正确答案", 14, Ui.TXT));
        rightBox.addView(Ui.spacer(this, 8));
        String answer = (e.options != null && e.correct >= 0 && e.correct < e.options.length)
                ? e.options[e.correct] : "见解析";
        rightBox.addView(Ui.tv(this, answer, 15, Ui.GREEN));
        p.addView(rightBox);

        p.addView(Ui.spacer(this, 12));
        LinearLayout ex = Ui.card(this);
        ex.addView(Ui.strong(this, "解析", 14, Ui.TXT));
        ex.addView(Ui.spacer(this, 8));
        TextView a = Ui.tv(this, e.analysis, 13, 0xFF4A4F59);
        a.setLineSpacing(dp(6), 1f);
        ex.addView(a);
        p.addView(ex);

        if (e.extend != null && e.extend.length() > 0) {
            p.addView(Ui.spacer(this, 12));
            LinearLayout tip = Ui.col(this);
            tip.setBackground(Ui.round(this, 0xFFFFF6E3, 12));
            Ui.pad(tip, this, 12, 12, 12, 12);
            tip.addView(Ui.strong(this, "举一反三", 13, 0xFF8A6D2E));
            tip.addView(Ui.spacer(this, 6));
            TextView x = Ui.tv(this, e.extend, 12, 0xFF8A6D2E);
            x.setLineSpacing(dp(5), 1f);
            tip.addView(x);
            p.addView(tip);
        }

        // 相关考点：只有能确定关联时才出现，避免随便挂一个不相干的考点
        final String rel = Link.knowledgeIdOf(e);
        progress.rel = rel;
        p.addView(Ui.spacer(this, 12));
        if (rel.length() > 0) {
            final Knowledge lk = Knowledge.byId(rel);
            LinearLayout kc = Ui.card(this);
            LinearLayout kh = Ui.row(this);
            kh.addView(Ui.strong(this, "相关考点", 14, Ui.TXT));
            kh.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            kh.addView(Ui.tag(this, lk.subject, Ui.PRI));
            kc.addView(kh);
            kc.addView(Ui.spacer(this, 8));
            kc.addView(Ui.strong(this, lk.title, 15, 0xFF7A5CFF));
            kc.addView(Ui.spacer(this, 4));
            kc.addView(Ui.tv(this, lk.intro, 12, Ui.SUB));
            kc.addView(Ui.spacer(this, 10));
            LinearLayout ka = Ui.row(this);
            TextView look = Ui.text(this, "回看知识点讲解 ›", 13, 0xFF7A5CFF, true);
            look.setOnClickListener(v -> go(KnowledgeActivity.class, "kid", rel));
            ka.addView(look);
            ka.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            TextView variant = Ui.text(this, "举一反三 · 练变式题 ›", 13, 0xFFF5A623, true);
            variant.setOnClickListener(v -> go(PracticeActivity.class, "kid", rel));
            ka.addView(variant);
            kc.addView(ka);
            kc.setOnClickListener(v -> go(KnowledgeActivity.class, "kid", rel));
            p.addView(kc);

            if (lk.extend != null && lk.extend.length() > 0) {
                p.addView(Ui.spacer(this, 10));
                LinearLayout ext = Ui.col(this);
                ext.setBackground(Ui.round(this, 0xFFFFF6E3, 12));
                Ui.pad(ext, this, 12, 12, 12, 12);
                ext.addView(Ui.strong(this, "这个考点的举一反三（变式题 + 答案）", 13, 0xFF8A6D2E));
                ext.addView(Ui.spacer(this, 6));
                TextView xv = Ui.tv(this, lk.extend, 12, 0xFF8A6D2E);
                xv.setLineSpacing(dp(5), 1f);
                ext.addView(xv);
                p.addView(ext);
            }
        } else {
            LinearLayout kc = Ui.card(this);
            kc.addView(Ui.strong(this, "相关考点", 14, Ui.TXT));
            kc.addView(Ui.spacer(this, 6));
            kc.addView(Ui.tv(this, "这道题暂时没匹配到确定的考点，不做硬性关联。可以问 AI 让它指出对应的知识点，再回「知识学习」里补一遍。", 12, Ui.SUB));
            kc.addView(Ui.spacer(this, 8));
            TextView ask = Ui.text(this, "问 AI：这道题考哪个知识点 ›", 12, Ui.PRI, true);
            ask.setOnClickListener(v -> go(AIChatActivity.class, "question",
                    "这道题考的是哪个考点？请指出对应的教材章节并给出一句最关键的解题思路：" + e.stem));
            kc.addView(ask);
            p.addView(kc);
        }

        sv.addView(p);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        TextView ai = Ui.text(this, "问 AI 讲解", 15, Ui.PRI, true);
        ai.setGravity(Gravity.CENTER);
        ai.setBackground(Ui.roundStroke(this, Color.WHITE, 24, Ui.PRI));
        ai.setOnClickListener(v -> go(AIChatActivity.class, "question", e.stem));
        bar.addView(ai, new LinearLayout.LayoutParams(0, dp(48), 1f));
        bar.addView(Ui.hspacer(this, 10));
        TextView retrain = Ui.text(this, e.options == null ? "去同类重练" : "重练这道题", 15, Color.WHITE, true);
        retrain.setGravity(Gravity.CENTER);
        retrain.setBackground(Ui.round(this, Ui.PRI, 24));
        retrain.setText(progress.rel.length() > 0 ? "练同类变式题" : "去同类重练");
        retrain.setOnClickListener(v -> {
            if (e.options != null && !WrongBook.pool(this, e.kid).isEmpty()) {
                go(PracticeActivity.class, "mode", "错题重练", "kid", e.kid);
                return;
            }
            if (progress.rel.length() > 0) {
                go(PracticeActivity.class, "kid", progress.rel);
                return;
            }
            go(WrongFrequentActivity.class);
        });
        bar.addView(retrain, new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(bar);
    }
}
