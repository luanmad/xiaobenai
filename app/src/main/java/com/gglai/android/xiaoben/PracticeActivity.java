package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 练习答题（对应 ExerciseOralActivity / ExerciseResultActivity 的流程壳）。 */
public class PracticeActivity extends BaseActivity {

    private LinearLayout content;
    private List<Data.Q> qs = new ArrayList<Data.Q>();
    private TextView titleView;
    private int index = 0, correct = 0;
    private long startAt = 0;
    private boolean answered = false;
    private boolean retrain = false;
    private String baseKid = null;   // 「刷这组题」进入时的考点，用于区分本节题 / 同章巩固题
    private String chapterKey = null; // 「本章测试」进入时的章 key：题目来自独立章节题库

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        startAt = System.currentTimeMillis();
        String kid = getIntent().getStringExtra("kid");
        String subject = getIntent().getStringExtra("subject");
        String mode = getIntent().getStringExtra("mode");
        String ckey = getIntent().getStringExtra("ckey");
        retrain = mode != null && mode.contains("重练");
        if (!retrain && ckey != null && ckey.length() > 0) {
            // 章节综合测试：只从该章专属题库组卷（不是小节原题的拼接）
            chapterKey = ckey;
            qs = ChapterBank.forChapter(ckey, 12);
            if (qs.isEmpty()) {
                toast("这一章还没有章节测试题，先用「刷这组题」练小节题吧");
                finish();
                return;
            }
        } else
        if (retrain) {
            // 错题重练：只从待重练池里组卷（真实错题，不是随机抽题）
            // 带学科；limit 由入口决定：单考点 10，「重练全部」按待重练总数
            qs = WrongBook.poolQuestions(this, subject, kid, getIntent().getIntExtra("limit", 10));
            if (qs.isEmpty()) {
                toast("没有待重练的错题，先去练几道新题吧");
                finish();
                return;
            }
        } else {
            if (kid != null && kid.length() > 0) {
                baseKid = kid;
                qs = Bank.forKidFill(kid, 10);
                if (qs.isEmpty()) {
                    toast("本节暂时还没有题，去「导入」补几道吧");
                    finish();
                    return;
                }
            } else if (subject != null && subject.length() > 0) qs = Bank.bySubjectFill(subject, Profile.editionCode(this, subject), 10);
            else qs = Bank.mixed(15);
            if (qs.size() > 15) {
                List<Data.Q> cut = new ArrayList<Data.Q>();
                for (int i = 0; i < 15; i++) cut.add(qs.get(i));
                qs = cut;
            }
        }

        LinearLayout root = root();

        LinearLayout head = Ui.row(this);
        head.setBackgroundColor(Color.WHITE);
        Ui.pad(head, this, 12, 10, 12, 10);
        TextView close = Ui.text(this, "✕", 19, 0xFF9AA0AA, false);
        close.setPadding(dp(6), dp(6), dp(10), dp(6));
        close.setOnClickListener(v -> finish());
        head.addView(close);

        titleView = Ui.strong(this, "1/5", 16, Ui.TXT);
        titleView.setGravity(Gravity.CENTER);
        head.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView timer = Ui.tv(this, "⏱ 00:00", 12, Ui.SUB);
        head.addView(timer);
        root.addView(head);
        root.addView(Ui.divider(this));
        String scope = scopeText();
        if (scope.length() > 0) {
            TextView note = Ui.tv(this, scope, 11, Ui.SUB);
            note.setLineSpacing(dp(3), 1f);
            note.setBackgroundColor(0xFFF6F7FB);
            note.setPadding(dp(14), dp(7), dp(14), dp(7));
            root.addView(note);
            root.addView(Ui.divider(this));
        }

        content = Ui.col(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(content);

        renderQuestion();
        startTimer(timer);
    }

