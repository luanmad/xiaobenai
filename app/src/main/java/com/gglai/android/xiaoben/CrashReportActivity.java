package com.gglai.android.xiaoben;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;

/** 上次崩溃详情页（下次启动时展示），支持一键复制异常栈。 */
public class CrashReportActivity extends BaseActivity {

    private String trace = "无记录";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        trace = getIntent().getStringExtra("trace");
        if (trace == null) trace = readFile();

        LinearLayout root = root();
        header(root, "上次运行出错", "清除记录", v -> {
            new File(getFilesDir(), App.CRASH_FILE).delete();
            toast("已清除记录");
            go(HomeActivity.class);
            finish();
        });

        LinearLayout tip = Ui.row(this);
        tip.setBackgroundColor(0xFFFFF4E5);
        Ui.pad(tip, this, 14, 10, 14, 10);
        tip.addView(Ui.tv(this, "把下面这段完整复制发我，我就能定位到具体哪一行。", 12, 0xFF8A6D2E),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(tip);

        ScrollView sv = scroll(root);
        TextView tv = Ui.text(this, trace, 11, 0xFF33383F, false);
        tv.setTextIsSelectable(true);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setLineSpacing(dp(3), 1f);
        Ui.pad(tv, this, 14, 12, 14, 12);
        tv.setBackgroundColor(Color.WHITE);
        sv.addView(tv);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        bar.addView(Ui.btn(this, "复制全部", Ui.PRI, Color.WHITE, 46, v -> {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("crash", trace));
                toast("已复制，粘贴到聊天里发我");
            } catch (Throwable t) {
                toast("复制失败，请截图");
            }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        root.addView(bar);
    }

    private String readFile() {
        try {
            File f = new File(getFilesDir(), App.CRASH_FILE);
            if (!f.exists()) return "没有崩溃记录";
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            in.read(buf);
            in.close();
            return new String(buf, "UTF-8");
        } catch (Throwable t) {
            return "读取失败：" + t;
        }
    }
}
