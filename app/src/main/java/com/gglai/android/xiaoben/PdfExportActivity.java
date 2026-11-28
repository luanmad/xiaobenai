package com.gglai.android.xiaoben;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 错题 PDF 导出：可选多个学科、多个章节/考点，生成只包含所选内容的 PDF。 */
public class PdfExportActivity extends BaseActivity {

    private LinearLayout subjectRow, scopeBox, resultBox;
    private TextView countTv, orderChip;
    private File pdf;
    private ScrollView scroll;

    private final Set<String> selSubjects = new LinkedHashSet<String>();
    private final Set<String> selKids = new LinkedHashSet<String>();
    private boolean sortDesc = true;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(true);
        LinearLayout root = root();
        header(root, "导出错题本 PDF", null, null);

        LinearLayout box = Ui.col(this);
        Ui.pad(box, this, 14, 14, 14, 20);

        // 1. 选学科
        box.addView(Ui.strong(this, "1. 选学科（可多选）", 15, Ui.TXT));
        box.addView(Ui.spacer(this, 8));
        subjectRow = Ui.col(this);
        box.addView(subjectRow);

        // 2. 选章节/考点
        box.addView(Ui.spacer(this, 16));
        LinearLayout t2 = Ui.row(this);
        t2.setGravity(Gravity.CENTER_VERTICAL);
        t2.addView(Ui.strong(this, "2. 选章节 / 考点（可多选）", 15, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView allBtn = Ui.tv(this, "全选", 12, Ui.PRI);
        allBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        allBtn.setOnClickListener(v -> {
            selKids.clear();
            for (String k : scopeKeys()) selKids.add(k);
            renderScope();
        });
        TextView noneBtn = Ui.tv(this, "全不选", 12, Ui.SUB);
        noneBtn.setPadding(dp(10), dp(6), dp(4), dp(6));
        noneBtn.setOnClickListener(v -> {
            selKids.clear();
            renderScope();
        });
        t2.addView(allBtn);
        t2.addView(noneBtn);
        box.addView(t2);
        box.addView(Ui.spacer(this, 4));
        box.addView(Ui.tv(this, "章节测试按「章」聚合，练习错题按「考点」聚合", 11, Ui.SUB));
        box.addView(Ui.spacer(this, 10));
        scopeBox = Ui.col(this);
        box.addView(scopeBox);

        // 3. 排序 + 数量
        box.addView(Ui.spacer(this, 14));
        LinearLayout t3 = Ui.row(this);
        t3.setGravity(Gravity.CENTER_VERTICAL);
        orderChip = Ui.tv(this, "", 12, Ui.PRI);
        orderChip.setPadding(dp(12), dp(7), dp(12), dp(7));
        orderChip.setOnClickListener(v -> {
            sortDesc = !sortDesc;
            paintOrder();
            renderScope();
        });
        t3.addView(orderChip);
        t3.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        countTv = Ui.tv(this, "", 12, Ui.SUB);
        t3.addView(countTv);
        box.addView(t3);

        box.addView(Ui.spacer(this, 18));
        resultBox = Ui.col(this);
        box.addView(resultBox);

        // 列表可能很长：内容放进可滚动的 ScrollView，生成按钮固定在底部，永远点得到
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        this.scroll = sv;

        LinearLayout footer = Ui.col(this);
        footer.setBackgroundColor(Color.WHITE);
        Ui.pad(footer, this, 14, 10, 14, 12);
        footer.addView(Ui.btn(this, "生成 PDF", Ui.PRI, Color.WHITE, 50, v -> generate()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        footer.addView(Ui.spacer(this, 6));
        footer.addView(Ui.tv(this, "本地生成、不上传；PDF 含题目、选项、正确答案、解析与收录时间。", 11, 0xFFB4BAC5));
        root.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        sortDesc = WrongBook.sortDesc(this);
        for (String s : subjectsWithWrong()) selSubjects.add(s);
        paintOrder();
        renderSubjects();
        selKids.clear();
        for (String k : scopeKeys()) selKids.add(k);
        renderScope();
    }

    private List<String> subjectsWithWrong() {
        List<String> r = new ArrayList<String>();
        for (WrongBook.E e : WrongBook.all(this)) {
            String s = subjectOf(e);
            if (!r.contains(s)) r.add(s);
        }
        return r;
    }

    private String subjectOf(WrongBook.E e) {
        if (e.subject != null && e.subject.length() > 0) return e.subject;
        if (WrongBook.isChapter(e)) {
            String s = ChapterBank.subjectOf(e.kid.substring(1));
            if (s.length() > 0) return s;
        }
        Knowledge k = Knowledge.byId(e.kid);
        return k == null ? "综合" : k.subject;
    }

    /** 当前所选学科下，可选范围（按 kid 聚合，标题用章名/考点名） */
    private Map<String, String> scopeMap() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (WrongBook.E e : WrongBook.sorted(this, sortDesc)) {
            if (!selSubjects.contains(subjectOf(e))) continue;
            String key = e.kid == null ? "" : e.kid;
            if (key.length() == 0) key = "unknown";
            if (!m.containsKey(key)) {
                String title = e.knowledge == null || e.knowledge.length() == 0 ? "未归类" : e.knowledge;
                m.put(key, (WrongBook.isChapter(e) ? "【章测试】" : "") + title);
            }
        }
        return m;
    }

    private Set<String> scopeKeys() {
        return scopeMap().keySet();
    }

    private void paintOrder() {
        orderChip.setText(sortDesc ? "时间 ↓ 最新在前" : "时间 ↑ 最早在前");
        orderChip.setBackground(Ui.roundStroke(this, 0xFFF6F8FF, 12, 0xFFD9E2FF));
    }

    private void renderSubjects() {
        subjectRow.removeAllViews();
        List<String> subs = subjectsWithWrong();
        LinearLayout line = Ui.row(this);
        int col = 0;
        for (final String s : subs) {
            boolean on = selSubjects.contains(s);
            TextView chip = Ui.tv(this, s, 13, on ? Color.WHITE : 0xFF4A4F59);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(8), dp(16), dp(8));
            chip.setClickable(true);
            chip.setBackground(on ? Ui.round(this, Ui.PRI, 16) : Ui.roundStroke(this, Color.WHITE, 16, 0xFFE6E9F0));
            chip.setOnClickListener(v -> {
                if (selSubjects.contains(s)) selSubjects.remove(s);
                else selSubjects.add(s);
                renderSubjects();
                selKids.clear();
                for (String k : scopeKeys()) selKids.add(k);
                renderScope();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            if (col == 5) {
                subjectRow.addView(line);
                line = Ui.row(this);
                line.setPadding(0, dp(8), 0, 0);
                col = 0;
            }
            line.addView(chip, lp);
            col++;
        }
        if (subs.isEmpty()) {
            subjectRow.addView(Ui.tv(this, "错题本还是空的", 12, Ui.SUB));
        } else {
            subjectRow.addView(line);
        }
    }

    private void renderScope() {
        if (scopeBox == null) return;
        scopeBox.removeAllViews();
        Map<String, String> m = scopeMap();
        if (m.isEmpty()) {
            scopeBox.addView(Ui.tv(this, "先在错题本里选学科，或去练几道题", 12, Ui.SUB));
        }
        for (Map.Entry<String, String> en : m.entrySet()) {
            final String key = en.getKey();
            boolean on = selKids.contains(key);
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            Ui.pad(row, this, 6, 6, 6, 6);
            TextView box = Ui.tv(this, on ? "☑" : "☐", 16, on ? Ui.PRI : 0xFFB4BAC5);
            row.addView(box);
            row.addView(Ui.hspacer(this, 8));
            row.addView(Ui.tv(this, en.getValue(), 13, on ? Ui.TXT : Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.tv(this, countFor(key) + " 道", 11, Ui.SUB));
            row.setOnClickListener(v -> {
                if (selKids.contains(key)) selKids.remove(key);
                else selKids.add(key);
                renderScope();
            });
            scopeBox.addView(row);
            scopeBox.addView(Ui.divider(this));
        }
        updateCount();
    }

    private int countFor(String kidKey) {
        int n = 0;
        for (WrongBook.E e : WrongBook.all(this)) {
            String k = e.kid == null || e.kid.length() == 0 ? "unknown" : e.kid;
            if (k.equals(kidKey) && selSubjects.contains(subjectOf(e))) n++;
        }
        return n;
    }

    private void updateCount() {
        int n = selected().size();
        countTv.setText("已选 " + n + " 道 / 共 " + WrongBook.all(this).size() + " 道");
    }

    private List<WrongBook.E> selected() {
        List<WrongBook.E> r = new ArrayList<WrongBook.E>();
        for (WrongBook.E e : WrongBook.sorted(this, sortDesc)) {
            if (!selSubjects.contains(subjectOf(e))) continue;
            String k = e.kid == null || e.kid.length() == 0 ? "unknown" : e.kid;
            if (!selKids.contains(k)) continue;
            r.add(e);
        }
        return r;
    }

    private void generate() {
        resultBox.removeAllViews();
        final List<WrongBook.E> items = selected();
        if (items.isEmpty()) {
            toast("先勾选要导出的学科和章节");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String s : selSubjects) {
            if (sb.length() > 0) sb.append("、");
            sb.append(s);
        }
        final String subtitle = sb.toString();
        TextView loading = Ui.tv(this, "正在生成…", 12, Ui.SUB);
        loading.setGravity(Gravity.CENTER);
        resultBox.addView(loading);

        new Thread(() -> {
            File f = null;
            Exception err = null;
            try {
                f = PdfExport.export(this, items, subtitle);
            } catch (Throwable t) {
                err = new Exception(t);
            }
            final File ff = f;
            final Exception fe = err;
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                resultBox.removeAllViews();
                if (ff == null) {
                    resultBox.addView(Ui.tv(this, "生成失败：" + (fe == null ? "未知错误" : fe.getMessage()), 12, Ui.RED));
                    return;
                }
                pdf = ff;
                showResult(ff, items.size());
            }, 400L);
        }).start();
    }

    private void showResult(File f, int n) {
        LinearLayout card = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.addView(Ui.text(this, "✅", 16, Ui.GREEN, false));
        h.addView(Ui.hspacer(this, 8));
        h.addView(Ui.strong(this, "已生成 " + n + " 道题", 14, Ui.TXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(Ui.tv(this, (f.length() / 1024) + " KB", 11, Ui.SUB));
        card.addView(h);
        card.addView(Ui.spacer(this, 8));
        TextView name = Ui.tv(this, f.getName(), 11, 0xFF5A606B);
        name.setTextIsSelectable(true);
        card.addView(name);
        card.addView(Ui.spacer(this, 12));
        LinearLayout acts = Ui.row(this);
        acts.addView(Ui.btn(this, "打开预览", Ui.PRI, Color.WHITE, 44, v -> open()),
                new LinearLayout.LayoutParams(0, dp(44), 1f));
        acts.addView(Ui.hspacer(this, 10));
        acts.addView(Ui.btn(this, "分享 / 发送", Color.WHITE, Ui.PRI, 44, v -> share()),
                new LinearLayout.LayoutParams(0, dp(44), 1f));
        card.addView(acts);
        resultBox.addView(card);
        if (scroll != null) scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));   // 生成后滚到结果卡
    }

    private void open() {
        if (pdf == null) return;
        Uri uri = ExportProvider.uriFor(this, pdf);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/pdf");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            toast("未安装 PDF 阅读器，改用分享方式");
            share();
        } catch (Throwable t) {
            toast("打开失败：" + t.getClass().getSimpleName());
        }
    }

    private void share() {
        if (pdf == null) return;
        Uri uri = ExportProvider.uriFor(this, pdf);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("application/pdf");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, "分享错题本 PDF"));
        } catch (Throwable t) {
            toast("分享失败：" + t.getClass().getSimpleName());
        }
    }
}
