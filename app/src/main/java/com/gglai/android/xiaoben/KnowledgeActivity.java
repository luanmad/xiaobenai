package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 知识点详情：考点 / 详细讲解 / 例题解析 / 举一反三 / 易错点 / 去练习。 */
public class KnowledgeActivity extends BaseActivity {

    private Knowledge k;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        String id = getIntent().getStringExtra("kid");
        k = Knowledge.byId(id == null ? "m1" : id);
        if (k == null) k = Knowledge.ALL.get(0);

        LinearLayout root = root();
        header(root, k.title, null, null);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 24);

        // 标题区
        LinearLayout head = Ui.col(this);
        head.setBackground(Ui.gradient(this, new int[]{0xFFEAF1FF, 0xFFFFFFFF}, 18));
        Ui.pad(head, this, 16, 16, 16, 16);

        LinearLayout chips = Ui.row(this);
        chips.addView(Ui.tag(this, k.subject, Ui.PRI));
        chips.addView(Ui.hspacer(this, 6));
        chips.addView(Ui.tag(this, k.term, 0xFF8B909A));
        chips.addView(Ui.hspacer(this, 6));
        chips.addView(Ui.tag(this, "难度 " + k.level, 0xFFF5A623));
        head.addView(chips);
        head.addView(Ui.spacer(this, 10));
        head.addView(Ui.strong(this, k.title, 19, Ui.TXT));
        head.addView(Ui.spacer(this, 6));
        head.addView(Ui.tv(this, k.intro, 13, 0xFF5A606B));
        head.addView(Ui.spacer(this, 12));

        LinearLayout mv = Ui.row(this);
        mv.addView(Ui.tv(this, "掌握度", 11, Ui.SUB));
        mv.addView(Ui.hspacer(this, 8));
        View bar = Ui.progress(this, k.mastery, k.mastery >= 70 ? Ui.PRI : 0xFFF5A623, 6);
        mv.addView(bar, new LinearLayout.LayoutParams(0, dp(6), 1f));
        mv.addView(Ui.hspacer(this, 8));
        mv.addView(Ui.tv(this, k.mastery + "%", 11, Ui.SUB));
        head.addView(mv);
        p.addView(head);

        p.addView(Ui.spacer(this, 12));
        p.addView(sectionCard("考点清单", k.points, 0xFFF0F4FF));
        p.addView(Ui.spacer(this, 10));
        p.addView(sectionCard("详细讲解", k.teach, 0xFFFFFFFF));
        p.addView(Ui.spacer(this, 10));

        // 例题
        LinearLayout ex = Ui.card(this);
        ex.addView(label("典型例题", "📘"));
        ex.addView(Ui.spacer(this, 10));
        TextView qv = Ui.strong(this, k.example, 14, Ui.TXT);
        qv.setLineSpacing(dp(5), 1f);
        ex.addView(qv);
        p.addView(ex);

        p.addView(Ui.spacer(this, 10));
        p.addView(sectionCard("分步解析", k.exSolve, 0xFFE9FBF2));
        p.addView(Ui.spacer(this, 10));
        p.addView(sectionCard("举一反三", k.extend, 0xFFFFF6E3));
        p.addView(Ui.spacer(this, 10));
        p.addView(sectionCard("易错点提醒", k.mistakes, 0xFFFFEFED));

        p.addView(Ui.spacer(this, 10));
        p.addView(videoCard());

        p.addView(Ui.spacer(this, 18));
        LinearLayout acts = Ui.row(this);
        acts.addView(Ui.btn(this, "刷这组题", Ui.PRI, Color.WHITE, 48, v -> {
            go(PracticeActivity.class, "kid", k.id);
        }), new LinearLayout.LayoutParams(0, dp(48), 1.2f));
        acts.addView(Ui.hspacer(this, 10));
        acts.addView(Ui.btn(this, "问小笨AI", Color.WHITE, Ui.PRI, 48,
                v -> go(AIChatActivity.class, "question", "请用初二的水平讲解「" + k.title + "」，并给一道变式题")),
                new LinearLayout.LayoutParams(0, dp(48), 1f));
        p.addView(acts);

        sv.addView(p);
        root.addView(sv);
    }

    /** 讲解视频位：挂了精选视频就按点赞数展示最热的一条，没挂就给抖音搜索直达 */
    private View videoCard() {
        final Videos.V v = Videos.forKid(k.id, k.title);
        final boolean has = Videos.curated(k.id);
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.round(this, 0xFFF3F0FF, 16));
        Ui.pad(card, this, 14, 14, 14, 14);

        LinearLayout h = Ui.row(this);
        h.addView(Ui.text(this, "🎬", 14, Ui.TXT, false));
        h.addView(Ui.hspacer(this, 6));
        h.addView(Ui.strong(this, "讲解视频", 14, Ui.TXT));
        h.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        h.addView(Ui.tag(this, has ? "点赞最高" : "抖音搜索", 0xFF7A5CFF));
        card.addView(h);

        // 封面占位（抖音封面有防盗链，这里用深色块+播放符号，点开才加载）
        LinearLayout cover = Ui.col(this);
        cover.setBackground(Ui.round(this, 0xFF1D2030, 12));
        cover.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(has ? 108 : 0));
        if (has) {
            card.addView(Ui.spacer(this, 10));
            card.addView(cover, clp);
            cover.addView(Ui.text(this, "▶", 30, 0xFFFFFFFF, false));
        }

        if (has) {
            card.addView(Ui.spacer(this, 8));
            TextView t = Ui.tv(this, v.title, 13, 0xFF41464F);
            t.setMaxLines(2);
            card.addView(t);
            card.addView(Ui.spacer(this, 4));
            String meta = (v.url != null && v.url.contains("bilibili") ? "播放 " : "点赞 ")
                    + Videos.likeText(v.like) + (v.url != null && v.url.contains("bilibili") ? " · B站" : " · 抖音") + (Videos.count(k.id) > 1 ? " · 共 " + Videos.count(k.id) + " 个" : "");
            card.addView(Ui.tv(this, meta, 11, 0xFF8B90A0));
            card.addView(Ui.spacer(this, 10));
            TextView play = Ui.text(this, "播放这条讲解视频 ›", 13, 0xFF7A5CFF, true);
            play.setPadding(0, dp(4), 0, dp(2));
            play.setOnClickListener(vw -> Videos.open(this, v.url));
            card.addView(play);
            card.addView(Ui.spacer(this, 6));
            card.addView(Ui.tv(this, "热度按播放量（B站）或点赞数（抖音）排序；B站可站内播放，抖音需装 App。", 11, 0xFF9AA0AE));
        } else {
            card.addView(Ui.spacer(this, 8));
            card.addView(Ui.tv(this, v.title, 13, 0xFF41464F));
            card.addView(Ui.spacer(this, 4));
            card.addView(Ui.tv(this, v.author, 11, 0xFF8B90A0));
            card.addView(Ui.spacer(this, 10));
            TextView open = Ui.text(this, "打开抖音搜索这个知识点 ›", 13, 0xFF7A5CFF, true);
            open.setPadding(0, dp(4), 0, dp(2));
            card.addView(open);
            card.addView(Ui.spacer(this, 6));
            card.addView(Ui.tv(this, "这个考点还没配精选视频，先用搜索直达；配好后这里会直接显示点赞最高的那条。", 11, 0xFF9AA0AE));
            card.setOnClickListener(vw -> Videos.open(this, v.url));
            return card;
        }
        card.setOnClickListener(vw -> Videos.open(this, v.url));
        return card;
    }

    private LinearLayout label(String text, String emoji) {
        LinearLayout h = Ui.row(this);
        h.addView(Ui.text(this, emoji, 14, Ui.TXT, false));
        h.addView(Ui.hspacer(this, 6));
        h.addView(Ui.strong(this, text, 15, Ui.TXT));
        return h;
    }

    private LinearLayout sectionCard(String title, String body, int bg) {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.round(this, bg, 16));
        Ui.pad(card, this, 14, 14, 14, 14);
        TextView t = Ui.strong(this, title, 14, Ui.TXT);
        card.addView(t);
        card.addView(Ui.spacer(this, 8));
        TextView v = Ui.tv(this, body, 13, 0xFF41464F);
        v.setLineSpacing(dp(6), 1f);
        v.setTextIsSelectable(true);
        card.addView(v);
        return card;
    }
}
