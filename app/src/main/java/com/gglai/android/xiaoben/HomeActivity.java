package com.gglai.android.xiaoben;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 首页（对应 HomeActivity，五个一级 Tab）。 */
public class HomeActivity extends BaseActivity {

    /** 当前选中的学科（影响知识图谱、今日任务、开始练习） */
    private String subjectFilter = "数学";
    /** 同一页里多行学科 chip 的联动刷新器 */
    private final java.util.List<Runnable> chipRefreshers = new java.util.ArrayList<Runnable>();

    private FrameLayout container;
    private LinearLayout tabBar;
    private final TextView[] tabItems = new TextView[5];
    private final TextView[] tabLabels = new TextView[5];
    private int tab = 0;
    private int recPage = 0;
    /** 当前身份（学生 / 老师 / 家长），决定首页显示哪些卡片 */
    private String role = "学生";
    /** 当前年级：知识图谱、推荐、错题统计都按它过滤 */
    private String grade = Grade.G8;
    /** 首页「为你推荐」当前展示的考点（按学情挑选，换一批时重算） */
    private final java.util.List<Knowledge> recList = new java.util.ArrayList<Knowledge>();
    private final java.util.Map<String, String> recReason = new java.util.LinkedHashMap<String, String>();
    /** 上一批推荐过的考点，换一批时排除，避免反复点都是同一批 */
    private final java.util.Set<String> recLastBatch = new java.util.LinkedHashSet<String>();

