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

/** 作业中心（对应 LeoClassHomeActivity / HomeworkClassListActivity），含学生/老师/家长三种身份。 */
public class HomeworkHomeActivity extends BaseActivity {

    private LinearLayout container;
    private int role = 0; // 0 学生 1 老师 2 家长
    private static final String[] ROLE_NAMES = {"学生", "老师", "家长"};
    private static final String[] ROLES = {"我是学生", "我是老师", "我是家长"};
    private final TextView[] roleViews = new TextView[3];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        role = roleIndexOf(Profile.role(this));
        header(root, "作业中心", "身份管理", v -> showRoleDialog());

        LinearLayout tabs = Ui.row(this);
        tabs.setBackgroundColor(Color.WHITE);
        Ui.pad(tabs, this, 12, 8, 12, 10);
        for (int i = 0; i < ROLES.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, ROLES[i], 13, Ui.SUB, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(4), dp(8), dp(4), dp(8));
            t.setOnClickListener(v -> {
                role = idx;
                Profile.setRole(this, ROLE_NAMES[idx]);
                paintRoles();
                render();
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            roleViews[i] = t;
        }
        root.addView(tabs);

        ScrollView sv = scroll(root);
        container = Ui.col(this);
        Ui.pad(container, this, 14, 12, 14, 18);
        sv.addView(container);

        paintRoles();
        render();
    }

    private int roleIndexOf(String name) {
        for (int i = 0; i < ROLE_NAMES.length; i++) if (ROLE_NAMES[i].equals(name)) return i;
        return 0;
    }

