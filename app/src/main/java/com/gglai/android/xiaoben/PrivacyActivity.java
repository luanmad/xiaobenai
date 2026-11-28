package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 首次启动的服务协议 / 隐私政策（对应 UserPrivacyAgreementActivityV2）。 */
public class PrivacyActivity extends BaseActivity {

    private CheckBox check;
    private TextView agree;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();

        LinearLayout titleBox = Ui.col(this);
        Ui.pad(titleBox, this, 20, 26, 20, 10);
        titleBox.addView(Ui.strong(this, "服务协议与隐私政策", 24, Ui.TXT));
        titleBox.addView(Ui.spacer(this, 8));
        titleBox.addView(Ui.tv(this, "为了保障你的权益，请阅读并同意以下条款", 13, Ui.SUB));
        root.addView(titleBox);

        ScrollView sv = scroll(root);
        LinearLayout body = Ui.col(this);
        Ui.pad(body, this, 22, 6, 22, 22);

        body.addView(section("一、关于本演示应用",
                "本应用是对「小笨AI」产品结构的学习性复刻演示，仅用于界面与交互流程展示，不包含任何官方源码、素材或线上接口。所有题目、解析、学习数据均为内置示例，不会上传你的任何信息。"));
        body.addView(section("二、信息收集",
                "演示版本不申请通讯录、位置、短信等权限；仅在你主动点击「拍照搜题」时申请相机权限，用于本地取景。相机画面与照片不会离开本机，也不会被上传。"));
        body.addView(section("三、账号与登录",
                "登录页面的手机号与验证码为演示交互，不接入真实短信通道，任何输入都不会被发送到服务器，也不会被存储。"));
        body.addView(section("四、内容与知识产权",
                "「小笨AI」相关商标、名称与产品设计归原权利人所有。本演示仅用于学习研究，请勿用于商业分发。"));
        body.addView(section("五、你的选择",
                "你可以随时在系统设置中撤回相机权限；点击「暂不使用」将直接退出本演示应用。"));

        TextView note = Ui.tv(this, "完整协议文本仅作演示示意，不构成法律文本。", 12, 0xFFA6ACB8);
        Ui.pad(note, this, 0, 8, 0, 0);
        body.addView(note);

        sv.addView(body);

        LinearLayout bottom = Ui.col(this);
        bottom.setBackgroundColor(Color.WHITE);
        Ui.pad(bottom, this, 20, 14, 20, 14);

        LinearLayout rowAgree = Ui.row(this);
        check = new CheckBox(this);
        check.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.PRI));
        rowAgree.addView(check);
        TextView label = Ui.tv(this, "我已阅读并同意《用户服务协议》和《隐私政策》", 12, 0xFF4A4F59);
        rowAgree.addView(label);
        bottom.addView(rowAgree);
        bottom.addView(Ui.spacer(this, 12));

        agree = Ui.btn(this, "同意并继续", Ui.PRI, Color.WHITE, 48, v -> {
            if (!check.isChecked()) {
                toast("请先阅读并勾选协议");
                return;
            }
            prefs.edit().putBoolean("privacy", true).apply();
            go(SplashActivity.class);
            finish();
        });
        bottom.addView(agree, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        TextView refuse = Ui.tv(this, "暂不使用", 13, Ui.SUB);
        refuse.setGravity(android.view.Gravity.CENTER);
        refuse.setPadding(0, dp(14), 0, dp(4));
        refuse.setOnClickListener(v -> finishAffinity());
        bottom.addView(refuse);

        root.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private View section(String title, String text) {
        LinearLayout l = Ui.col(this);
        Ui.pad(l, this, 0, 14, 0, 6);
        l.addView(Ui.strong(this, title, 15, Ui.TXT));
        l.addView(Ui.spacer(this, 8));
        TextView t = Ui.tv(this, text, 13, 0xFF5A606B);
        t.setLineSpacing(dp(6), 1f);
        l.addView(t);
        return l;
    }
}
