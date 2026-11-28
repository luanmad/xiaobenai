package com.gglai.android.xiaoben;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** 设置页：个人资料与学习设置均可编辑，保存在本机。 */
public class SettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "设置", null, null);

        ScrollView sv = scroll(root);
        LinearLayout p = Ui.col(this);
        Ui.pad(p, this, 14, 12, 14, 20);

        p.addView(identityCard());

        p.addView(Ui.spacer(this, 12));
        p.addView(rowCard("个人资料", new String[][]{
                {"👤", "昵称", "name", "小笨同学", "text"},
                {"📱", "手机号", "phone", "未填写", "phone"},
                {"🏫", "学校", "school", "未填写", "text"},
                {"🏫", "班级", "class", "八年级 3 班", "text"},
                {"👨‍👩‍👧", "家长手机号", "parent_phone", "未填写", "phone"},
        }));

        p.addView(Ui.spacer(this, 12));
        p.addView(rowCard("学习设置", new String[][]{
                {"🎓", "年级", "grade", "八年级", "text"},
                {"📚", "学科", "subject", "数学 / 物理 / 英语", "text"},
                {"📖", "教材版本", "textbook", "人教版", "text"},
                {"⏰", "每日提醒时间", "remind", "19:30", "text"},
                {"🌐", "题库服务器地址", "bank_server", "http://192.168.1.10:8080", "text"},
                {"🧾", "方舟 API Key", "ark_key", "填方舟 API Key", "text"},
                {"🤖", "方舟模型", "ark_model", "doubao-seed-2-1-lite-260915", "text"},
                {"🔐", "OCR AccessKey", "ocr_ak", "填视觉 OCR 的 AK", "text"},
                {"🔑", "OCR SecretKey", "ocr_sk", "填视觉 OCR 的 SK", "text"},
        }));

        p.addView(Ui.spacer(this, 10));
        p.addView(ocrModeRow());

        p.addView(Ui.spacer(this, 12));

        LinearLayout swGroup = Ui.card(this);
        swGroup.setPadding(0, 0, 0, 0);
        swGroup.addView(switchRow("仅 Wi-Fi 下下载", true));
        swGroup.addView(Ui.divider(this));
        swGroup.addView(switchRow("错题自动收录", true));
        swGroup.addView(Ui.divider(this));
        swGroup.addView(switchRow("个性化推荐", false));
        p.addView(swGroup);

        p.addView(Ui.spacer(this, 12));
        p.addView(group("通用", new String[][]{
                {"🔑", "修改密码", "本地账号无需密码"},
                {"🧹", "清除缓存", "点击清理"},
                {"🔄", "检查题库更新", Store.source + " v" + Store.version},
                {"🔍", "OCR 引擎自检", "云端识别测试"},
                {"📄", "服务协议与隐私政策", ""},
                {"ℹ️", "关于小笨AI", "v" + version()},
        }));

        p.addView(Ui.spacer(this, 18));

        TextView logout = Ui.btn(this, "退出登录", 0xFFFFEDEA, Ui.RED, 48, v -> {
            prefs.edit().putBoolean("logged", false).apply();
            toast("已退出登录");
            go(LoginActivity.class);
            finish();
        });
        p.addView(logout, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        p.addView(Ui.spacer(this, 16));
        TextView ver = Ui.tv(this, "小笨AI 离线版 · v" + version() + "\n数据全部保存在本机，不连接官方服务器", 11, 0xFFB4BAC5);
        ver.setGravity(Gravity.CENTER);
        p.addView(ver);
        p.addView(Ui.spacer(this, 20));

        sv.addView(p);
    }

    /** 身份：学生 / 老师 / 家长。首页卡片与学习工具都按它裁剪，作业中心三个标签也跟它走。 */
    private View identityCard() {
        final String[] ROLES = {"学生", "老师", "家长"};
        LinearLayout wrap = Ui.col(this);
        TextView t = Ui.strong(this, "身份", 12, Ui.SUB);
        t.setPadding(dp(4), 0, 0, dp(8));
        wrap.addView(t);

        LinearLayout card = Ui.card(this);
        card.setPadding(0, 0, 0, 0);
        LinearLayout row = Ui.row(this);
        Ui.pad(row, this, 13, 14, 13, 14);
        row.addView(Ui.text(this, "🎭", 15, Ui.TXT, false));
        row.addView(Ui.hspacer(this, 10));
        row.addView(Ui.tv(this, "当前身份", 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView value = Ui.tv(this, Profile.role(this), 12, Ui.SUB);
        row.addView(value);
        row.addView(Ui.hspacer(this, 6));
        row.addView(Ui.tv(this, "›", 17, 0xFFC3C8D2));
        row.setOnClickListener(v -> {
            int cur = 0;
            for (int i = 0; i < ROLES.length; i++) if (ROLES[i].equals(Profile.role(this))) cur = i;
            try {
                new android.app.AlertDialog.Builder(this)
                        .setTitle("选择身份")
                        .setSingleChoiceItems(ROLES, cur, (d, which) -> {
                            Profile.setRole(this, ROLES[which]);
                            value.setText(ROLES[which]);
                            toast("已切换为「" + ROLES[which] + "」，首页与作业中心已按新身份展示");
                            d.dismiss();
                        })
                        .setNegativeButton("取消", null)
                        .show();
            } catch (Throwable ignored) {
            }
        });
        card.addView(row);
        card.addView(Ui.divider(this));
        TextView tip = Ui.tv(this, "学生：首页只留学习相关，隐藏班级作业与学习小组；老师/家长：显示班级作业、学习小组与作文批改", 11, 0xFFB4BAC5);
        tip.setPadding(dp(13), dp(10), dp(13), dp(12));
        card.addView(tip);
        wrap.addView(card);
        return wrap;
    }

    /** items: {emoji, 名称, Profile key, 默认值, 输入类型} */
    private View rowCard(String title, String[][] items) {
        LinearLayout wrap = Ui.col(this);
        TextView t = Ui.strong(this, title, 12, Ui.SUB);
        t.setPadding(dp(4), 0, 0, dp(8));
        wrap.addView(t);

        LinearLayout card = Ui.card(this);
        card.setPadding(0, 0, 0, 0);
        for (int i = 0; i < items.length; i++) {
            final String key = items[i][2];
            final String def = items[i][3];
            final String label = items[i][1];
            final String type = items[i][4];

            LinearLayout row = Ui.row(this);
            row.setPadding(dp(13), dp(14), dp(13), dp(14));
            row.addView(Ui.text(this, items[i][0], 15, Ui.TXT, false));
            row.addView(Ui.hspacer(this, 10));
            row.addView(Ui.tv(this, label, 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String val = Profile.get(this, key, def);
            if ("grade".equals(key)) val = Grade.current(this);
            if ("phone".equals(type) && !val.isEmpty()) val = Profile.maskedPhone(this);
            row.addView(Ui.tv(this, val, 12, Ui.SUB));
            row.addView(Ui.hspacer(this, 6));
            row.addView(Ui.tv(this, "›", 17, 0xFFC3C8D2));
            row.setOnClickListener(v -> {
                if ("grade".equals(key)) chooseGrade();
                else edit(label, key, def, "phone".equals(type));
            });
            card.addView(row);
            if (i != items.length - 1) card.addView(Ui.divider(this));
        }
        wrap.addView(card);
        return wrap;
    }

    /** 年级选择器：切换后知识、题库、错题本、推荐全部按年级过滤，回到首页重新渲染。 */
    private void chooseGrade() {
        final String[] grades = Grade.ALL;
        int cur = 0;
        for (int i = 0; i < grades.length; i++) if (grades[i].equals(Grade.current(this))) cur = i;
        new AlertDialog.Builder(this)
                .setTitle("选择年级")
                .setSingleChoiceItems(grades, cur, (d, which) -> {
                    String g = grades[which];
                    d.dismiss();
                    if (g.equals(Grade.current(this))) return;
                    if (!Grade.hasContent(g)) {
                        toast("「" + g + "」内容正在整理，先保留当前年级");
                        return;
                    }
                    Grade.set(this, g);
                    toast("已切换到「" + g + "」，知识 / 题库 / 错题本已同步");
                    Intent it = new Intent(this, HomeActivity.class);
                    it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(it);
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void edit(final String label, final String key, final String def, boolean phone) {        EditText et = new EditText(this);
        String cur = Profile.get(this, key, def);
        et.setText(cur);
        et.setHint(def);
        et.setSingleLine(true);
        et.setSelection(cur.length());
        et.setTextSize(15);
        et.setInputType(phone ? InputType.TYPE_CLASS_PHONE : InputType.TYPE_CLASS_TEXT);
        int pad = dp(16);
        et.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("编辑" + label)
                .setView(et)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String v = et.getText().toString().trim();
                    if (v.isEmpty()) v = def;
                    if (phone && !v.matches("\\d{6,13}")) {
                        toast("手机号请填 6—13 位数字");
                        return;
                    }
                    Profile.set(this, key, v);
                    toast(label + "已保存");
                    recreate();
                })
                .show();
    }

    private View group(String title, String[][] items) {
        LinearLayout wrap = Ui.col(this);
        TextView t = Ui.strong(this, title, 12, Ui.SUB);
        t.setPadding(dp(4), 0, 0, dp(8));
        wrap.addView(t);

        LinearLayout card = Ui.card(this);
        card.setPadding(0, 0, 0, 0);
        for (int i = 0; i < items.length; i++) {
            LinearLayout row = Ui.row(this);
            row.setPadding(dp(13), dp(14), dp(13), dp(14));
            row.addView(Ui.text(this, items[i][0], 15, Ui.TXT, false));
            row.addView(Ui.hspacer(this, 10));
            row.addView(Ui.tv(this, items[i][1], 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (items[i][2].length() > 0) row.addView(Ui.tv(this, items[i][2], 12, Ui.SUB));
            row.addView(Ui.hspacer(this, 6));
            row.addView(Ui.tv(this, "›", 17, 0xFFC3C8D2));
            final String name = items[i][1];
            row.setOnClickListener(v -> {
                if (name.contains("检查题库")) RemoteBank.check(SettingsActivity.this, true);
                else if (name.contains("OCR")) ocrSelfTest();
                else if (name.contains("隐私")) go(PrivacyActivity.class);
                else if (name.contains("清除缓存")) {
                    clearCache();
                    toast("已清除缓存");
                    recreate();
                } else toast(name);
            });
            card.addView(row);
            if (i != items.length - 1) card.addView(Ui.divider(this));
        }
        wrap.addView(card);
        return wrap;
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "1.6.2";
        }
    }

    /** OCR 引擎选择：自动 / 方舟 / 视觉 OCR，点了弹选择框 */
    private View ocrModeRow() {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(13), dp(14), dp(13), dp(14));
        row.addView(Ui.text(this, "🧠", 15, Ui.TXT, false));
        row.addView(Ui.hspacer(this, 10));
        row.addView(Ui.tv(this, "OCR 引擎", 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.tv(this, OcrClient.modeLabel(this), 12, Ui.SUB));
        row.addView(Ui.hspacer(this, 6));
        row.addView(Ui.tv(this, "›", 17, 0xFFC3C8D2));
        row.setOnClickListener(v -> {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("OCR 引擎")
                    .setItems(new String[]{"自动（方舟优先，失败换视觉 OCR）",
                    "方舟视觉模型（API Key）", "视觉 OCR（AK/SK）"}, (d, which) -> {
                        String m = which == 0 ? "auto" : which == 1 ? "ark" : "volc";
                        Profile.set(this, "ocr_mode", m);
                        recreate();
                    }).show();
        });
        card.addView(row);
        return card;
    }

    /** 用内置文字图跑一遍云 OCR（方舟 / 视觉 OCR），回显识别结果 */
    private void ocrSelfTest() {
        final String sample = "一次函数 y=2x+3 的图象不经过第几象限";
        try {
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(760, 130, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cvs = new android.graphics.Canvas(bmp);
            cvs.drawColor(android.graphics.Color.WHITE);
            android.graphics.Paint pt = new android.graphics.Paint();
            pt.setAntiAlias(true);
            pt.setColor(android.graphics.Color.BLACK);
            pt.setTextSize(40);
            cvs.drawText(sample, 20, 80, pt);
            java.io.File f = new java.io.File(getCacheDir(), "ocr_selftest.png");
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            out.close();
            toast("正在跑 OCR 自检，约 2-5 秒…");
            OcrClient.run(this, f.getAbsolutePath(), new OcrClient.Cb() {
                @Override
                public void onStage(String stage) {
                }

                @Override
                public void onResult(String text, String err, long cost) {
                    StringBuilder msg = new StringBuilder();
                    msg.append("引擎：").append(OcrClient.modeLabel(SettingsActivity.this)).append("\n");
                    msg.append("样例文字：").append(sample).append("\n");
                    msg.append("识别结果：").append(text == null ? "（失败）" : text).append("\n");
                    msg.append("耗时：").append(cost).append("ms\n");
                    if (err != null) msg.append("\n失败原因：\n").append(err);
                    showDialog("OCR 引擎自检", msg.toString());
                }
            });
        } catch (Throwable e) {
            showDialog("OCR 引擎自检", "自检准备失败：" + e.getClass().getSimpleName() + " - " + e.getMessage());
        }
    }

    private void showDialog(String title, String msg) {
        try {
            new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(msg)
                    .setPositiveButton("知道了", null).show();
        } catch (Throwable ignored) {
        }
    }

    private void clearCache() {
        try {
            java.io.File c = getCacheDir();
            java.io.File[] fs = c.listFiles();
            if (fs != null) for (java.io.File f : fs) f.delete();
        } catch (Throwable ignored) {
        }
    }

    private View switchRow(String label, boolean on) {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(13), dp(10), dp(13), dp(10));
        row.addView(Ui.tv(this, label, 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setButtonTintList(ColorStateList.valueOf(Ui.PRI));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> toast((isChecked ? "已开启：" : "已关闭：") + label));
        row.addView(sw);
        return row;
    }
}
