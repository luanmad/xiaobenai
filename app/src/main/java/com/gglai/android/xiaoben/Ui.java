package com.gglai.android.xiaoben;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 轻量 UI 工具：统一配色、圆角卡片、按钮、文本。 */
public class Ui {
    private static java.util.concurrent.ExecutorService IMG_POOL;

    private static String imgKey(String path) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] d = md.digest(path.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(path.hashCode());
        }
    }

    /** 网络配图的本地缓存文件 */
    private static java.io.File imgFile(Context c, String url) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "figcache");
        if (!dir.exists()) dir.mkdirs();
        return new java.io.File(dir, imgKey(url) + ".img");
    }

    private static Bitmap decodeFile(java.io.File f) {
        try {
            if (f == null || !f.exists() || f.length() == 0) return null;
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 题干配图统一入口：assets 路径同步解；http(s) 地址先读缓存，缓存没有再下载并落盘。
     * 只用于后台线程（PDF 导出），避免主线程网络。
     */
    public static Bitmap figureSync(Context c, String path) {
        if (path == null || path.length() == 0) return null;
        if (path.startsWith("http://") || path.startsWith("https://")) {
            Bitmap b = decodeFile(imgFile(c, path));
            if (b != null) return b;
            java.io.InputStream in = null;
            java.io.FileOutputStream out = null;
            java.io.File tmp = new java.io.File(imgFile(c, path).getAbsolutePath() + ".tmp");
            try {
                java.net.HttpURLConnection cn = (java.net.HttpURLConnection) new java.net.URL(path).openConnection();
                cn.setConnectTimeout(8000);
                cn.setReadTimeout(8000);
                in = cn.getInputStream();
                out = new java.io.FileOutputStream(tmp);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
                out.close(); out = null;
                in.close(); in = null;
                if (tmp.length() > 0) {
                    java.io.File dst = imgFile(c, path);
                    if (dst.exists()) dst.delete();
                    tmp.renameTo(dst);
                    return BitmapFactory.decodeFile(dst.getAbsolutePath());
                }
            } catch (Throwable t) {
                return null;
            } finally {
                try { if (in != null) in.close(); } catch (Exception ignored) {}
                try { if (out != null) out.close(); } catch (Exception ignored) {}
                if (tmp.exists()) tmp.delete();
            }
            return null;
        }
        return assetBitmap(c, path);
    }

    /** 答题页异步加载配图；assets 立即显示，网络地址下载到缓存后回填。 */
    public static void loadFigure(final Context c, final String path, final android.widget.ImageView iv) {
        if (path == null || path.length() == 0) return;
        if (!path.startsWith("http://") && !path.startsWith("https://")) {
            Bitmap b = assetBitmap(c, path);
            if (b != null) iv.setImageBitmap(b);
            return;
        }
        if (IMG_POOL == null) IMG_POOL = java.util.concurrent.Executors.newFixedThreadPool(2);
        IMG_POOL.execute(new Runnable() {
            @Override public void run() {
                final Bitmap b = figureSync(c, path);
                if (b == null) return;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                    @Override public void run() { iv.setImageBitmap(b); }
                });
            }
        });
    }

    /** 从 assets 读位图（题干配图），失败返回 null */
    public static Bitmap assetBitmap(Context c, String path) {
        if (path == null || path.length() == 0) return null;
        java.io.InputStream in = null;
        try {
            in = c.getAssets().open(path);
            Bitmap b = BitmapFactory.decodeStream(in);
            return b;
        } catch (Exception e) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) {}
        }
    }

    public static final int BG = 0xFFF5F6FA;
    public static final int CARD = 0xFFFFFFFF;
    public static final int PRI = 0xFF2F6BFF;
    public static final int PRI_DEEP = 0xFF1E4FD8;
    public static final int ACC = 0xFFFFC53D;
    public static final int TXT = 0xFF1B1D22;
    public static final int SUB = 0xFF8B909A;
    public static final int LINE = 0xFFEDEFF3;
    public static final int GREEN = 0xFF15B26B;
    public static final int RED = 0xFFF5533D;
    public static final int SOFT = 0xFFEFF3FF;

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static int sp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundStroke(Context c, int color, float radiusDp, int strokeColor) {
        GradientDrawable d = round(c, color, radiusDp);
        d.setStroke(dp(c, 1), strokeColor);
        return d;
    }

    public static GradientDrawable gradient(Context c, int[] colors, float radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static TextView text(Context c, String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    public static TextView tv(Context c, String s, float sizeSp, int color) {
        return text(c, s, sizeSp, color, false);
    }

    public static TextView strong(Context c, String s, float sizeSp, int color) {
        return text(c, s, sizeSp, color, true);
    }

    /** 圆角按钮 */
    public static TextView btn(Context c, String label, int bgColor, int fgColor, float heightDp, View.OnClickListener l) {
        TextView t = text(c, label, 16, fgColor, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(c, bgColor, heightDp / 2));
        t.setHeight(dp(c, heightDp));
        t.setClickable(true);
        t.setFocusable(true);
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    /** 白底卡片 */
    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(round(c, CARD, 16));
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static LinearLayout padded(Context c, float dpEach) {
        LinearLayout l = col(c);
        int p = dp(c, dpEach);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static void pad(View v, Context c, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static void margin(View v, Context c, float l, float t, float r, float b) {
        if (v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
            v.setLayoutParams(lp);
        }
    }

    public static View spacer(Context c, float hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, hDp)));
        return v;
    }

    public static View hspacer(Context c, float wDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, wDp), 1));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 0.7f)));
        return v;
    }

    /** 小标签：浅底深字 */
    public static TextView tag(Context c, String s, int color) {
        TextView t = text(c, s, 11, color, false);
        int ph = dp(c, 8), pv = dp(c, 3);
        t.setPadding(ph, pv, ph, pv);
        int soft = Color.argb(24, Color.red(color), Color.green(color), Color.blue(color));
        t.setBackground(round(c, soft, 8));
        return t;
    }

    /** 圆形图标按钮（emoji/文字居中） */
    public static TextView circle(Context c, String glyph, int sizeDp, int bgColor, int fgColor, float textSp) {
        TextView t = text(c, glyph, textSp, fgColor, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(c, bgColor, sizeDp / 2f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        t.setLayoutParams(lp);
        t.setClickable(true);
        return t;
    }

    /** 应用图标（蜂鸟）ImageView，替代原先用文字「猿」充当 logo 的做法 */
    public static android.widget.ImageView logo(Context c, int sizeDp) {
        android.widget.ImageView iv = new android.widget.ImageView(c);
        iv.setImageResource(R.mipmap.ic_launcher);
        iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return iv;
    }

    /** 进度条 */
    public static View progress(Context c, int percent, int color, float heightDp) {
        LinearLayout bar = row(c);
        bar.setBackground(round(c, 0xFFF0F2F7, heightDp / 2));
        final float hp = heightDp;
        View fill = new View(c);
        fill.setBackground(round(c, color, heightDp / 2));
        float p = Math.max(0.02f, Math.min(1f, percent / 100f));
        bar.addView(fill, new LinearLayout.LayoutParams(0, dp(c, hp), p));
        View rest = new View(c);
        bar.addView(rest, new LinearLayout.LayoutParams(0, dp(c, hp), 1f - p));
        return bar;
    }

    public static void addAll(LinearLayout parent, View... children) {
        for (View v : children) {
            if (v != null) parent.addView(v);
        }
    }
}
