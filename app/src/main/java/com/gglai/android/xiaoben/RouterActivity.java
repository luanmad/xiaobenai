package com.gglai.android.xiaoben;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/**
 * 冷启动与深链入口（对应原 App 的 RouterActivity / SchemeRouterActivity）。
 * 支持：leo://leo/home?pageName=xxx、leo://leo/camera、leo://leo/aiChat?question=、
 * leo://leo/wrongBook、leo://leo/settings、leo://leo/login、leo://leo/exercise/math
 */
public class RouterActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        route(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        route(intent);
    }

    private void route(Intent intent) {
        // 上次崩溃则先展示异常栈
        java.io.File cf = new java.io.File(getFilesDir(), App.CRASH_FILE);
        if (cf.exists() && intent != null && Intent.ACTION_MAIN.equals(intent.getAction())) {
            startActivity(new Intent(this, CrashReportActivity.class));
            finish();
            return;
        }
        String action = intent != null ? intent.getAction() : null;
        Uri uri = intent != null ? intent.getData() : null;

        if (Intent.ACTION_VIEW.equals(action) && uri != null && "leo".equals(uri.getScheme())) {
            dispatch(uri);
            return;
        }

        // 首次启动：隐私协议
        if (!prefs.getBoolean("privacy", false)) {
            startActivity(new Intent(this, PrivacyActivity.class));
            finish();
            return;
        }
        startActivity(new Intent(this, SplashActivity.class));
        finish();
    }

    private void dispatch(Uri uri) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        String page = uri.getQueryParameter("pageName");
        String question = uri.getQueryParameter("question");

        Intent i;
        if (path.startsWith("/camera")) {
            i = new Intent(this, CameraActivity.class);
        } else if (path.startsWith("/aiChat")) {
            i = new Intent(this, AIChatActivity.class);
            if (question != null) i.putExtra("question", question);
        } else if (path.startsWith("/wrongBook")) {
            i = new Intent(this, WrongBookActivity.class);
        } else if (path.startsWith("/settings")) {
            i = new Intent(this, SettingsActivity.class);
        } else if (path.startsWith("/login")) {
            i = new Intent(this, LoginActivity.class);
        } else if (path.contains("exercise")) {
            i = new Intent(this, PracticeActivity.class);
        } else {
            i = new Intent(this, HomeActivity.class);
            if (page != null) i.putExtra("page", page);
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        finish();
    }
}
