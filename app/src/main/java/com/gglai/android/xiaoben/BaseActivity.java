package com.gglai.android.xiaoben;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class BaseActivity extends Activity {
    protected SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("leo.prefs", Context.MODE_PRIVATE);
        Ui.pad(getWindow().getDecorView(), this, 0, 0, 0, 0);
    }

    protected void lightStatusBar(boolean dark) {
        try {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            if (dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            getWindow().getDecorView().setSystemUiVisibility(flags);
            getWindow().setStatusBarColor(dark ? 0xFFFFFFFF : 0xFF000000);
        } catch (Throwable ignored) {
        }
    }

    protected LinearLayout root() {
        LinearLayout l = Ui.col(this);
        l.setBackgroundColor(Ui.BG);
        l.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(l);
        return l;
    }

    /** 顶部导航条：返回 + 标题 + 右侧操作 */
    protected LinearLayout header(LinearLayout parent, String title, String action, View.OnClickListener onAction) {
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(dp(6), 0, dp(14), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        TextView back = Ui.text(this, "‹", 26, Ui.TXT, true);
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(52)));
        back.setOnClickListener(v -> finish());
        bar.addView(back);

        TextView t = Ui.strong(this, title, 18, Ui.TXT);
        bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (action != null) {
            TextView a = Ui.text(this, action, 14, Ui.PRI, false);
            a.setPadding(dp(8), dp(6), dp(8), dp(6));
            a.setOnClickListener(onAction);
            bar.addView(a);
        }
        if (parent != null) parent.addView(bar);
        View line = new View(this);
        line.setBackgroundColor(Ui.LINE);
        if (parent != null) parent.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(0.7f)));
        return bar;
    }

    protected ScrollView scroll(LinearLayout parent) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        if (parent != null) parent.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return sv;
    }

    protected int dp(float v) {
        return Ui.dp(this, v);
    }

    protected void go(Class<?> cls) {
        startActivity(new Intent(this, cls));
    }

    protected void go(Class<?> cls, String key, String value) {
        Intent i = new Intent(this, cls);
        i.putExtra(key, value);
        startActivity(i);
    }

    protected void go(Class<?> cls, String k1, String v1, String k2, String v2) {
        Intent i = new Intent(this, cls);
        i.putExtra(k1, v1);
        if (k2 != null) i.putExtra(k2, v2);
        startActivity(i);
    }

    protected void go(Class<?> cls, String k1, String v1, String k2, String v2, String k3, String v3) {
        Intent i = new Intent(this, cls);
        i.putExtra(k1, v1);
        if (k2 != null) i.putExtra(k2, v2);
        if (k3 != null) i.putExtra(k3, v3);
        startActivity(i);
    }

    protected void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    protected void keepScreenOn(boolean on) {
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
}
