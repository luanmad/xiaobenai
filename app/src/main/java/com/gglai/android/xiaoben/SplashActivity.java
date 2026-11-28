package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 闪屏页（对应 SplashActivity）。 */
public class SplashActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Color.WHITE);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        setContentView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(Ui.spacer(this, 0), new LinearLayout.LayoutParams(1, 0, 0.42f));

        android.widget.ImageView logo = Ui.logo(this, 108);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(108), dp(108));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(logo, lp);

        root.addView(Ui.spacer(this, 22));
        TextView name = Ui.strong(this, "小笨AI", 26, Ui.TXT);
        name.setGravity(Gravity.CENTER);
        name.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(name);
        root.addView(Ui.spacer(this, 8));

        TextView sub = Ui.tv(this, "AI 学习助手 · 复刻演示版", 13, Ui.SUB);
        sub.setGravity(Gravity.CENTER);
        sub.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sub);

        root.addView(Ui.spacer(this, 0), new LinearLayout.LayoutParams(1, 0, 0.4f));

        TextView tip = Ui.tv(this, "题目不会？拍一下就有答案", 12, 0xFFAEB4BF);
        tip.setGravity(Gravity.CENTER);
        tip.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(tip);
        root.addView(Ui.spacer(this, 26));

        TextView bottom = Ui.tv(this, "本地演示数据 · 不连接任何线上服务", 11, 0xFFC3C8D2);
        bottom.setGravity(Gravity.CENTER);
        bottom.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(bottom);
        root.addView(Ui.spacer(this, 34));

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (isFinishing()) return;
            if (prefs.getBoolean("logged", false)) {
                go(HomeActivity.class);
            } else {
                go(LoginActivity.class);
            }
            finish();
        }, 1600L);
    }
}
