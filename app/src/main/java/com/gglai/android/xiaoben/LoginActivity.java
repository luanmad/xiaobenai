package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 登录页（对应 FastLoginActivity / LoginChannelListTransparentActivity）。 */
public class LoginActivity extends BaseActivity {

    private EditText phone, code;
    private TextView codeBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();

        LinearLayout top = Ui.row(this);
        Ui.pad(top, this, 14, 14, 14, 0);
        TextView close = Ui.text(this, "✕", 20, 0xFF9AA0AA, false);
        close.setPadding(dp(6), dp(6), dp(6), dp(6));
        close.setOnClickListener(v -> finish());
        top.addView(close);
        root.addView(top);

        LinearLayout head = Ui.col(this);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(head, this, 28, 30, 28, 0);
        TextView title = Ui.strong(this, "登录小笨AI", 26, Ui.TXT);
        title.setGravity(Gravity.CENTER);
        title.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.addView(title);
        head.addView(Ui.spacer(this, 10));
        TextView subtitle = Ui.tv(this, "登录后可同步错题本与学习记录", 13, Ui.SUB);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.addView(subtitle);
        root.addView(head);

        LinearLayout form = Ui.col(this);
        Ui.pad(form, this, 24, 26, 24, 0);

        phone = input("请输入手机号", InputType.TYPE_CLASS_PHONE);
        form.addView(phone);
        form.addView(Ui.spacer(this, 12));

        LinearLayout codeRow = Ui.row(this);
        codeRow.setBackground(Ui.round(this, 0xFFF3F5F9, 12));
        code = new EditText(this);
        code.setHint("验证码");
        code.setTextSize(15);
        code.setHintTextColor(0xFFB4BAC5);
        code.setTextColor(Ui.TXT);
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        code.setBackgroundColor(Color.TRANSPARENT);
        code.setPadding(dp(16), dp(14), dp(8), dp(14));
        code.setSingleLine(true);
        codeRow.addView(code, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        codeBtn = Ui.text(this, "获取验证码", 13, Ui.PRI, false);
        codeBtn.setPadding(dp(12), dp(14), dp(16), dp(14));
        codeBtn.setOnClickListener(v -> sendCode());
        codeRow.addView(codeBtn);
        form.addView(codeRow);
        form.addView(Ui.spacer(this, 24));

        form.addView(Ui.btn(this, "登录", Ui.PRI, Color.WHITE, 50, v -> doLogin()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));

        TextView hint = Ui.tv(this, "本地账号模式：任意 11 位手机号 + 6 位验证码即可登录，数据保存在本机", 11, 0xFFA6ACB8);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(14), 0, 0);
        form.addView(hint);
        root.addView(form);

        root.addView(Ui.spacer(this, 0), new LinearLayout.LayoutParams(1, 0, 0.28f));

        LinearLayout others = Ui.col(this);
        Ui.pad(others, this, 24, 0, 24, 20);
        LinearLayout lineRow = Ui.row(this);
        lineRow.addView(line(), new LinearLayout.LayoutParams(0, dp(0.7f), 1f));
        TextView or = Ui.tv(this, "其他登录方式", 12, 0xFFA6ACB8);
        or.setPadding(dp(12), 0, dp(12), 0);
        lineRow.addView(or);
        lineRow.addView(line(), new LinearLayout.LayoutParams(0, dp(0.7f), 1f));
        others.addView(lineRow);
        others.addView(Ui.spacer(this, 18));

        LinearLayout ch = Ui.row(this);
        ch.setGravity(Gravity.CENTER);
        ch.addView(channel("微", 0xFF2DBB55), lpW(0));
        ch.addView(Ui.hspacer(this, 22));
        ch.addView(channel("Q", 0xFF12B7F5), lpW(0));
        ch.addView(Ui.hspacer(this, 22));
        ch.addView(channel("本", 0xFF2F6BFF), lpW(0));
        others.addView(ch);
        others.addView(Ui.spacer(this, 12));
        TextView oneKeyTip = Ui.tv(this, "本机一键登录（演示）", 12, Ui.SUB);
        oneKeyTip.setGravity(Gravity.CENTER);
        oneKeyTip.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        oneKeyTip.setOnClickListener(v -> oneKey());
        others.addView(oneKeyTip);

        root.addView(others);

        TextView agree = Ui.tv(this, "登录即代表你已同意《用户服务协议》与《隐私政策》", 11, 0xFFB4BAC5);
        agree.setGravity(Gravity.CENTER);
        agree.setPadding(dp(24), dp(4), dp(24), dp(20));
        root.addView(agree);
    }

    private LinearLayout.LayoutParams lpW(int unused) {
        return new LinearLayout.LayoutParams(dp(44), dp(44));
    }

    private View line() {
        View v = new View(this);
        v.setBackgroundColor(Ui.LINE);
        return v;
    }

    private EditText input(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(15);
        e.setHintTextColor(0xFFB4BAC5);
        e.setTextColor(Ui.TXT);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setBackground(Ui.round(this, 0xFFF3F5F9, 12));
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    private TextView channel(String s, int color) {
        TextView t = Ui.strong(this, s, 16, color);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.roundStroke(this, Color.WHITE, 22, 0xFFE6E9F0));
        t.setOnClickListener(v -> oneKey());
        return t;
    }

    private void sendCode() {
        String p = phone.getText().toString().trim();
        if (p.length() < 11) {
            toast("请输入 11 位手机号");
            return;
        }
        toast("验证码已发送（本地校验：输入 6 位数字即可）");
        codeBtn.setTextColor(0xFFB4BAC5);
        codeBtn.setText("已发送");
        codeBtn.setOnClickListener(null);
    }

    private void oneKey() {
        phone.setText("13800000000");
        code.setText("123456");
        toast("已填入演示账号");
    }

    private void doLogin() {
        String p = phone.getText().toString().trim();
        if (p.length() < 11) {
            toast("请输入 11 位手机号");
            return;
        }
        if (code.getText().toString().trim().length() < 4) {
            toast("请输入验证码");
            return;
        }
        prefs.edit().putBoolean("logged", true).apply();
        Profile.set(this, "phone", p);
        toast("登录成功");
        go(HomeActivity.class);
        finish();
    }
}
