package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 拍照提交 / 家长拍照批改（对应 HomeworkConfirmPictureActivity、HomeworkQuerySubmitSuccessActivity）。 */
public class HomeworkSubmitActivity extends BaseActivity {

    private final boolean[] shot = new boolean[3];
    private final TextView[] slots = new TextView[3];
    private LinearLayout rootBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        rootBox = root();
        buildForm();
    }

    private boolean isParent() {
        return "parent".equals(getIntent().getStringExtra("role"));
    }

    private void buildForm() {
        rootBox.removeAllViews();
        header(rootBox, isParent() ? "拍照批改" : "提交作业", null, null);

        LinearLayout box = Ui.col(this);
        Ui.pad(box, this, 14, 12, 14, 20);

        TextView tip = Ui.tv(this, isParent()
                ? "对准孩子的作业纸逐页拍摄，AI 会自动识别对错并生成批改报告。"
                : "按页码依次拍摄作业纸，尽量拍正、拍全，提交后老师可直接批改。", 12, Ui.SUB);
        tip.setLineSpacing(dp(5), 1f);
        box.addView(tip);
        box.addView(Ui.spacer(this, 14));

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView slot = Ui.tv(this, "第 " + (i + 1) + " 页 · 点击拍照", 13, Ui.SUB);
            slot.setGravity(Gravity.CENTER);
            slot.setBackground(Ui.roundStroke(this, Color.WHITE, 14, 0xFFE6E9F0));
            slot.setPadding(0, dp(30), 0, dp(30));
            slot.setClickable(true);
            slot.setOnClickListener(v -> take(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(10));
            box.addView(slot, lp);
            slots[i] = slot;
        }

        box.addView(Ui.spacer(this, 6));
        box.addView(Ui.tv(this, "提示：最多 3 页；提交后仍可在详情页撤回重交。", 11, 0xFFB4BAC5));

        rootBox.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 14, 10, 14, 12);
        bar.addView(Ui.btn(this, isParent() ? "开始批改" : "提交作业", Ui.PRI, Color.WHITE, 48, v -> submit()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        rootBox.addView(bar);
    }

    private void take(int idx) {
        shot[idx] = true;
        TextView s = slots[idx];
        s.setText("📄  第 " + (idx + 1) + " 页已拍好（点击重拍）");
        s.setTextColor(Ui.PRI);
        s.setBackground(Ui.roundStroke(this, 0xFFF4F8FF, 14, 0xFFC9D9FF));
        toast("已拍摄第 " + (idx + 1) + " 页");
    }

    private void submit() {
        int done = 0;
        for (boolean b : shot) if (b) done++;
        if (done == 0) {
            toast("请先至少拍摄一页");
            return;
        }
        final int pages = done;
        overlay("正在上传 " + pages + " 页…", () -> showSuccess(pages));
    }

    private void overlay(String text, final Runnable after) {
        final FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundColor(0xE6000000);

        LinearLayout inner = Ui.col(this);
        inner.setGravity(Gravity.CENTER);
        inner.setBackground(Ui.round(this, 0xFF1C2030, 18));
        Ui.pad(inner, this, 26, 24, 26, 24);
        TextView t = Ui.strong(this, text, 14, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        inner.addView(t);
        inner.addView(Ui.spacer(this, 8));
        inner.addView(Ui.tv(this, "AI 正在识别题目与作答", 11, 0xFFA9B0BF));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        holder.addView(inner, lp);

        ViewGroup content = (ViewGroup) getWindow().getDecorView().findViewById(android.R.id.content);
        content.addView(holder, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (holder.getParent() instanceof ViewGroup) ((ViewGroup) holder.getParent()).removeView(holder);
            after.run();
        }, 1600L);
    }

    private void showSuccess(int pages) {
        String id = getIntent().getStringExtra("id");
        if (id != null) prefs.edit().putBoolean("hw_sub_" + id, true).apply();

        rootBox.removeAllViews();
        header(rootBox, isParent() ? "批改完成" : "提交成功", null, null);

        LinearLayout box = Ui.col(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(box, this, 24, 50, 24, 20);

        TextView ok = Ui.strong(this, "✓", 40, Color.WHITE);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(Ui.round(this, Ui.GREEN, 34));
        box.addView(ok, new LinearLayout.LayoutParams(dp(68), dp(68)));

        box.addView(Ui.spacer(this, 18));
        box.addView(Ui.strong(this, isParent() ? "批改完成" : "作业已提交", 22, Ui.TXT));
        box.addView(Ui.spacer(this, 8));
        box.addView(Ui.tv(this, isParent()
                ? "已生成 " + pages + " 页批改报告，错题可一键加入错题本"
                : "共 " + pages + " 页，已推送给老师批改", 13, Ui.SUB));

        box.addView(Ui.spacer(this, 26));
        box.addView(Ui.btn(this, isParent() ? "查看批改报告" : "查看作业", Ui.PRI, Color.WHITE, 48,
                v -> {
                    go(HomeworkCheckResultActivity.class);
                    finish();
                }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        box.addView(Ui.spacer(this, 10));
        box.addView(Ui.btn(this, "完成", Color.WHITE, Ui.PRI, 46, v -> finish()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        rootBox.addView(box);
    }
}