    /** 顶部说明：这一组题到底覆盖了哪一节，避免和知识点对不上 */
    private String scopeText() {
        if (retrain || qs.isEmpty()) return "";
        if (chapterKey != null) {
            return chapterKeyHead() + "本组 " + qs.size() + " 题 · 本章专属新题（不含小节原题）";
        }
        if (baseKid == null) return "";
        Knowledge k = Knowledge.byId(baseKid);
        if (k == null) return "";
        String sec = Textbook.sectionNo(baseKid);
        int inSec = 0;
        for (Data.Q q : qs) {
            if (sec.length() > 0 && sec.equals(Textbook.sectionNo(q.kid))) inSec++;
        }
        String head = sec.length() > 0
                ? ("第" + sec + "节　" + Textbook.sectionTitle(k.subject, k.term, sec, k.edition) + "　·　")
                : (k.term + "　·　");
        return head + "本组 " + qs.size() + " 题，全部来自本小节";
    }

    /** 章节测试顶部：学科 + 学期 + 章名 */
    private String chapterKeyHead() {
        for (Knowledge k : Knowledge.ALL) {
            String ck = ChapterBank.keyOf(k.subject, k.term, Textbook.chapterOf(k.id));
            if (ck.equals(chapterKey)) return k.subject + " · " + k.term + " · " + ChapterBank.chapterName(chapterKey) + "　·　";
        }
        return ChapterBank.chapterName(chapterKey).length() > 0
                ? (ChapterBank.chapterName(chapterKey) + "　·　") : "";
    }

