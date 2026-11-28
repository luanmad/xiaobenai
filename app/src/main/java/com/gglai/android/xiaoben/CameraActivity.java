package com.gglai.android.xiaoben;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;

/** 拍照搜题（对应 LeoCameraAggregationActivity / CheckScanActivity 的取景壳）。 */
public class CameraActivity extends BaseActivity implements SurfaceHolder.Callback {

    private SurfaceView surface;
    private FrameLayout previewBox;
    private Camera camera;
    private boolean flashOn = false, analyzing = false;
    private static final int REQ_PICK = 1001;
    private FrameLayout overlay;
    private String mode = "搜题";
    /** 拍照检查（整页作业批改）模式：由首页「拍照检查」带 check=1 进来 */
    private boolean checkMode = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lightStatusBar(false);
        keepScreenOn(true);
        checkMode = "1".equals(getIntent().getStringExtra("check"));
        if (checkMode) mode = "作业检查";

        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 顶部
        LinearLayout top = Ui.row(this);
        Ui.pad(top, this, 12, 10, 12, 6);
        TextView close = Ui.text(this, "✕", 20, Color.WHITE, false);
        close.setPadding(dp(8), dp(8), dp(8), dp(8));
        close.setOnClickListener(v -> finish());
        top.addView(close);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView flash = Ui.text(this, "⚡", 18, Color.WHITE, false);
        flash.setPadding(dp(10), dp(8), dp(10), dp(8));
        flash.setOnClickListener(v -> {
            flashOn = !flashOn;
            flash.setAlpha(flashOn ? 1f : 0.45f);
            try {
                if (camera != null) {
                    Camera.Parameters p = camera.getParameters();
                    p.setFlashMode(flashOn ? Camera.Parameters.FLASH_MODE_TORCH : Camera.Parameters.FLASH_MODE_OFF);
                    camera.setParameters(p);
                }
            } catch (Throwable ignored) {}
        });
        top.addView(flash);
        TextView album = Ui.text(this, "🖼", 18, 0xFF444444, false);
        album.setGravity(Gravity.CENTER);
        album.setBackground(Ui.round(this, 0x33FFFFFF, 10));
        album.setPadding(dp(10), dp(6), dp(10), dp(6));
        album.setOnClickListener(v -> {
            try {
                android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                startActivityForResult(android.content.Intent.createChooser(i, "选择题目图片"), REQ_PICK);
            } catch (Throwable t) {
                toast("打不开相册：" + t.getMessage());
            }
        });
        top.addView(album);
        root.addView(top);

