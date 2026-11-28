package com.gglai.android.xiaoben;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** AI 答疑会话（对应 /bh5/leo-web-ai-chat/ai-chat.html 的 H5 容器壳）。 */
public class AIChatActivity extends BaseActivity {

    private LinearLayout messages;
    private ScrollView sv;
    private EditText input;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "小笨AI", "新对话", v -> {
            messages.removeAllViews();
            welcome();
        });

        sv = scroll(root);
        sv.setBackgroundColor(Ui.BG);
        messages = Ui.col(this);
        Ui.pad(messages, this, 14, 12, 14, 16);
        sv.addView(messages);
        welcome();

        // 输入区
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Color.WHITE);
        Ui.pad(bar, this, 12, 8, 12, 10);

        LinearLayout box = Ui.row(this);
        box.setBackground(Ui.round(this, 0xFFF3F5F9, 20));
        box.setPadding(dp(14), dp(8), dp(6), dp(8));
        input = new EditText(this);
        input.setHint("输入题目或问题…");
        input.setTextSize(14);
        input.setHintTextColor(0xFFB4BAC5);
        input.setTextColor(Ui.TXT);
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(3);
        box.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView send = Ui.strong(this, "发送", 14, Color.WHITE);
        send.setGravity(Gravity.CENTER);
        send.setBackground(Ui.round(this, Ui.PRI, 16));
        send.setPadding(dp(14), dp(8), dp(14), dp(8));
        send.setOnClickListener(v -> submit());
        box.addView(send);
        bar.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String q = getIntent().getStringExtra("question");
        if (q != null && q.length() > 0) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> send(q), 250L);
        }
    }

    private void welcome() {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.round(this, Color.WHITE, 16));
        Ui.pad(card, this, 14, 14, 14, 14);
        card.addView(Ui.strong(this, "嗨，我是小笨AI 👋", 15, Ui.TXT));
        card.addView(Ui.spacer(this, 8));
        card.addView(Ui.tv(this, "拍照或输入题目，我会一步步讲清思路；也可以让我出几道同类变式题练手。", 13, 0xFF4A4F59));
        card.addView(Ui.spacer(this, 12));
        LinearLayout chips = Ui.row(this);
        String[] cs = {"韦达定理怎么用？", "二次函数对称轴", "现在完成时"};
        for (String s : cs) {
            TextView chip = Ui.tv(this, s, 11, Ui.PRI);
            chip.setBackground(Ui.round(this, Ui.SOFT, 12));
            chip.setPadding(dp(10), dp(6), dp(10), dp(6));
            chip.setClickable(true);
            chip.setOnClickListener(v -> send(s));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            chips.addView(chip, lp);
        }
        card.addView(chips);
        messages.addView(card);
        messages.addView(Ui.spacer(this, 12));
    }

    private void submit() {
        String t = input.getText().toString().trim();
        if (t.isEmpty()) return;
        input.setText("");
        send(t);
    }

    private void send(final String text) {
        addBubble(text, true);
        addTyping();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (isFinishing()) return;
            removeTyping();
            addBubble(Data.aiReply(text), false);
        }, 1100L);
    }

    private void addTyping() {
        LinearLayout row = Ui.row(this);
        row.setTag("typing");
        TextView dot = Ui.tv(this, "正在思考…", 12, Ui.SUB);
        dot.setBackground(Ui.round(this, Color.WHITE, 14));
        dot.setPadding(dp(12), dp(8), dp(12), dp(8));
        row.addView(dot);
        messages.addView(row);
        messages.addView(Ui.spacer(this, 10));
        scrollBottom();
    }

    private void removeTyping() {
        for (int i = messages.getChildCount() - 1; i >= 0; i--) {
            View v = messages.getChildAt(i);
            if ("typing".equals(v.getTag())) messages.removeViewAt(i);
        }
    }

    private void addBubble(String text, boolean user) {
        LinearLayout row = Ui.row(this);
        row.setGravity(user ? Gravity.RIGHT : Gravity.LEFT);

        if (!user) {
            android.widget.ImageView avatar = Ui.logo(this, 34);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(28), dp(28));
            alp.setMargins(0, 0, dp(8), 0);
            row.addView(avatar, alp);
        }

        TextView bubble = Ui.tv(this, text, 14, user ? Color.WHITE : Ui.TXT);
        bubble.setLineSpacing(dp(5), 1f);
        bubble.setPadding(dp(13), dp(10), dp(13), dp(10));
        bubble.setBackground(Ui.round(this, user ? Ui.PRI : Color.WHITE, 14));
        bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.74f));
        row.addView(bubble);

        messages.addView(row);
        messages.addView(Ui.spacer(this, 10));
        scrollBottom();
    }

    private void scrollBottom() {
        sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
    }
}
