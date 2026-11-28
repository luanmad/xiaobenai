package com.gglai.android.xiaoben;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 站内播放页：用桌面 UA 打开 douyin.com/video/<id>，并吞掉 snssdk*:// 这类唤起 App 的私有协议。
 * 手机 UA 的抖音网页会 302 到 snssdk568863:// 深链，浏览器不认识就直接 ERR_UNKNOWN_URL_SCHEME；
 * 换桌面 UA + 拦截非 http(s) 跳转，才可能在 WebView 里把视频放出来。
 */
public class WebPlayerActivity extends BaseActivity {

    private WebView web;
    private LinearLayout tipBar;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Color.WHITE);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(0xFF1D2030);
        Ui.pad(bar, this, 14, 10, 14, 10);
        TextView back = Ui.text(this, "‹ 返回", 14, 0xFFFFFFFF, true);
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView appBtn = Ui.text(this, "抖音 App 打开", 13, 0xFFBFB6FF, true);
        appBtn.setOnClickListener(v -> {
            if (!Videos.openInApp(this, url())) toast("没检测到抖音 App，可用浏览器打开或先在应用商店安装抖音");
        });
        bar.addView(appBtn);
        bar.addView(Ui.hspacer(this, 12));
        TextView open = Ui.text(this, "浏览器打开", 13, 0xFFBFB6FF, true);
        open.setOnClickListener(v -> openExternal());
        bar.addView(open);
        root.addView(bar);

        tipBar = Ui.row(this);
        tipBar.setBackgroundColor(0xFFFFF4E5);
        Ui.pad(tipBar, this, 14, 8, 14, 8);
        tipBar.addView(Ui.tv(this, "加载中…B 站播放器可内嵌播放；若黑屏多为网络或该视频禁止外嵌，可点右上角用浏览器打开。", 11, 0xFF8A6B3D));
        root.addView(tipBar);

        web = new WebView(this);
        FrameLayout holder = new FrameLayout(this);
        holder.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setUserAgentString("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0 Safari/537.36");
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url == null) return true;
                if (url.startsWith("http://") || url.startsWith("https://")) return false;
                return true;                     // snssdk1128:// 等私有协议一律吞掉，不报 ERR_UNKNOWN_URL_SCHEME
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (tipBar != null) tipBar.setVisibility(View.GONE);
            }
        });

        String url = getIntent().getStringExtra("url");
        if (url == null || url.isEmpty()) {
            toast("没有拿到视频地址");
            finish();
            return;
        }
        web.loadUrl(Videos.playUrl(url));
        setContentView(root);
    }

    private String url() {
        return getIntent().getStringExtra("url");
    }

    private void openExternal() {
        String u = url();
        if (u == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("没有可打开链接的应用");
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            try {
                web.loadUrl("about:blank");
                web.destroy();
            } catch (Throwable ignore) {
            }
        }
        super.onDestroy();
    }
}