        // 取景
        previewBox = new FrameLayout(this);
        surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        previewBox.addView(surface, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        previewBox.addView(new ScannerOverlay(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView hint = Ui.tv(this, checkMode ? "拍整页已做完的作业，AI 会逐题判对错" : "把题目放进框内，尽量拍正、拍全", 12, 0xCCFFFFFF);
        hint.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(26);
        previewBox.addView(hint, hlp);

        root.addView(previewBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 底部
        LinearLayout bottom = Ui.col(this);
        Ui.pad(bottom, this, 16, 12, 16, 22);

        LinearLayout modes = Ui.row(this);
        modes.setGravity(Gravity.CENTER);
        String[] ms = checkMode ? new String[]{"作业检查", "口算批改"} : new String[]{"搜题", "口算", "听写", "翻译"};
        final TextView[] modeViews = new TextView[ms.length];
        for (int i = 0; i < ms.length; i++) {
            final String m = ms[i];
            TextView t = Ui.text(this, m, 13, Color.WHITE, false);
            t.setPadding(dp(14), dp(6), dp(14), dp(6));
            t.setOnClickListener(v -> {
                mode = m;
                for (TextView tv : modeViews) {
                    tv.setTextColor(Color.WHITE);
                    tv.setAlpha(0.55f);
                    tv.setTypeface(android.graphics.Typeface.DEFAULT);
                }
                t.setAlpha(1f);
                t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                toast("已切换：" + m);
            });
            t.setAlpha(i == 0 ? 1f : 0.55f);
            if (i == 0) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            modeViews[i] = t;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(10), 0, dp(10), 0);
            modes.addView(t, lp);
        }
        bottom.addView(modes);
        bottom.addView(Ui.spacer(this, 18));

        LinearLayout ctrl = Ui.row(this);
        ctrl.setGravity(Gravity.CENTER);
        TextView tipBtn = Ui.tv(this, "输入题目", 13, 0xCCFFFFFF);
        tipBtn.setOnClickListener(v -> go(AIChatActivity.class));
        ctrl.addView(tipBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView shutter = Ui.text(this, "◉", 34, Color.WHITE, false);
        shutter.setGravity(Gravity.CENTER);
        shutter.setBackground(Ui.roundStroke(this, 0x00000000, 36, 0xCCFFFFFF));
        shutter.setOnClickListener(v -> shoot());
        ctrl.addView(shutter, new LinearLayout.LayoutParams(dp(72), dp(72)));

        TextView spacer2 = Ui.tv(this, "  ", 13, Color.TRANSPARENT);
        ctrl.addView(spacer2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bottom.addView(ctrl);

        root.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 11);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) openCamera();
        else toast("未授权相机，将使用模拟取景");
    }

    @Override
    protected void onResume() {
        super.onResume();
        openCamera();
    }

    @Override
    protected void onPause() {
        super.onPause();
        releaseCamera();
    }

    private void openCamera() {
        try {
            if (camera == null) {
                camera = Camera.open();
                Camera.Parameters p = camera.getParameters();
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
                camera.setParameters(p);
                camera.setDisplayOrientation(90);
            }
            if (surface != null && surface.getHolder().getSurface() != null
                    && surface.getHolder().getSurface().isValid()) {
                camera.setPreviewDisplay(surface.getHolder());
                camera.startPreview();
            }
        } catch (Throwable t) {
            try { if (camera != null) camera.release(); } catch (Throwable ignored) {}
            camera = null;
        }
    }

    private void releaseCamera() {
        try {
            if (camera != null) {
                camera.stopPreview();
                camera.release();
            }
        } catch (Throwable ignored) {}
        camera = null;
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        openCamera();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int f, int w, int h) {
        if (camera != null) {
            try {
                camera.stopPreview();
                camera.setPreviewDisplay(holder);
                camera.startPreview();
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        releaseCamera();
    }

    private void shoot() {
        if (analyzing) return;
        try {
            if (camera != null) {
                camera.autoFocus((success, cam) -> {
                    try {
                        cam.takePicture(null, null, (data, c) -> {
                            String path = null;
                            try {
                                File f = new File(getCacheDir(), "shot.jpg");
                                FileOutputStream fo = new FileOutputStream(f);
                                fo.write(data);
                                fo.close();
                                path = f.getAbsolutePath();
                            } catch (Throwable ignored) {}
                            final String p = path;
                            runOnUiThread(() -> analyze(p));
                        });
                    } catch (Throwable t) {
                        runOnUiThread(() -> analyze(null));
                    }
                });
                return;
            }
        } catch (Throwable ignored) {}
        analyze(null);
    }

    @Override
    protected void onActivityResult(int req, int res, android.content.Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            java.io.InputStream in = getContentResolver().openInputStream(data.getData());
            java.io.File f = new java.io.File(getFilesDir(), "pick_" + System.currentTimeMillis() + ".jpg");
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
            analyze(f.getAbsolutePath());
        } catch (Throwable t) {
            toast("图片读取失败：" + t.getMessage());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    private void jump(String text, String err, String path) {
        if (isFinishing()) return;
        android.content.Intent i = new android.content.Intent(this, ScanResultActivity.class);
        if (path != null) i.putExtra("photo", path);
        i.putExtra("mode", mode);
        if (text != null) i.putExtra("ocr", text);
        if (err != null) i.putExtra("ocrError", err);
        startActivity(i);
        analyzing = false;
        try {
            if (overlay != null && overlay.getParent() != null) previewBox.removeView(overlay);
        } catch (Throwable ignored) {
        }
        finish();
    }

    private void analyze(final String path) {
        if (analyzing) return;
        analyzing = true;
        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xD9000000);

        LinearLayout box = Ui.col(this);
        box.setGravity(Gravity.CENTER);
        TextView ring = Ui.text(this, "◎", 30, 0xFF5C8DFF, false);
        ring.setGravity(Gravity.CENTER);
        box.addView(ring);
        box.addView(Ui.spacer(this, 12));
        TextView t = Ui.strong(this, checkMode ? "正在批改作业…" : "正在识别题目…", 15, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        box.addView(Ui.spacer(this, 6));
        TextView s = Ui.tv(this, checkMode ? "AI 正在逐题找答案、判对错" : "AI 正在分析题干与知识点", 12, 0xFFB4BAC5);
        s.setGravity(Gravity.CENTER);
        box.addView(s);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        overlay.addView(box, lp);
        previewBox.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();


        if (path == null) {
            jump(null, "没有拿到照片：相机权限被拒或拍摄失败", null);
            return;
        }
        final TextView st = s;
        if (checkMode) {
            st.setText("正在上传作业照片…");
            VisionCheck.run(this, path, new VisionCheck.Cb() {
                @Override
                public void onResult(VisionCheck.Result r, String err, long cost) {
                    VisionCheck.pending = r;
                    if (isFinishing()) return;
                    android.content.Intent i = new android.content.Intent(CameraActivity.this, CheckResultActivity.class);
                    i.putExtra("photo", path);
                    i.putExtra("mode", mode);
                    if (err != null) i.putExtra("error", err + "（耗时 " + cost + "ms）");
                    startActivity(i);
                    analyzing = false;
                    finish();
                }

                @Override
                public void onStage(String stage) {
                    if (st != null) st.setText(stage);
                }
            });
            return;
        }
        st.setText("云端识别中…");
        OcrClient.run(this, path, new OcrClient.Cb() {
            @Override
            public void onResult(String text, String err, long cost) {
                jump(text, err == null ? null : (err + "（耗时 " + cost + "ms）"), path);
            }

            @Override
            public void onStage(String stage) {
                if (st != null) st.setText(stage);
            }
        });
    }

    /** 取景框：圆角边框 + 四角高亮 + 扫描线 */
    static class ScannerOverlay extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float offset = 0f;
        private final android.animation.ValueAnimator anim;

        ScannerOverlay(android.content.Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(2200);
            anim.setRepeatCount(-1);
            anim.addUpdateListener(a -> {
                offset = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float left = w * 0.09f, right = w * 0.91f;
            float top = h * 0.16f, bottom = h * 0.16f + (right - left) * 1.05f;
            float r = 26f;

            p.setStrokeWidth(2.5f);
            p.setColor(0x33FFFFFF);
            canvas.drawRoundRect(left, top, right, bottom, r, r, p);

            // 四角
            p.setStrokeWidth(7f);
            p.setColor(0xFF5C8DFF);
            float len = (right - left) * 0.11f;
            // 左上
            canvas.drawLine(left, top + len, left, top + r, p);
            canvas.drawLine(left, top, left + len, top, p);
            // 右上
            canvas.drawLine(right - len, top, right, top, p);
            canvas.drawLine(right, top, right, top + len, p);
            // 左下
            canvas.drawLine(left, bottom - len, left, bottom, p);
            canvas.drawLine(left, bottom, left + len, bottom, p);
            // 右下
            canvas.drawLine(right - len, bottom, right, bottom, p);
            canvas.drawLine(right, bottom - len, right, bottom, p);

            // 扫描线
            p.setStrokeWidth(2f);
            p.setColor(0x665C8DFF);
            float y = top + (bottom - top) * offset;
            canvas.drawLine(left + 8, y, right - 8, y, p);
        }
    }
}