    private void startTimer(final TextView timer) {
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || timer.getParent() == null) return;
                int s = (int) ((System.currentTimeMillis() - startAt) / 1000);
                timer.setText(String.format("⏱ %02d:%02d", s / 60, s % 60));
                new Handler(Looper.getMainLooper()).postDelayed(this, 1000L);
            }
        }, 1000L);
    }

    private void renderQuestion() {
        answered = false;
        content.removeAllViews();
        if (index >= qs.size()) {
            renderResult();
            return;
        }
        titleView.setText((index + 1) + "/" + qs.size());
        Data.Q q = qs.get(index);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 16, 16, 16, 20);

        LinearLayout card = Ui.card(this);
        LinearLayout tagRow = Ui.row(this);
        String tagText = retrain ? "错题重练" : (chapterKey != null ? "章节测试" : "知识点练习");
        String subTag = "", knTag = "";
        if (retrain) {
            subTag = q.subject == null ? "" : q.subject.trim();
            if (q.kid != null && q.kid.startsWith("@")) {
                if (subTag.length() == 0) subTag = ChapterBank.subjectOf(q.kid.substring(1));
                knTag = ChapterBank.chapterName(q.kid.substring(1));
            } else {
                Knowledge k = Knowledge.byId(q.kid);
                if (k != null) {
                    if (subTag.length() == 0) subTag = k.subject;
                    knTag = k.title;
                }
            }
            if (subTag.length() > 0) {
                tagRow.addView(Ui.tag(this, subTag, 0xFF7A5CFF));
                tagRow.addView(Ui.hspacer(this, 6));
            }
        }
        tagRow.addView(Ui.tag(this, tagText, Ui.PRI));
        tagRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        tagRow.addView(Ui.tag(this, "难度 " + q.level, 0xFFF5A623));
        tagRow.addView(Ui.hspacer(this, 6));
        tagRow.addView(Ui.tv(this, q.typeName(), 11, Ui.SUB));
        card.addView(tagRow);
        if (knTag.length() > 0) {
            card.addView(Ui.spacer(this, 8));
            card.addView(Ui.tv(this, knTag, 11, 0xFF8A90A0));
        }
        card.addView(Ui.spacer(this, 14));
        TextView stem = Ui.strong(this, q.stem, 17, Ui.TXT);
        stem.setLineSpacing(dp(6), 1f);
        card.addView(stem);
        if (q.image != null && q.image.length() > 0) {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            iv.setContentDescription("题干配图");
            Ui.loadFigure(this, q.image, iv);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(10);
            card.addView(iv, lp);
        }
        p.addView(card);

        p.addView(Ui.spacer(this, 16));

        final TextView[] opts = new TextView[q.options.length];
        final boolean[] picked = new boolean[q.options.length];
        for (int i = 0; i < q.options.length; i++) {
            final int idx = i;
            TextView opt = Ui.tv(this, q.options[i], 15, Ui.TXT);
            opt.setPadding(dp(16), dp(16), dp(16), dp(16));
            opt.setBackground(Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
            opt.setClickable(true);
            opt.setOnClickListener(v -> {
                if (q.isMulti()) {
                    if (answered) return;
                    picked[idx] = !picked[idx];
                    opt.setBackground(Ui.roundStroke(this,
                            picked[idx] ? 0xFFEAF0FF : Color.WHITE, 14,
                            picked[idx] ? Ui.PRI : 0xFFE6E9F0));
                    opt.setTextColor(picked[idx] ? Ui.PRI : Ui.TXT);
                } else {
                    choose(idx, opts);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(10));
            p.addView(opt, lp);
            opts[i] = opt;
        }

        if (q.isMulti()) {
            p.addView(Ui.spacer(this, 2));
            p.addView(Ui.btn(this, "提交答案", Ui.PRI, Color.WHITE, 46, v -> judgeMulti(picked, opts)),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
            p.addView(Ui.spacer(this, 8));
            p.addView(Ui.tv(this, "多选题：选齐所有正确项后提交，多选或少选都算错", 11, Ui.SUB));
        }

        p.addView(Ui.spacer(this, 6));
        final LinearLayout feedback = Ui.col(this);
        p.addView(feedback);

        sv.addView(p);
        content.addView(sv);
    }

    private void choose(int idx, TextView[] opts) {
        if (answered) return;
        Data.Q q = qs.get(index);
        boolean[] sel = new boolean[opts.length];
        sel[idx] = true;                       // 单选也要记住“我点了哪个”，答错时标红
        finishJudge(idx == q.correct, opts, sel);
    }

    private void judgeMulti(boolean[] picked, TextView[] opts) {
        if (answered) return;
        Data.Q q = qs.get(index);
        boolean any = false;
        for (boolean b : picked) any = any || b;
        if (!any) {
            toast("先选上你认为正确的选项");
            return;
        }
        finishJudge(q.isRightPick(picked), opts, picked);
    }

    /** 判定 + 展示解析 + 收录错题；picked 为多选的勾选状态（单选传 null） */
    private void finishJudge(boolean right, TextView[] opts, boolean[] picked) {
        answered = true;
        Data.Q q = qs.get(index);
        if (right) correct++;
        Stats.recordAnswer(this, q.kid, right);
        if (retrain) {
            WrongBook.mark(this, q.stem, right);      // 重练答对 → 标记已掌握
        } else if (!right) {
            WrongBook.add(this, q);                    // 练习答错 → 自动收录错题本
        }

        for (int i = 0; i < opts.length; i++) {
            TextView opt = opts[i];
            opt.setClickable(false);
            boolean wasPicked = picked != null && picked[i];
            if (q.isRightIndex(i)) {
                opt.setBackground(Ui.roundStroke(this, 0xFFE9FBF2, 14, Ui.GREEN));
                opt.setTextColor(Ui.GREEN);
            } else if (wasPicked) {
                opt.setBackground(Ui.roundStroke(this, 0xFFFFEDEA, 14, Ui.RED));
                opt.setTextColor(Ui.RED);
            }
        }

        android.view.ViewGroup parent = (android.view.ViewGroup) opts[0].getParent();
        LinearLayout fb = (LinearLayout) parent.getChildAt(parent.getChildCount() - 1);

        LinearLayout box = Ui.col(this);
        box.setBackground(Ui.round(this, right ? 0xFFE9FBF2 : 0xFFFFF7E6, 14));
        Ui.pad(box, this, 14, 12, 14, 12);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.strong(this, right ? "✅ 回答正确" : "❌ 回答错误，正确答案是 " + q.answerText(), 13, right ? Ui.GREEN : 0xFFB07A11));
        box.addView(h);
        box.addView(Ui.spacer(this, 6));
        box.addView(Ui.tv(this, q.analysis, 12, 0xFF5A606B));
        if (q.extend != null && q.extend.length() > 0) {
            box.addView(Ui.spacer(this, 10));
            box.addView(Ui.strong(this, "举一反三", 12, 0xFFB07A11));
            box.addView(Ui.spacer(this, 4));
            box.addView(Ui.tv(this, q.extend, 12, 0xFF6B5530));
        }
        fb.addView(box);
        fb.addView(Ui.spacer(this, 14));

        TextView next = Ui.btn(this, index + 1 == qs.size() ? "查看结果" : "下一题", Ui.PRI, Color.WHITE, 48, v -> {
            index++;
            renderQuestion();
        });
        fb.addView(next, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            ScrollView sv = (ScrollView) content.getChildAt(0);
            if (sv != null) sv.post(() -> sv.smoothScrollTo(0, sv.getChildAt(0).getHeight()));
        }, 120L);
    }

    private void renderResult() {
        titleView.setText("已完成");
        content.removeAllViews();

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout p = Ui.col(this);
        p.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(p, this, 24, 30, 24, 20);

        int total = qs.size();
        int rate = (int) Math.round(correct * 100.0 / total);
        long cost = Math.max(1, (System.currentTimeMillis() - startAt) / 1000);

        TextView ring = Ui.strong(this, rate + "%", 30, Ui.PRI);
        ring.setGravity(Gravity.CENTER);
        ring.setBackground(Ui.roundStroke(this, Ui.SOFT, 56, 0xFFC9D9FF));
        p.addView(ring, new LinearLayout.LayoutParams(dp(112), dp(112)));

        p.addView(Ui.spacer(this, 18));
        p.addView(Ui.strong(this, rate >= 80 ? "很棒，继续保持！" : "再练几道就稳了", 20, Ui.TXT));
        p.addView(Ui.spacer(this, 8));
        p.addView(Ui.tv(this, "答对 " + correct + "/" + total + " 题 · 用时 " + (cost / 60) + " 分 " + (cost % 60) + " 秒", 13, Ui.SUB));

        p.addView(Ui.spacer(this, 22));
        LinearLayout stat = Ui.card(this);
        LinearLayout r = Ui.row(this);
        r.addView(statCell("+" + (correct * 5), "获得学习力"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(statCell(String.valueOf(total - correct), "错题待复习"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(statCell(String.valueOf(rate) + "%", "正确率"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stat.addView(r);
        p.addView(stat, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        p.addView(Ui.spacer(this, 22));
        p.addView(Ui.btn(this, retrain ? "再练剩下的错题" : "再练一组", Ui.PRI, Color.WHITE, 50, v -> {
            index = 0;
            correct = 0;
            startAt = System.currentTimeMillis();
            if (chapterKey != null) {
                qs = ChapterBank.forChapter(chapterKey, 12);
            } else if (retrain) {
                String kd = getIntent().getStringExtra("kid");
                List<Data.Q> next = WrongBook.poolQuestions(this, kd, 10);
                if (next.isEmpty()) {
                    toast("待重练的错题都掌握了");
                    go(WrongBookActivity.class);
                    finish();
                    return;
                }
                qs = next;
            }
            renderQuestion();
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        p.addView(Ui.spacer(this, 10));
        p.addView(Ui.btn(this, "问 AI 讲解错题", Color.WHITE, Ui.PRI, 48, v -> go(AIChatActivity.class, "question", "帮我讲解刚才做错的题")),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        p.addView(Ui.spacer(this, 10));
        TextView back = Ui.tv(this, "返回上一页", 13, Ui.SUB);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, dp(10), 0, 0);
        back.setOnClickListener(v -> finish());
        p.addView(back);

        sv.addView(p);
        content.addView(sv);
    }

    private View statCell(String num, String label) {
        LinearLayout l = Ui.col(this);
        l.setGravity(Gravity.CENTER);
        l.addView(Ui.strong(this, num, 17, Ui.TXT));
        l.addView(Ui.tv(this, label, 11, Ui.SUB));
        return l;
    }
}