    /** 身份管理：真正切换身份并落盘，首页的班级作业/学习小组也跟着变 */
    private void showRoleDialog() {
        try {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("身份管理")
                    .setSingleChoiceItems(ROLES, role, (d, which) -> {
                        role = which;
                        Profile.setRole(this, ROLE_NAMES[which]);
                        paintRoles();
                        render();
                        toast("已切换为「" + ROLE_NAMES[which] + "」");
                        d.dismiss();
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Throwable t) {
            toast("打开失败：" + t.getMessage());
        }
    }

    private void paintRoles() {
        for (int i = 0; i < roleViews.length; i++) {
            boolean on = i == role;
            roleViews[i].setTextColor(on ? Color.WHITE : Ui.SUB);
            roleViews[i].setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            roleViews[i].setBackground(on ? Ui.round(this, Ui.PRI, 15) : Ui.round(this, 0x00000000, 15));
        }
    }

    private void render() {
        container.removeAllViews();
        if (role == 1) renderTeacher();
        else if (role == 2) renderParent();
        else renderStudent();
    }

    // ---------------- 学生 ----------------
    private void renderStudent() {
        LinearLayout stat = Ui.col(this);
        stat.setBackground(Ui.gradient(this, new int[]{0xFF5C8DFF, 0xFF2F6BFF}, 18));
        Ui.pad(stat, this, 16, 16, 16, 16);
        stat.addView(Ui.tv(this, "本周作业完成情况", 12, 0xE6FFFFFF));
        stat.addView(Ui.spacer(this, 6));
        stat.addView(Ui.strong(this, "待提交 2 份 · 已交 2 份", 20, Color.WHITE));
        stat.addView(Ui.spacer(this, 12));
        stat.addView(Ui.progress(this, 50, 0xFFFFC53D, 6),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
        container.addView(stat);

        container.addView(Ui.spacer(this, 16));
        container.addView(sectionTitle("待提交", null));
        container.addView(Ui.spacer(this, 10));
        int pending = 0;
        for (Data.Hw h : Data.HOMEWORKS) {
            if (h.status == 0) {
                pending++;
                container.addView(hwCard(h));
                container.addView(Ui.spacer(this, 10));
            }
        }
        if (pending == 0) container.addView(empty("作业都交完啦 ~"));

        container.addView(Ui.spacer(this, 6));
        container.addView(sectionTitle("已完成", null));
        container.addView(Ui.spacer(this, 10));
        for (Data.Hw h : Data.HOMEWORKS) {
            if (h.status != 0) {
                container.addView(hwCard(h));
                container.addView(Ui.spacer(this, 10));
            }
        }

        container.addView(Ui.spacer(this, 6));
        TextView submit = Ui.btn(this, "拍照提交作业", Ui.PRI, Color.WHITE, 50,
                v -> go(HomeworkSubmitActivity.class, "role", "student"));
        container.addView(submit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
    }

    // ---------------- 老师 ----------------
    private void renderTeacher() {
        container.addView(sectionTitle("我的班级", "＋ 创建班级"));
        container.addView(Ui.spacer(this, 10));

        for (Data.Klass k : Data.CLASSES) {
            LinearLayout card = Ui.card(this);
            LinearLayout h = Ui.row(this);
            TextView icon = Ui.text(this, "🏫", 18, Ui.TXT, false);
            icon.setGravity(Gravity.CENTER);
            icon.setBackground(Ui.round(this, Ui.SOFT, 12));
            h.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
            h.addView(Ui.hspacer(this, 12));
            LinearLayout info = Ui.col(this);
            info.addView(Ui.strong(this, k.name, 15, Ui.TXT));
            info.addView(Ui.spacer(this, 4));
            info.addView(Ui.tv(this, k.school + " · " + k.students + " 名学生", 11, Ui.SUB));
            h.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            h.addView(Ui.tv(this, "›", 18, 0xFFC3C8D2));
            card.addView(h);

            card.addView(Ui.spacer(this, 12));
            card.addView(Ui.divider(this));
            card.addView(Ui.spacer(this, 10));
            LinearLayout f = Ui.row(this);
            f.addView(Ui.tv(this, "待批改 12 份", 12, 0xFFF5A623), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView chk = Ui.text(this, "去批改 →", 12, Ui.PRI, true);
            chk.setOnClickListener(v -> go(HomeworkCheckResultActivity.class));
            f.addView(chk);
            card.addView(f);

            final String kid = k.id;
            card.setOnClickListener(v -> toast("班级详情（演示）：" + kid));
            container.addView(card);
            container.addView(Ui.spacer(this, 12));
        }

        container.addView(Ui.spacer(this, 4));
        LinearLayout arrange = Ui.card(this);
        arrange.addView(Ui.strong(this, "布置今天的作业", 15, Ui.TXT));
        arrange.addView(Ui.spacer(this, 6));
        arrange.addView(Ui.tv(this, "选知识点 → 选班级 → 设截止时间 → 发布", 12, Ui.SUB));
        arrange.addView(Ui.spacer(this, 12));
        arrange.addView(Ui.btn(this, "去布置", Ui.PRI, Color.WHITE, 46,
                v -> go(HomeworkArrangeActivity.class)),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        container.addView(arrange);

        container.addView(Ui.spacer(this, 12));
        container.addView(Ui.tv(this, "提示：布置后会推送给学生，默认今晚 20:00 截止。", 11, Ui.SUB));
    }

    // ---------------- 家长 ----------------
    private void renderParent() {
        LinearLayout child = Ui.card(this);
        LinearLayout h = Ui.row(this);
        android.widget.ImageView avatar = Ui.logo(this, 24);
        h.addView(avatar, new LinearLayout.LayoutParams(dp(44), dp(44)));
        h.addView(Ui.hspacer(this, 10));
        LinearLayout info = Ui.col(this);
        info.addView(Ui.strong(this, "小笨同学", 15, Ui.TXT));
        info.addView(Ui.spacer(this, 4));
        info.addView(Ui.tv(this, "八年级 3 班 · 家长账号已绑定", 11, Ui.SUB));
        h.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(Ui.tag(this, "已认证", Ui.GREEN));
        child.addView(h);
        container.addView(child);

        container.addView(Ui.spacer(this, 16));
        container.addView(sectionTitle("孩子今天的作业", null));
        container.addView(Ui.spacer(this, 10));
        for (Data.Hw hw : Data.HOMEWORKS) {
            container.addView(hwCard(hw));
            container.addView(Ui.spacer(this, 10));
        }

        container.addView(Ui.spacer(this, 6));
        container.addView(Ui.btn(this, "拍照批改孩子的作业", 0xFFF5A623, Color.WHITE, 50,
                v -> go(HomeworkSubmitActivity.class, "role", "parent")),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
    }

    // ---------------- 组件 ----------------
    private View sectionTitle(String text, String action) {
        LinearLayout row = Ui.row(this);
        row.addView(Ui.strong(this, text, 16, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            TextView a = Ui.tv(this, action, 12, Ui.PRI);
            a.setOnClickListener(v -> go(HomeworkCreateClassActivity.class));
            row.addView(a);
        }
        return row;
    }

    private View empty(String text) {
        TextView t = Ui.tv(this, text, 13, Ui.SUB);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(26), 0, dp(26));
        t.setBackground(Ui.round(this, Color.WHITE, 14));
        return t;
    }

    private View hwCard(final Data.Hw h) {
        LinearLayout card = Ui.card(this);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.tag(this, h.subject, Ui.PRI));
        top.addView(Ui.hspacer(this, 8));
        TextView status = Ui.tag(this, h.statusText(),
                h.status == 0 ? 0xFFF5A623 : (h.status == 1 ? 0xFF2F6BFF : Ui.GREEN));
        top.addView(status);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(Ui.tv(this, h.total + " 题", 11, 0xFFB4BAC5));
        card.addView(top);

        card.addView(Ui.spacer(this, 10));
        card.addView(Ui.strong(this, h.title, 15, Ui.TXT));
        card.addView(Ui.spacer(this, 6));
        card.addView(Ui.tv(this, h.teacher + " · " + h.scope + " · " + h.deadline, 11, Ui.SUB));
        card.addView(Ui.spacer(this, 10));
        card.addView(Ui.divider(this));
        card.addView(Ui.spacer(this, 8));

        LinearLayout foot = Ui.row(this);
        TextView left = Ui.tv(this, h.status == 2 ? "正确 " + h.correct + " / 错 " + h.wrong : "点击查看题目", 12, Ui.SUB);
        foot.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView action = Ui.text(this, h.status == 0 ? "去提交 →" : (h.status == 1 ? "查看详情 →" : "看批改 →"), 12, Ui.PRI, true);
        foot.addView(action);
        card.addView(foot);

        card.setOnClickListener(v -> {
            if (h.status == 2) go(HomeworkCheckResultActivity.class);
            else {
                Intent i = new Intent(this, HomeworkDetailActivity.class);
                i.putExtra("id", h.id);
                startActivity(i);
            }
        });
        return card;
    }
}