    private static final String[] TAB_ICON = {"🏠", "✏️", "📕", "💬", "👤"};
    private static final String[] TAB_NAME = {"首页", "练习", "错题本", "AI答疑", "我的"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        role = Profile.role(this);
        grade = Grade.current(this);

        String page = getIntent().getStringExtra("page");
        if ("ai".equalsIgnoreCase(page) || "AI".equals(page)) tab = 3;
        else if ("exercise".equalsIgnoreCase(page)) tab = 1;
        else if ("wrongBook".equalsIgnoreCase(page)) tab = 2;
        else if ("mine".equalsIgnoreCase(page)) tab = 4;

        LinearLayout root = root();
        root.addView(topBar());

        container = new FrameLayout(this);
        root.addView(container, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tabBar = Ui.row(this);
        tabBar.setBackgroundColor(Color.WHITE);
        tabBar.setPadding(0, dp(6), 0, dp(6));
        root.addView(tabBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
        buildTabs();

        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String nowRole = Profile.role(this);
        if (nowRole.equals(role) && !Store.consumeDirty()) return;
        role = nowRole;
        render();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String page = intent.getStringExtra("page");
        if ("ai".equalsIgnoreCase(page)) tab = 3;
        render();
    }

    private View topBar() {
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 8, 14, 8);

        android.widget.ImageView logo = Ui.logo(this, 30);
        bar.addView(logo, new LinearLayout.LayoutParams(dp(30), dp(30)));

        LinearLayout search = Ui.row(this);
        search.setBackground(Ui.round(this, 0xFFF3F5F9, 18));
        search.setPadding(dp(12), dp(9), dp(12), dp(9));
        TextView sIcon = Ui.text(this, "🔍", 13, Ui.SUB, false);
        search.addView(sIcon);
        search.addView(Ui.hspacer(this, 6));
        TextView sHint = Ui.tv(this, "拍照搜题 / 输入题目", 13, 0xFFA6ACB8);
        search.addView(sHint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cam = Ui.text(this, "📷", 15, Ui.PRI, false);
        search.addView(cam);
        search.setOnClickListener(v -> go(CameraActivity.class));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMargins(dp(10), 0, dp(10), 0);
        bar.addView(search, slp);

        TextView msg = Ui.text(this, "🔔", 18, Ui.TXT, false);
        msg.setPadding(dp(6), 0, dp(0), 0);
        msg.setOnClickListener(v -> showNotice());
        bar.addView(msg);
        return bar;
    }

    private void buildTabs() {
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout item = Ui.col(this);
            item.setGravity(Gravity.CENTER);
            TextView icon = Ui.text(this, TAB_ICON[i], 19, Ui.TXT, false);
            icon.setGravity(Gravity.CENTER);
            TextView name = Ui.tv(this, TAB_NAME[i], 11, Ui.SUB);
            name.setGravity(Gravity.CENTER);
            item.addView(icon);
            item.addView(name);
            item.setOnClickListener(v -> {
                tab = idx;
                render();
            });
            tabBar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            tabItems[i] = icon;
            tabLabels[i] = name;
        }
    }

    private void render() {
        container.removeAllViews();
        View page;
        try {
            switch (tab) {
                case 1: page = pagePractice(); break;
                case 2: page = pageWrong(); break;
                case 3: page = pageAi(); break;
                case 4: page = pageMine(); break;
                default: page = pageHome(); break;
            }
        } catch (Throwable t) {
            page = errorPage(t);
        }
        container.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        for (int i = 0; i < 5; i++) {
            tabItems[i].setTextColor(i == tab ? Ui.PRI : 0xFF9AA0AA);
            tabItems[i].setAlpha(i == tab ? 1f : 0.55f);
            tabLabels[i].setTextColor(i == tab ? Ui.PRI : 0xFF9AA0AA);
            tabLabels[i].setTypeface(i == tab ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
    }

    private View errorPage(Throwable t) {
        ScrollView sv = scrollPage();
        LinearLayout box = Ui.col(this);
        Ui.pad(box, this, 14, 16, 14, 16);
        box.addView(Ui.strong(this, "这一页渲染出错了（Tab " + tab + "）", 16, Ui.RED));
        box.addView(Ui.spacer(this, 10));
        java.io.StringWriter sw = new java.io.StringWriter();
        t.printStackTrace(new java.io.PrintWriter(sw));
        TextView tv = Ui.text(this, sw.toString(), 10, 0xFF33383F, false);
        tv.setTextIsSelectable(true);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setBackgroundColor(Color.WHITE);
        Ui.pad(tv, this, 10, 10, 10, 10);
        box.addView(tv);
        sv.addView(box);
        return sv;
    }

    private ScrollView scrollPage() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        return sv;
    }

    // ---------------- 首页 ----------------
    private View pageHome() {
        ScrollView sv = scrollPage();
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 18);

        // AI 学伴卡片
        LinearLayout aiCard = Ui.col(this);
        aiCard.setBackground(Ui.gradient(this, new int[]{0xFF5C8DFF, 0xFF2F6BFF}, 20));
        Ui.pad(aiCard, this, 16, 16, 16, 16);

        LinearLayout rowTop = Ui.row(this);
        rowTop.addView(Ui.tag(this, "AI 学伴", Color.WHITE));
        rowTop.addView(Ui.hspacer(this, 8));
        rowTop.addView(Ui.tv(this, "今日已练 " + Stats.answeredToday(this) + " 题 · 连学 " + Stats.streak(this) + " 天", 11, 0xCCFFFFFF));
        aiCard.addView(rowTop);
        aiCard.addView(Ui.spacer(this, 10));
        TextView t1 = Ui.strong(this, focusTitle(), 20, Color.WHITE);
        aiCard.addView(t1);
        aiCard.addView(Ui.spacer(this, 4));
        aiCard.addView(Ui.tv(this, focusTip(), 12, 0xE6FFFFFF));
        aiCard.addView(Ui.spacer(this, 14));

        LinearLayout actions = Ui.row(this);
        TextView go = Ui.text(this, "继续学习 →", 13, 0xFF2F6BFF, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.round(this, Color.WHITE, 16));
        go.setPadding(dp(14), dp(8), dp(14), dp(8));
        final String fk = focusKid();
        go.setOnClickListener(v -> {
            if (fk.length() > 0) go(KnowledgeActivity.class, "kid", fk);
            else go(StudyHomeActivity.class);
        });
        actions.addView(go);
        actions.addView(Ui.hspacer(this, 10));
        TextView ask = Ui.text(this, "问问小笨AI", 13, Color.WHITE, true);
        ask.setGravity(Gravity.CENTER);
        ask.setBackground(Ui.roundStroke(this, 0x33FFFFFF, 16, 0x66FFFFFF));
        ask.setPadding(dp(14), dp(8), dp(14), dp(8));
        ask.setOnClickListener(v -> go(AIChatActivity.class));
        actions.addView(ask);
        aiCard.addView(actions);
        p.addView(aiCard);

        if (!"学生".equals(role)) {
            p.addView(Ui.spacer(this, 12));
            p.addView(homeworkEntry());
        }

        p.addView(Ui.spacer(this, 16));

        // 快捷入口
        p.addView(Ui.strong(this, "学习工具", 16, Ui.TXT));
        p.addView(Ui.spacer(this, 10));
        String[][] quicks = quickForRole();
        int cols = 4;
        LinearLayout card = Ui.card(this);
        card.setPadding(0, dp(14), 0, dp(14));
        for (int r = 0; r * cols < quicks.length; r++) {
            LinearLayout row = Ui.row(this);
            for (int c = 0; c < cols; c++) {
                int idx = r * cols + c;
                if (idx < quicks.length) {
                    row.addView(quickCell(quicks[idx]), new LinearLayout.LayoutParams(0, dp(84), 1f));
                } else {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(84), 1f));
                }
            }
            card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(84)));
            if (r * 4 + 4 < quicks.length) card.addView(Ui.spacer(this, 10));
        }
        p.addView(card);

        // 学科知识学习：按人教版目录随时看
        p.addView(Ui.spacer(this, 12));
        LinearLayout study = Ui.card(this);
        LinearLayout sr = Ui.row(this);
        TextView si = Ui.text(this, "📚", 20, Ui.TXT, false);
        si.setGravity(Gravity.CENTER);
        si.setBackground(Ui.round(this, 0xFFFFF3D6, 12));
        sr.addView(si, new LinearLayout.LayoutParams(dp(42), dp(42)));
        sr.addView(Ui.hspacer(this, 12));
        LinearLayout st = Ui.col(this);
        st.addView(Ui.strong(this, "学科知识学习", 14, Ui.TXT));
        st.addView(Ui.spacer(this, 4));
        st.addView(Ui.tv(this, "人教版八上 / 八下 · 8 科 " + Knowledge.count() + " 个知识点精讲，随时学", 11, Ui.SUB));
        sr.addView(st, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView so = Ui.text(this, "去学习 ›", 12, Ui.PRI, true);
        so.setPadding(dp(8), dp(8), 0, dp(8));
        sr.addView(so);
        study.addView(sr);
        study.setOnClickListener(v -> go(StudyHomeActivity.class));
        p.addView(study);

        // 学习小组：学生身份下不显示（这个卡片是班级/老师视角的内容）
        if ("学生".equals(role)) {
            p.addView(Ui.spacer(this, 6));
        } else {
        p.addView(Ui.spacer(this, 18));

        LinearLayout group = Ui.card(this);
        LinearLayout gr = Ui.row(this);
        TextView gi = Ui.text(this, "👥", 20, Ui.PRI, false);
        gi.setGravity(Gravity.CENTER);
        gi.setBackground(Ui.round(this, Ui.SOFT, 12));
        gr.addView(gi, new LinearLayout.LayoutParams(dp(42), dp(42)));
        gr.addView(Ui.hspacer(this, 12));
        LinearLayout gt = Ui.col(this);
        gt.addView(Ui.strong(this, Profile.get(this, "class", grade + " 3 班") + " · 学习小组", 14, Ui.TXT));
        gt.addView(Ui.spacer(this, 4));
        gt.addView(Ui.tv(this, "演示班级（本地数据）· 今天你已打卡 " + (Stats.todayDone(this) ? 1 : 0) + " 次", 11, Ui.SUB));
        gr.addView(gt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView join = Ui.text(this, "去打卡", 12, Ui.PRI, true);
        join.setPadding(dp(8), dp(8), 0, dp(8));
        join.setOnClickListener(v -> { boolean done = Stats.todayDone(this); Stats.markDay(this); toast(done ? "今天已经打过卡啦" : "打卡成功，明天继续"); render(); });
        gr.addView(join);
        group.addView(gr);
        p.addView(group);
        }

        p.addView(Ui.spacer(this, 16));

        // 今日推荐
        LinearLayout titleRow = Ui.row(this);
        titleRow.addView(Ui.strong(this, "为你推荐", 16, Ui.TXT));
        titleRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        final LinearLayout recBox = Ui.col(this);
        TextView more = Ui.tv(this, "换一批", 11, Ui.SUB);
        more.setPadding(dp(12), dp(6), dp(2), dp(6));
        more.setOnClickListener(v -> {
            if (Knowledge.ALL.size() <= 1) {
                toast("考点库只有这一个，先去练习把它练完");
                return;
            }
            pickRecommend(true);
            fillRec(recBox);          // 只重建推荐卡片，页面不重绘，滚动位置保持不动
            toast("换了一批（" + (recList.isEmpty() ? "" : recList.get(0).title) + "）");
        });
        titleRow.addView(more);
        p.addView(titleRow);
        p.addView(Ui.spacer(this, 10));
        p.addView(recBox);
        fillRec(recBox);

        sv.addView(p);
        return sv;
    }

    private View homeworkEntry() {
        LinearLayout card = Ui.card(this);
        LinearLayout h = Ui.row(this);
        TextView icon = Ui.text(this, "📚", 20, Ui.TXT, false);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Ui.round(this, 0xFFFFF3E0, 12));
        h.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        h.addView(Ui.hspacer(this, 12));
        LinearLayout info = Ui.col(this);
        info.addView(Ui.strong(this, "班级作业", 15, Ui.TXT));
        info.addView(Ui.spacer(this, 4));
        info.addView(Ui.tv(this, "老师身份：查看全班提交情况 · 家长身份：看孩子作业", 11, Ui.SUB));
        h.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(Ui.tag(this, "去查看", 0xFFF5A623));
        card.addView(h);
        card.setOnClickListener(v -> go(HomeworkHomeActivity.class));
        return card;
    }

    private View quickCell(String[] q) {
        int soft;
        try {
            soft = Color.parseColor(q[2]);
        } catch (Throwable t) {
            soft = 0xFFF3F4F8;
        }
        LinearLayout cell = Ui.col(this);
        cell.setGravity(Gravity.CENTER);
        TextView icon = Ui.text(this, q[0], 20, Ui.TXT, false);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Ui.round(this, soft, 14));
        cell.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));
        cell.addView(Ui.spacer(this, 7));
        TextView name = Ui.tv(this, q[1], 12, 0xFF4A4F59);
        name.setGravity(Gravity.CENTER);
        cell.addView(name);
        cell.setOnClickListener(v -> openQuick(q[3]));
        return cell;
    }

    /** 按当前身份挑学习工具：学生只留现阶段用得上的，老师/家长多给入口 */
    private String[][] quickForRole() {
        java.util.List<String[]> list = new java.util.ArrayList<String[]>();
        boolean student = "学生".equals(role);
        for (String[] q : Data.QUICK) {
            String key = q[3];
            if (student && "writing".equals(key)) continue;   // 作文批改属于老师/家长视角，学生先收起
            String only = quickSubject(key);                  // 该工具属于哪个学科（""=通用）
            if (only.length() > 0 && subjectFilter.length() > 0 && !only.equals(subjectFilter)) continue;
            list.add(q);
        }
        if (list.isEmpty()) list.add(new String[]{"🔁", "错题重练", "#FFE9FBF3", "retrain"});
        return list.toArray(new String[list.size()][]);
    }

    /** 学习工具的学科归属：通用工具返回空串 */
    private String quickSubject(String key) {
        if ("oral".equals(key)) return "数学";
        if ("dictation".equals(key) || "poem".equals(key) || "writing".equals(key)) return "语文";
        if ("word".equals(key)) return "英语";
        return "";
    }

    private void openQuick(String key) {
        switch (key) {
            case "camera": go(CameraActivity.class, "check", "1"); break;
            case "retrain": go(WrongFrequentActivity.class, "subject", subjectFilter); break;
            case "paper": go(PdfExportActivity.class); break;
            case "dictation": go(StudyActivity.class, "mode", StudyActivity.MODE_DICT); break;
            case "word": go(StudyActivity.class, "mode", StudyActivity.MODE_WORD); break;
            case "poem": go(StudyActivity.class, "mode", StudyActivity.MODE_POEM); break;
            case "writing": go(StudyActivity.class, "mode", StudyActivity.MODE_WRITE); break;
            default: toast("该入口暂未开放");
        }
    }

    private View knowledgeCard(final Knowledge k, String why) {
        LinearLayout card = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.strong(this, k.title, 15, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(Ui.tag(this, k.level, k.level.equals("较难") ? Ui.RED : (k.level.equals("中等") ? 0xFFF5A623 : Ui.PRI)));
        card.addView(h);
        card.addView(Ui.spacer(this, 6));
        card.addView(Ui.tv(this, k.subject + " · " + k.term + " · " + k.tags, 11, Ui.SUB));
        if (why != null && why.length() > 0) {
            card.addView(Ui.spacer(this, 6));
            card.addView(Ui.tv(this, why, 11, 0xFFB07A00));
        }
        card.addView(Ui.spacer(this, 10));
        int[] kv = Stats.perKid(this).get(k.id);
        int tried = kv == null ? 0 : kv[0];
        int real = (tried == 0) ? 0 : (int) Math.round(kv[1] * 100.0 / tried);
        LinearLayout mb = Ui.row(this);
        mb.addView(Ui.progress(this, real, Ui.PRI, 6), new LinearLayout.LayoutParams(0, dp(6), 1f));
        mb.addView(Ui.hspacer(this, 8));
        mb.addView(Ui.tv(this, tried == 0 ? "还没练过" : ("练过 " + tried + " 题 · 正确率 " + real + "%"), 11, Ui.SUB));
        card.addView(mb);
        card.addView(Ui.spacer(this, 8));
        LinearLayout ar = Ui.row(this);
        ar.addView(Ui.tv(this, "点卡片看精讲", 11, Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pr = Ui.text(this, "直接练这节 ›", 12, Ui.PRI, true);
        pr.setPadding(dp(8), dp(2), 0, dp(2));
        pr.setOnClickListener(v -> go(PracticeActivity.class, "kid", k.id));
        ar.addView(pr);
        card.addView(ar);
        card.setOnClickListener(v -> go(KnowledgeActivity.class, "kid", k.id));
        return card;
    }

    private void fillRec(LinearLayout box) {
        box.removeAllViews();
        if (Knowledge.countForGrade(grade) == 0) {
            box.addView(Ui.tv(this, grade + "的内容还在整理，先切到已有内容的年级看看", 12, Ui.SUB));
            return;
        }
        if (recList.isEmpty()) pickRecommend();
        for (int i = 0; i < recList.size(); i++) {
            box.addView(knowledgeCard(recList.get(i), recReason.get(recList.get(i).id)));
            box.addView(Ui.spacer(this, 10));
        }
    }

    /** 按学情挑 5 条推荐：最该补的弱项 → 练了一半的 → 同章没练的 → 同学科没练的 → 其它学科 */
    private void pickRecommend() {
        pickRecommend(false);
    }

    private void pickRecommend(boolean rotate) {
        recList.clear();
        recReason.clear();
        java.util.Map<String, int[]> per = Stats.perKid(this);
        // 1. 弱项：练过 ≥2 题且正确率最低
        Knowledge weak = null;
        double worst = 2.0;
        for (java.util.Map.Entry<String, int[]> e : per.entrySet()) {
            int tried = e.getValue()[0];
            if (tried < 2) continue;
            Knowledge kk = Knowledge.byId(e.getKey());
            if (kk == null || !Grade.gradeOfTerm(kk.term).equals(grade)) continue;
            double rate = e.getValue()[1] / (double) tried;
            if (rate < worst) { worst = rate; weak = Knowledge.byId(e.getKey()); }
        }
        if (weak != null && !(rotate && recLastBatch.contains(weak.id)))
            addRec(weak, "正确率 " + Math.round(worst * 100) + "% · 先回看易错点再重练");
        // 2. 练了一点但没练完（<6 题）
        Knowledge half = null;
        int halfN = 99;
        for (java.util.Map.Entry<String, int[]> e : per.entrySet()) {
            int tried = e.getValue()[0];
            if (tried <= 0 || tried >= 6) continue;
            Knowledge kk = Knowledge.byId(e.getKey());
            if (kk == null || !Grade.gradeOfTerm(kk.term).equals(grade)) continue;
            if (tried < halfN) { halfN = tried; half = Knowledge.byId(e.getKey()); }
        }
        if (half != null && !(rotate && recLastBatch.contains(half.id)))
            addRec(half, "练了 " + halfN + " 题还没练完，接着做下去");
        // 3. 同章还没练过的考点
        String weakCh = weak == null ? "" : (weak.subject + "|" + weak.term + "|" + Textbook.chapterOf(weak.id));
        java.util.List<Knowledge> same = new java.util.ArrayList<Knowledge>();
        java.util.List<Knowledge> sameSub = new java.util.ArrayList<Knowledge>();
        for (Knowledge k : Knowledge.ALL) {
            if (!Grade.gradeOfTerm(k.term).equals(grade)) continue;
            if (k.id.equals(weak == null ? "" : weak.id)) continue;
            int[] v = per.get(k.id);
            if (v != null && v[0] > 0) continue;
            if (rotate && recLastBatch.contains(k.id)) continue;
            if (weak != null && weakCh.equals(k.subject + "|" + k.term + "|" + Textbook.chapterOf(k.id))) same.add(k);
            else if (weak != null && weak.subject.equals(k.subject)) sameSub.add(k);
        }
        if (!same.isEmpty()) addRec(same.get(new java.util.Random().nextInt(same.size())), "同章考点 · 还没练过");
        if (!sameSub.isEmpty()) addRec(sameSub.get(new java.util.Random().nextInt(sameSub.size())), "同学科换考点 · 还没练过");
        // 4. 随机补齐到 5 条（优先没练过的）
        java.util.List<Knowledge> pool = new java.util.ArrayList<Knowledge>();
        for (Knowledge k : Knowledge.ALL) {
            if (!Grade.gradeOfTerm(k.term).equals(grade)) continue;
            int[] v = per.get(k.id);
            if (v != null && v[0] > 0) continue;
            if (rotate && recLastBatch.contains(k.id)) continue;
            pool.add(k);
        }
        java.util.Collections.shuffle(pool, new java.util.Random());
        for (Knowledge k : pool) {
            if (recList.size() >= 5) break;
            addRec(k, "建议今天顺手练一组");
        }
        if (recList.size() < 5) {   // 全练过了，就给复习类
            for (Knowledge k : Knowledge.ALL) {
                if (!Grade.gradeOfTerm(k.term).equals(grade)) continue;
                if (recList.size() >= 5) break;
                addRec(k, "已经练过 · 隔天复习一章更牢");
            }
        }
        if (rotate && recList.size() < 3) {   // 排除太狠导致不够，退一步允许重复
            recLastBatch.clear();
            pickRecommend(false);
            return;
        }
        finishRec(rotate);
    }

    private void addRec(Knowledge k, String why) {
        if (k == null || recList.size() >= 5 || recReason.containsKey(k.id)) return;
        recList.add(k);
        recReason.put(k.id, why);
    }

    /** 记录本批推荐，供「换一批」排除；并打乱顺序，避免每次开头都一样 */
    private void finishRec(boolean rotate) {
        if (rotate && recList.size() > 1)
            java.util.Collections.shuffle(recList, new java.util.Random());
        recLastBatch.clear();
        for (Knowledge k : recList) recLastBatch.add(k.id);
    }

    /** AI 学伴副标题：跟着真实数据走，不再固定说“压强出现 2 次” */
    private String focusTip() {
        java.util.Map<String, int[]> per = Stats.perKid(this);
        String weak = "";
        double worst = 2.0;
        for (java.util.Map.Entry<String, int[]> e : per.entrySet()) {
            int tried = e.getValue()[0];
            if (tried < 2) continue;
            Knowledge kk = Knowledge.byId(e.getKey());
            if (kk == null || !Grade.gradeOfTerm(kk.term).equals(grade)) continue;
            double rate = e.getValue()[1] / (double) tried;
            if (rate < worst) { worst = rate; weak = e.getKey(); }
        }
        Knowledge k = weak.length() == 0 ? null : Knowledge.byId(weak);
        if (k == null) {
            int today = Stats.answeredToday(this);
            int wrong = WrongBook.pending(this);
            if (today == 0) return "今天还没练题，先做 10 道口算热个身";
            return "今天已练 " + today + " 题" + (wrong > 0 ? ("，还有 " + wrong + " 道错题待重练") : "，错题都清完了");
        }
        int[] v = per.get(weak);
        return "「" + k.title + "」练过 " + v[0] + " 题、正确率 " + Math.round(v[1] * 100f / v[0]) + "%，建议先回看它的易错点";
    }

    /** 当前最该补的考点 id（没有练习记录返回空串） */
    private String focusKid() {
        java.util.Map<String, int[]> per = Stats.perKid(this);
        String weak = "";
        double worst = 2.0;
        for (java.util.Map.Entry<String, int[]> e : per.entrySet()) {
            int tried = e.getValue()[0];
            if (tried < 1) continue;
            double rate = e.getValue()[1] / (double) tried;
            if (rate < worst) { worst = rate; weak = e.getKey(); }
        }
        return weak;
    }

    /** AI 学伴标题：优先指向真实正确率最低的考点，没有练习记录就给一句中性引导 */
    private String focusTitle() {
        java.util.Map<String, int[]> per = Stats.perKid(this);
        String weak = "";
        double worst = 2.0;
        for (java.util.Map.Entry<String, int[]> e : per.entrySet()) {
            int tried = e.getValue()[0];
            if (tried < 1) continue;
            double rate = e.getValue()[1] / (double) tried;
            if (rate < worst) {
                worst = rate;
                weak = e.getKey();
            }
        }
        Knowledge k = weak.length() == 0 ? null : Knowledge.byId(weak);
        if (k != null) return "先弄懂「" + k.title + "」";
        java.util.List<Knowledge> ks = Knowledge.bySubject(subjectFilter, Profile.editionCode(this, subjectFilter));
        if (!ks.isEmpty()) return "今天从「" + ks.get(0).title + "」开始";
        return "从今天的错题开始";
    }

    private View knowledgeCard(String name, String meta, String stat, int percent) {
        LinearLayout card = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.strong(this, name, 15, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView go = Ui.text(this, "去练习", 12, Ui.PRI, true);
        go.setPadding(dp(10), 0, 0, 0);
        go.setOnClickListener(v -> go(PracticeActivity.class, "mode", name));
        h.addView(go);
        card.addView(h);
        card.addView(Ui.spacer(this, 6));
        card.addView(Ui.tv(this, meta + " · " + stat, 11, Ui.SUB));
        card.addView(Ui.spacer(this, 10));
        card.addView(Ui.progress(this, percent, Ui.PRI, 6), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
        return card;
    }

    // ---------------- 练习 ----------------
    private View pagePractice() {
        ScrollView sv = scrollPage();
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 14, 14, 18);

        chipRefreshers.clear();

        final LinearLayout klist = Ui.col(this);
        final LinearLayout taskBox = Ui.col(this);
        final TextView info = Ui.tv(this, "", 11, Ui.SUB);

        p.addView(Ui.strong(this, "选择学科", 16, Ui.TXT));
        p.addView(Ui.spacer(this, 10));
        p.addView(subjectChips(Grade.subjects(grade), chipRefreshers, new Runnable() {
            @Override
            public void run() {
                applySubjectFilter(klist, info);
                buildTasks(taskBox);
            }
        }));

        p.addView(Ui.spacer(this, 16));
        p.addView(taskBox);

        p.addView(Ui.spacer(this, 18));
        p.addView(Ui.strong(this, grade + "知识图谱", 16, Ui.TXT));
        p.addView(Ui.spacer(this, 4));
        p.addView(info);
        p.addView(Ui.spacer(this, 10));

        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.row(this);
        hs.addView(row);
        p.addView(subjectChips(Grade.subjects(grade), chipRefreshers, new Runnable() {
            @Override
            public void run() {
                applySubjectFilter(klist, info);
                buildTasks(taskBox);
            }
        }));
        p.addView(Ui.spacer(this, 12));
        p.addView(klist);

        TextView start = Ui.btn(this, "开始练习", Ui.PRI, Color.WHITE, 50,
                v -> go(PracticeActivity.class, "subject", subjectFilter));
        p.addView(Ui.spacer(this, 8));
        p.addView(start, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));

        applySubjectFilter(klist, info);
        buildTasks(taskBox);
        sv.addView(p);
        return sv;
    }

    /** 今日学习任务：全部按本机真实数据算，不再写死百分比 */
    private void buildTasks(LinearLayout box) {
        box.removeAllViews();
        box.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout task = Ui.card(this);
        task.addView(Ui.strong(this, "今日学习任务", 15, Ui.TXT));
        task.addView(Ui.spacer(this, 12));

        java.util.List<Knowledge> ks = Knowledge.bySubject(subjectFilter, Profile.editionCode(this, subjectFilter));
        java.util.Map<String, int[]> per = Stats.perKid(this);
        int done = 0;
        String nextKid = "";
        for (Knowledge k : ks) {
            int[] v = per.get(k.id);
            if (v != null && v[0] > 0) done++;
            else if (nextKid.length() == 0) nextKid = k.id;
        }
        int kPct = ks.isEmpty() ? 0 : Math.min(100, done * 100 / ks.size());
        final String kid = nextKid;
        task.addView(taskRow("知识点练习", subjectFilter + " · 已练 " + done + "/" + ks.size() + " 考点", kPct,
                ks.isEmpty() ? "暂无考点" : (done >= ks.size() ? "已完成" : "继续"),
                v -> {
                    if (kid.length() == 0) {
                        toast("「" + subjectFilter + "」的考点都练过了，可以换学科");
                        return;
                    }
                    go(KnowledgeActivity.class, "kid", kid);
                }));
        task.addView(Ui.spacer(this, 12));

        int pendingS = WrongBook.pending(this, subjectFilter);
        int masteredS = WrongBook.masteredRate(this, subjectFilter);
        task.addView(taskRow("错题重练", subjectFilter + " · " + pendingS + " 题待复习", pendingS == 0 ? 100 : masteredS,
                pendingS > 0 ? "开始" : "去看看",
                v -> go(WrongFrequentActivity.class, "subject", subjectFilter)));

        box.addView(task);
    }

    /** 学科筛选真正生效：更新考点列表、题量与文案 */
    private void applySubjectFilter(LinearLayout klist, TextView info) {
        int kc = Knowledge.bySubject(subjectFilter, Profile.editionCode(this, subjectFilter)).size();
        int qc = Bank.countBySubject(subjectFilter);
        if (kc == 0) {
            info.setText("「" + subjectFilter + "」考点整理中，可先看看其他学科");
        } else {
            info.setText(kc + " 个考点 · " + qc + " 道配套练习（" + subjectFilter + "），点开看讲解与举一反三");
        }
        renderKnowledgeList(klist, subjectFilter);
    }

    private void renderKnowledgeList(LinearLayout box, String subject) {
        box.removeAllViews();
        java.util.List<Knowledge> list = Knowledge.bySubject(subject, Profile.editionCode(this, subject));
        if (list.isEmpty()) {
            box.addView(Ui.tv(this, "该学科内容整理中", 12, Ui.SUB));
            return;
        }
        for (Knowledge k : list) {
            box.addView(knowledgeCard(k, null));
            box.addView(Ui.spacer(this, 10));
        }
    }

    private View taskRow(String name, String count, int percent, String action, View.OnClickListener onClick) {
        LinearLayout l = Ui.col(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.strong(this, name, 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView go = Ui.text(this, action, 12, Ui.PRI, true);
        go.setOnClickListener(onClick);
        h.addView(go);
        l.addView(h);
        l.addView(Ui.spacer(this, 5));
        l.addView(Ui.tv(this, count + (percent > 0 ? " · 已完成 " + percent + "%" : " · 待开始"), 11, Ui.SUB));
        l.addView(Ui.spacer(this, 8));
        l.addView(Ui.progress(this, percent == 0 ? 2 : percent, Ui.PRI, 5), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)));
        return l;
    }

    // ---------------- 错题本 ----------------
    private View pageWrong() {
        ScrollView sv = scrollPage();
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 14, 14, 18);

        LinearLayout stat = Ui.col(this);
        stat.setBackground(Ui.gradient(this, new int[]{0xFFFFF6E3, 0xFFFFFBF2}, 18));
        Ui.pad(stat, this, 16, 16, 16, 16);
        java.util.List<WrongBook.Group> gs = WrongBook.groups(this);
        stat.addView(Ui.strong(this, "近 7 天新增 " + WrongBook.weeklyNew(this) + " 道错题", 17, 0xFF3A2E12));
        stat.addView(Ui.spacer(this, 6));
        stat.addView(Ui.tv(this, "已掌握 " + WrongBook.masteredRate(this) + "% · "
                + (gs.isEmpty() ? "还没有错题记录" : ("建议优先重练「" + gs.get(0).title + "」")), 12, 0xFF8A6D2E));
        stat.addView(Ui.spacer(this, 12));
        LinearLayout acts = Ui.row(this);
        TextView a1 = Ui.text(this, "错题重练", 13, Color.WHITE, true);
        a1.setGravity(Gravity.CENTER);
        a1.setBackground(Ui.round(this, 0xFFF5A623, 16));
        a1.setPadding(dp(16), dp(8), dp(16), dp(8));
        a1.setOnClickListener(v -> {
            // 先看清是哪科、哪一章的错题再组卷：进「高频错题」聚合页，默认按最近错排序
            if (WrongBook.pool(this, "", "").isEmpty()) {
                toast("没有待重练的错题，先去做几道题吧");
                return;
            }
            go(WrongFrequentActivity.class, "subject", "");
        });
        acts.addView(a1);
        acts.addView(Ui.hspacer(this, 10));
        TextView a2 = Ui.text(this, "导出 PDF", 13, 0xFF8A6D2E, true);
        a2.setGravity(Gravity.CENTER);
        a2.setBackground(Ui.roundStroke(this, 0x00000000, 16, 0xFFE8D3A3));
        a2.setPadding(dp(16), dp(8), dp(16), dp(8));
        a2.setOnClickListener(v -> go(PdfExportActivity.class));
        acts.addView(a2);
        stat.addView(acts);
        p.addView(stat);

        p.addView(Ui.spacer(this, 16));
        final String[] wf = new String[]{"全部"};
        final LinearLayout wlist = Ui.col(this);
        String[] wfilter = new String[Grade.subjects(grade).length + 2];
        wfilter[0] = "全部";
        String[] gsub = Grade.subjects(grade);
        for (int i = 0; i < gsub.length; i++) wfilter[i + 1] = gsub[i];
        wfilter[wfilter.length - 1] = "综合";
        p.addView(wrapChips(wfilter, wf, new Runnable() {
            @Override
            public void run() {
                renderWrongList(wlist, wf[0]);
            }
        }));

        // 排序条：与列表同源，默认最新在前，切换后写入偏好
        LinearLayout sortBar = Ui.row(this);
        sortBar.setGravity(Gravity.CENTER_VERTICAL);
        sortBar.setBackground(Ui.roundStroke(this, 0xFFF6F8FF, 12, 0xFFD9E2FF));
        Ui.pad(sortBar, this, 12, 8, 12, 8);
        sortBar.addView(Ui.tv(this, "排序", 12, Ui.SUB));
        sortBar.addView(Ui.hspacer(this, 8));
        final TextView sortChip = Ui.text(this, "", 12, Ui.PRI, true);
        sortChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        final boolean[] desc = new boolean[]{WrongBook.sortDesc(this)};
        final Runnable paintSort = new Runnable() {
            @Override
            public void run() {
                sortChip.setText(desc[0] ? "最新在前 ↓ 点此切换" : "最早在前 ↑ 点此切换");
                sortChip.setBackground(Ui.roundStroke(HomeActivity.this, 0xFFEAF0FF, 14, 0xFFC9D8FF));
            }
        };
        paintSort.run();
        sortChip.setOnClickListener(v -> {
            desc[0] = !desc[0];
            WrongBook.setSortDesc(this, desc[0]);
            paintSort.run();
            renderWrongList(wlist, wf[0]);
        });
        sortBar.addView(sortChip);
        sortBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView wclear = Ui.tv(this, "清空已掌握", 12, 0xFFB4BAC5);
        wclear.setPadding(dp(10), dp(8), dp(4), dp(8));
        wclear.setOnClickListener(v -> confirmClearMastered(wlist, wf[0]));
        sortBar.addView(wclear);
        p.addView(Ui.spacer(this, 10));
        p.addView(sortBar);

        p.addView(Ui.spacer(this, 12));
        p.addView(wlist);
        renderWrongList(wlist, wf[0]);

        sv.addView(p);
        return sv;
    }

    private View wrongCard(Data.Wrong w) {
        LinearLayout card = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.tag(this, w.subject, Ui.PRI));
        h.addView(Ui.hspacer(this, 8));
        h.addView(Ui.tv(this, w.knowledge, 11, Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(Ui.tv(this, w.date, 11, 0xFFB4BAC5));
        card.addView(h);
        card.addView(Ui.spacer(this, 10));
        TextView q = Ui.tv(this, w.question, 14, Ui.TXT);
        q.setMaxLines(2);
        q.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(q);
        card.addView(Ui.spacer(this, 10));
        card.addView(Ui.divider(this));
        card.addView(Ui.spacer(this, 10));
        LinearLayout f = Ui.row(this);
        f.addView(Ui.tv(this, "查看解析", 12, Ui.PRI));
        f.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        f.addView(Ui.tv(this, "重练 →", 12, Ui.SUB));
        card.addView(f);
        card.setOnClickListener(v -> {
            Intent i = new Intent(this, WrongBookDetailActivity.class);
            i.putExtra("id", w.id);
            startActivity(i);
        });
        return card;
    }

    // ---------------- AI 答疑 ----------------
    private View pageAi() {
        ScrollView sv = scrollPage();
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 14, 14, 18);

        LinearLayout hero = Ui.col(this);
        hero.setBackground(Ui.gradient(this, new int[]{0xFF7A5CFF, 0xFF5B7CFF}, 20));
        Ui.pad(hero, this, 18, 20, 18, 20);
        hero.addView(Ui.strong(this, "小笨AI 答疑", 22, Color.WHITE));
        hero.addView(Ui.spacer(this, 6));
        hero.addView(Ui.tv(this, "拍题、打字、语音都可以问，讲到你懂为止", 12, 0xDDFFFFFF));
        hero.addView(Ui.spacer(this, 16));

        LinearLayout input = Ui.row(this);
        input.setBackground(Ui.round(this, Color.WHITE, 14));
        input.setPadding(dp(14), dp(12), dp(10), dp(12));
        input.addView(Ui.tv(this, "有什么不会的题？", 13, 0xFFB4BAC5), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView send = Ui.text(this, "➤", 16, Ui.PRI, true);
        input.addView(send);
        input.setOnClickListener(v -> go(AIChatActivity.class));
        hero.addView(input);
        p.addView(hero);

        p.addView(Ui.spacer(this, 18));
        p.addView(Ui.strong(this, "试试这样问", 16, Ui.TXT));
        p.addView(Ui.spacer(this, 10));
        String[] asks = {"韦达定理怎么用？", "二次函数怎么求对称轴？", "现在完成时怎么判断？", "作文开头怎么写？"};
        for (String a : asks) {
            TextView chip = Ui.tv(this, a, 13, 0xFF4A4F59);
            chip.setBackground(Ui.round(this, Color.WHITE, 14));
            chip.setPadding(dp(14), dp(11), dp(14), dp(11));
            chip.setClickable(true);
            chip.setOnClickListener(v -> go(AIChatActivity.class, "question", a));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(8));
            p.addView(chip, lp);
        }

        p.addView(Ui.spacer(this, 12));
        p.addView(Ui.strong(this, "最近对话", 16, Ui.TXT));
        p.addView(Ui.spacer(this, 10));
        p.addView(chatHistory("韦达定理怎么用？", "x₁+x₂=-b/a，x₁·x₂=c/a …"));
        p.addView(Ui.spacer(this, 8));
        p.addView(chatHistory("帮我练 5 道分数计算", "已为你生成 5 道变式题 …"));

        sv.addView(p);
        return sv;
    }

    private View chatHistory(String q, String a) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.strong(this, q, 13, Ui.TXT));
        card.addView(Ui.spacer(this, 5));
        card.addView(Ui.tv(this, a, 12, Ui.SUB));
        card.setOnClickListener(v -> go(AIChatActivity.class, "question", q));
        return card;
    }

    // ---------------- 我的 ----------------
    private View pageMine() {
        ScrollView sv = scrollPage();
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 14, 14, 18);

        LinearLayout user = Ui.card(this);
        LinearLayout ur = Ui.row(this);
        android.widget.ImageView avatar = Ui.logo(this, 64);
        ur.addView(avatar, new LinearLayout.LayoutParams(dp(52), dp(52)));
        ur.addView(Ui.hspacer(this, 12));
        LinearLayout info = Ui.col(this);
        LinearLayout nameRow = Ui.row(this);
        nameRow.addView(Ui.strong(this, Profile.name(this), 17, Ui.TXT));
        nameRow.addView(Ui.hspacer(this, 6));
        nameRow.addView(Ui.tag(this, Profile.grade(this), 0xFFB8860B));
        info.addView(nameRow);
        info.addView(Ui.spacer(this, 5));
        info.addView(Ui.tv(this, Profile.maskedPhone(this) + " · " + Profile.subject(this), 11, Ui.SUB));
        info.addView(Ui.spacer(this, 4));
        info.addView(Ui.tv(this, (Profile.school(this).isEmpty() ? "" : Profile.school(this) + " · ") + Profile.className(this) + " · 已学习 " + Stats.totalDays(this) + " 天", 11, Ui.SUB));
        ur.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView edit = Ui.tv(this, "编辑 ›", 12, Ui.PRI);
        edit.setPadding(dp(8), dp(8), 0, dp(8));
        edit.setOnClickListener(v -> go(SettingsActivity.class));
        ur.addView(edit);
        user.addView(ur);

        user.addView(Ui.spacer(this, 14));
        user.addView(Ui.divider(this));
        user.addView(Ui.spacer(this, 12));
        LinearLayout stats = Ui.row(this);
        stats.addView(statCell(String.valueOf(Stats.answered(this)), "累计答题"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stats.addView(statCell(Stats.rate(this) + "%", "正确率"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stats.addView(statCell(String.valueOf(Stats.streak(this)), "连续打卡"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        user.addView(stats);
        p.addView(user);

        p.addView(Ui.spacer(this, 14));
        p.addView(menuGroup(new String[][]{
                {"📕", "我的错题本", "wrong"},
                {"📊", "学习报告", "report"},
                {"👨‍👩‍👧", "家长验证", "parent"},
        }));
        p.addView(Ui.spacer(this, 12));
        p.addView(menuGroup(new String[][]{
                {"🔔", "消息通知", "msg"},
                {"⚙️", "设置", "settings"},
                {"ℹ️", "关于小笨AI", "about"},
        }));

        sv.addView(p);
        return sv;
    }

    /** 消息中心：用本机真实数据拼出几条通知，不再弹"演示" */
    private void showNotice() {
        StringBuilder sb = new StringBuilder();
        int pending = WrongBook.pending(this);
        sb.append("📌 错题重练：还有 ").append(pending).append(" 道没重练");
        if (pending > 0) {
            java.util.List<WrongBook.Group> gs = WrongBook.groups(this);
            if (!gs.isEmpty()) sb.append("，建议先练「").append(gs.get(0).title).append("」");
        }
        sb.append("\n\n📊 学习报告：本周已答 ").append(Stats.answered(this)).append(" 题，正确率 ")
                .append(Stats.answered(this) == 0 ? 0 : Math.round(Stats.correct(this) * 100f / Stats.answered(this)))
                .append("%\n\n📚 题库：v").append(Store.version).append("（来源 ").append(Store.source).append("）")
                .append(pending > 0 ? "" : "\n\n✅ 今天的错题都清完了，可以多做几道新题");
        try {
            new android.app.AlertDialog.Builder(this).setTitle("消息通知")
                    .setMessage(sb.toString()).setPositiveButton("去重练", (d, w) -> go(WrongFrequentActivity.class))
                    .setNegativeButton("知道了", null).show();
        } catch (Throwable ignored) {
        }
    }

    private void showAbout() {
        String v = "1.6.7";
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        try {
            new android.app.AlertDialog.Builder(this).setTitle("关于小笨AI")
                    .setMessage("小笨AI · 结构复刻版 v" + v
                            + "\n\n题目 " + Bank.count() + " 道 · 考点 " + Knowledge.count() + " 个"
                            + "\nOCR：云端（方舟视觉模型 / 火山视觉 OCR）"
                            + "\n\n所有学习数据只存在这台设备上，不上传云端。"
                            + "\n本应用为学习性复刻，不含官方源码、素材与线上接口。")
                    .setPositiveButton("知道了", null).show();
        } catch (Throwable ignored) {
        }
    }

    private View statCell(String num, String label) {
        LinearLayout l = Ui.col(this);
        l.setGravity(Gravity.CENTER);
        l.addView(Ui.strong(this, num, 18, Ui.TXT));
        l.addView(Ui.tv(this, label, 11, Ui.SUB));
        return l;
    }

    private View menuGroup(String[][] items) {
        LinearLayout card = Ui.card(this);
        card.setPadding(0, 0, 0, 0);
        for (int i = 0; i < items.length; i++) {
            LinearLayout row = Ui.row(this);
            row.setPadding(dp(13), dp(14), dp(13), dp(14));
            row.addView(Ui.text(this, items[i][0], 15, Ui.TXT, false));
            row.addView(Ui.hspacer(this, 10));
            row.addView(Ui.tv(this, items[i][1], 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.tv(this, "›", 18, 0xFFC3C8D2));
            final String key = items[i][2];
            row.setOnClickListener(v -> {
                if ("wrong".equals(key)) go(WrongBookActivity.class);
                else if ("settings".equals(key)) go(SettingsActivity.class);
                else if ("report".equals(key)) go(ReportActivity.class);
                else if ("msg".equals(key)) showNotice();
                else if ("about".equals(key)) showAbout();
            });
            card.addView(row);
            if (i != items.length - 1) card.addView(Ui.divider(this));
        }
        return card;
    }

    // ---------------- 通用组件 ----------------
    private interface OnSub {
        void on(String s);
    }

    /** 学科 chip 组：点击后真正切换 subjectFilter，并触发同一页里注册过的刷新（两行 chip 联动） */
    /** 会换行的学科 chips：错题本的 10 个标签不再被屏幕右侧裁掉 */
    private View wrapChips(String[] items, final String[] holder, final Runnable onChanged) {
        LinearLayout box = Ui.col(this);
        LinearLayout row = Ui.row(this);
        int used = 0;
        for (final String sub : items) {
            TextView chip = Ui.tv(this, sub, 13, 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(8), dp(16), dp(8));
            chip.setClickable(true);
            if (used == 5) {
                box.addView(row);
                row = Ui.row(this);
                row.setPadding(0, dp(8), 0, 0);
                used = 0;
            }
            final TextView c = chip;
            chip.setOnClickListener(v -> {
                if (sub.equals(holder[0])) return;
                holder[0] = sub;
                paintWrapChips(box, holder[0]);
                onChanged.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            row.addView(chip, lp);
            used++;
        }
        box.addView(row);
        paintWrapChips(box, holder[0]);
        return box;
    }

    private void paintWrapChips(LinearLayout box, String on) {
        for (int i = 0; i < box.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) box.getChildAt(i);
            for (int j = 0; j < row.getChildCount(); j++) {
                Object tag = row.getChildAt(j).getTag();
                if (!(row.getChildAt(j) instanceof TextView)) continue;
                TextView c = (TextView) row.getChildAt(j);
                boolean sel = c.getText().toString().equals(on);
                c.setTextColor(sel ? Color.WHITE : 0xFF4A4F59);
                c.setBackground(sel ? Ui.round(this, Ui.PRI, 15) : Ui.roundStroke(this, Color.WHITE, 15, 0xFFE6E9F0));
            }
        }
    }

    private View filterChips(String[] items, final String[] holder, final java.util.List<Runnable> refreshers, final Runnable onChanged) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = Ui.row(this);
        final java.util.List<TextView> views = new java.util.ArrayList<TextView>();
        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < views.size(); i++) {
                    TextView c = views.get(i);
                    boolean on = items[i].equals(holder[0]);
                    c.setTextColor(on ? Color.WHITE : 0xFF4A4F59);
                    c.setBackground(on ? Ui.round(HomeActivity.this, Ui.PRI, 15)
                            : Ui.roundStroke(HomeActivity.this, Color.WHITE, 15, 0xFFE6E9F0));
                }
            }
        };
        refreshers.add(refresh);

        for (int i = 0; i < items.length; i++) {
            final String sub = items[i];
            TextView chip = Ui.tv(this, sub, 13, 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(8), dp(16), dp(8));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (sub.equals(holder[0])) {
                    // 点当前学科：直接进该学科的考点页，避免"点了没反应"
                    go(KnowledgeActivity.class, "kid", firstKidOf(sub));
                    return;
                }
                holder[0] = sub;
                for (Runnable r : refreshers) r.run();
                if (onChanged != null) onChanged.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            row.addView(chip, lp);
            views.add(chip);
        }
        hs.addView(row);
        refresh.run();
        return hs;
    }

    /**
     * 学科 chip（全局唯一选中态）。之前两行 chip 各拿一份 holder，点一行只更新自己那一份，
     * 于是第二行还亮着旧学科（物理选中、英语也亮着）；现在统一以 subjectFilter 为准。
     */
    private View subjectChips(String[] items, final java.util.List<Runnable> refreshers, final Runnable onChanged) {
        LinearLayout box = Ui.col(this);
        final java.util.List<TextView> views = new java.util.ArrayList<TextView>();
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < views.size(); i++) {
                    TextView c = views.get(i);
                    boolean on = items[i].equals(subjectFilter);
                    c.setTextColor(on ? Color.WHITE : 0xFF4A4F59);
                    c.setBackground(on ? Ui.round(HomeActivity.this, Ui.PRI, 15)
                            : Ui.roundStroke(HomeActivity.this, Color.WHITE, 15, 0xFFE6E9F0));
                }
            }
        };
        refreshers.add(refresh);

        LinearLayout row = Ui.row(this);
        int col = 0;
        for (int i = 0; i < items.length; i++) {
            final String sub = items[i];
            TextView chip = Ui.tv(this, sub, 13, 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(8), dp(16), dp(8));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (sub.equals(subjectFilter)) {
                    // 点当前学科：直接进该学科的考点页，避免"点了没反应"
                    go(KnowledgeActivity.class, "kid", firstKidOf(sub));
                    return;
                }
                subjectFilter = sub;
                for (Runnable r : refreshers) r.run();
                if (onChanged != null) onChanged.run();
            });
            if (col == 5) {
                box.addView(row);
                row = Ui.row(this);
                row.setPadding(0, dp(8), 0, 0);
                col = 0;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            row.addView(chip, lp);
            views.add(chip);
            col++;
        }
        box.addView(row);
        refresh.run();
        return box;
    }

    private String firstKidOf(String subject) {
        java.util.List<Knowledge> l = Knowledge.bySubject(subject, Profile.editionCode(this, subject));
        return l.isEmpty() ? "" : l.get(0).id;
    }

    /** 错题页：按学科筛真实错题本 */
    private void confirmClearMastered(final LinearLayout box, final String subject) {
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
                    renderWrongList(box, subject);
                })
                .show();
    }

    private void renderWrongList(LinearLayout box, String subject) {
        box.removeAllViews();
        java.util.List<WrongBook.E> all = WrongBook.sorted(this, WrongBook.sortDesc(this));
        int shown = 0;
        for (WrongBook.E e : all) {
            String subj = WrongBook.subjectOf(e);
            if (!"全部".equals(subject) && !subject.equals(subj)) continue;
            box.addView(wrongCardReal(e, subj));
            box.addView(Ui.spacer(this, 10));
            shown++;
        }
        if (shown == 0) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.strong(this, "这个学科还没有错题", 14, Ui.TXT));
            empty.addView(Ui.spacer(this, 6));
            empty.addView(Ui.tv(this, "去「练习」做几道题，答错的会自动收进错题本", 12, Ui.SUB));
            empty.setOnClickListener(v -> go(PracticeActivity.class, "subject", subject));
            box.addView(empty);
        }
    }

    private View wrongCardReal(final WrongBook.E e, String subject) {
        LinearLayout card = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.tag(this, subject, Ui.PRI));
        h.addView(Ui.hspacer(this, 6));
        if (!"人教版".equals(WrongBook.editionOf(e))) {
            h.addView(Ui.tag(this, WrongBook.editionOf(e), 0xFF7A5CFF));
            h.addView(Ui.hspacer(this, 6));
        }
        if (WrongBook.isChapter(e)) {
            h.addView(Ui.tag(this, "章测试", 0xFFF5A623));
            h.addView(Ui.hspacer(this, 6));
        }
        if (e.mastered) {
            h.addView(Ui.tag(this, "已掌握", Ui.GREEN));
            h.addView(Ui.hspacer(this, 6));
        }
        h.addView(Ui.tv(this, WrongBook.titleOf(e), 11, Ui.SUB),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(h);
        // 时间单独一行、精确到秒
        card.addView(Ui.spacer(this, 6));
        card.addView(Ui.tv(this, e.last, 10, 0xFFB4BAC5));
        card.addView(Ui.spacer(this, 10));
        TextView q = Ui.tv(this, e.stem, 14, Ui.TXT);
        q.setMaxLines(2);
        q.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(q);
        card.addView(Ui.spacer(this, 10));
        card.addView(Ui.divider(this));
        card.addView(Ui.spacer(this, 10));
        LinearLayout f = Ui.row(this);
        f.addView(Ui.tv(this, "查看解析", 12, Ui.PRI));
        f.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView retrain = Ui.tv(this, e.mastered ? "已掌握" : ("错 " + e.count + " 次 · 重练 →"), 12, e.mastered ? Ui.GREEN : 0xFFF5A623);
        retrain.setOnClickListener(v -> {
            if (e.mastered) {
                toast("已标记掌握，可以点卡片看解析");
                return;
            }
            if (e.options == null || e.options.length == 0) {
                toast("这条只有文字记录，暂时不能重做");
                return;
            }
            go(PracticeActivity.class, "mode", "错题重练", "kid", e.kid, "subject", WrongBook.subjectOf(e));
        });
        f.addView(retrain);
        card.addView(f);
        card.setOnClickListener(v -> {
            Intent i = new Intent(this, WrongBookDetailActivity.class);
            i.putExtra("id", e.id);
            startActivity(i);
        });
        return card;
    }
}
