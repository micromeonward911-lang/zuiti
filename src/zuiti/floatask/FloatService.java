package zuiti.floatask;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.pm.ServiceInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;

public class FloatService extends Service {
    private static final String CHANNEL = "floatask";
    private WindowManager wm;
    private View ballView;
    private WindowManager.LayoutParams ballParams;
    private View panelView;
    private WindowManager.LayoutParams panelParams;
    private EditText questionEdit;
    private TextView resultView;
    private ImageView previewView;
    private String lastImageBase64;
    private String lastAnswer = "";
    private String selectedAnswer = "";
    private java.util.List<String> candidates = new java.util.ArrayList<>();
    private int selectedCandidate = 0;
    private View chipView;
    private WindowManager.LayoutParams chipParams;
    private LinearLayout candidateBox;
    private View backdropView;
    private Bitmap lastImageBitmap;
    private long lastPickedId = -1;
    private android.database.ContentObserver screenshotObserver;
    private LinearLayout toneSceneRow, toneDirRow, toneStyleRow;
    private LinearLayout toneBox;
    private ScrollView toneScroll;
    private TextView toneSummary, toneArrow;
    private TextView statusView;
    private TextView aiNoteView;
    private String lastAnalysis = "";
    private ScrollView candidateSv;
    private int candSvFixedH;
    private java.util.LinkedHashMap<String, java.util.List<String>> toneMatrix;
    private String toneMatrixKey = "";
    private String toneMatrixStyle = "";
    private boolean matrixLoading;
    private TextView fireLabelView, fireTicksView;
    private SeekBar fireSeekBar;
    private TextView escButton;
    private int panelWidthPx = 0;

    private static int captureResultCode = -1;
    private static Intent captureData;
    private static Runnable pendingCapture;
    private static MediaProjection savedMp;
    private static ImageReader savedReader;
    private static VirtualDisplay savedVd;
    private boolean pendingReopen;
    private boolean pendingRestoreBall;

    public static void setCaptureResult(int code, Intent data) {
        captureResultCode = code;
        captureData = data;
        if (pendingCapture != null) {
            Runnable r = pendingCapture;
            pendingCapture = null;
            new Handler(Looper.getMainLooper()).postDelayed(r, 150);
        }
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private final android.os.Handler a11yWatchdog = new android.os.Handler(Looper.getMainLooper());
    private final Runnable a11yCheck = new Runnable() {
        @Override public void run() {
            ensureAccessibilityEnabled();
            a11yWatchdog.postDelayed(this, 5000);
        }
    };

    private void ensureAccessibilityEnabled() {
        try {
            String current = android.provider.Settings.Secure.getString(
                    getContentResolver(), "enabled_accessibility_services");
            String want = getPackageName() + "/.FloatAccessibilityService";
            if (current == null || !current.contains("FloatAccessibilityService")) {
                android.provider.Settings.Secure.putString(
                        getContentResolver(), "enabled_accessibility_services", want);
                android.provider.Settings.Secure.putInt(
                        getContentResolver(), "accessibility_enabled", 1);
                android.util.Log.i("FloatAsk", "a11y re-asserted");
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, buildNotification());
        }
        screenshotObserver = new android.database.ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean selfChange) {
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    if (panelView != null) pickLatestScreenshot(true);
                }, 800);
            }
        };
        getContentResolver().registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, screenshotObserver);
        ensureAccessibilityEnabled();
        a11yWatchdog.postDelayed(a11yCheck, 5000);
        showBall();
    }

    @Override
    public void onDestroy() {
        a11yWatchdog.removeCallbacksAndMessages(null);
        if (screenshotObserver != null) {
            getContentResolver().unregisterContentObserver(screenshotObserver);
        }
        remove(panelView);
        remove(ballView);
        remove(chipView);
        super.onDestroy();
    }

    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "浮球问答", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        return b.setContentTitle("浮球问答运行中").setContentText("点浮球提问").setSmallIcon(android.R.drawable.ic_menu_info_details).build();
    }

    private boolean isLargeDisplay() {
        return getResources().getDisplayMetrics().widthPixels >= 2000;
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (ballView != null) {
            ballParams.x = getScreenWidth() - dp(64) - dp(12);
            ballParams.y = Math.min(ballParams.y, getResources().getDisplayMetrics().heightPixels - dp(64) - dp(12));
            try { wm.updateViewLayout(ballView, ballParams); } catch (Exception ignored) {}
        }
        if (panelView != null) {
            remove(panelView);
            showPanel();
        }
    }

    private void showBall() {
        android.widget.FrameLayout ballWrap = new android.widget.FrameLayout(this);
        android.graphics.drawable.GradientDrawable glass = new android.graphics.drawable.GradientDrawable();
        glass.setColor(Color.argb(110, 22, 26, 34));
        glass.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        glass.setStroke(dp(2), Color.rgb(255, 106, 0));
        ballWrap.setBackground(glass);
        ballWrap.setElevation(dp(6));
        View frost = new View(this);
        android.graphics.drawable.GradientDrawable highlight = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255)});
        highlight.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        frost.setBackground(highlight);
        frost.setClipToOutline(true);
        frost.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getWidth() / 2);
            }
        });
        ballWrap.addView(frost, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        android.widget.ImageView ballImg = new android.widget.ImageView(this);
        ballImg.setImageResource(R.drawable.zuiti_logo);
        ballImg.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        int pad = dp(7);
        ballImg.setPadding(pad, pad, pad, pad);
        ballImg.setClipToOutline(true);
        ballImg.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                int w = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
                int h = view.getHeight() - view.getPaddingTop() - view.getPaddingBottom();
                outline.setRoundRect(0, 0, w, h, w / 2);
            }
        });
        ballWrap.addView(ballImg, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        View ball = ballWrap;
        int size = dp(52);
        ballParams = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        ballParams.gravity = Gravity.TOP | Gravity.START;
        ballParams.x = getScreenWidth() - size - dp(12);
        ballParams.y = dp(200);
        ball.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY, downX, downY;
            private long downTime;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = ballParams.x; startY = ballParams.y;
                        downX = (int) e.getRawX(); downY = (int) e.getRawY();
                        downTime = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        ballParams.x = startX + (int) (e.getRawX() - downX);
                        ballParams.y = Math.max(0, startY + (int) (e.getRawY() - downY));
                        wm.updateViewLayout(ballView, ballParams);
                        return true;
                    }
                    case MotionEvent.ACTION_UP: {
                        boolean tap = Math.abs(e.getRawX() - downX) < dp(12)
                                && Math.abs(e.getRawY() - downY) < dp(12)
                                && System.currentTimeMillis() - downTime < 400;
                        if (tap) togglePanel();
                        return true;
                    }
                }
                return false;
            }
        });
        ballView = ball;
        wm.addView(ballView, ballParams);
    }

    private void togglePanel() {
        android.util.Log.i("FloatAsk", "togglePanel: panelView=" + (panelView != null));
        if (panelView != null) {
            remove(panelView);
            if (backdropView != null) {
                try { wm.removeView(backdropView); } catch (Exception ignored) {}
                backdropView = null;
            }
        } else {
            showPanel();
        }
    }

    private void showPanel() {
        if (panelView != null) {
            try { wm.removeView(panelView); } catch (Exception ignored) {}
            panelView = null;
        }
        if (backdropView != null) {
            try { wm.removeView(backdropView); } catch (Exception ignored) {}
            backdropView = null;
        }
        View backdrop = new View(this);
        backdrop.setBackgroundColor(Color.argb(40, 0, 0, 0));
        backdrop.setOnClickListener(v -> shrinkToChip());
        WindowManager.LayoutParams bdLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        backdropView = backdrop;
        wm.addView(backdropView, bdLp);
        if (ballView != null) {
            try { wm.removeView(ballView); wm.addView(ballView, ballParams); } catch (Exception ignored) {}
        }

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable panelBg = new android.graphics.drawable.GradientDrawable();
        panelBg.setColor(Theme.panelBg(this));
        float r = dp(20);
        panelBg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        panelBg.setStroke(dp(1), Theme.panelStroke(this));
        panel.setBackground(panelBg);
        panel.setPadding(dp(9), dp(9), dp(9), dp(9));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("嘴替");
        title.setTextColor(Theme.text(this));
        title.setTextSize(15);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView status = new TextView(this);
        status.setText("● 8080");
        status.setTextColor(Color.rgb(52, 211, 153));
        status.setTextSize(12);
        header.addView(status);
        Button closeBtn = new Button(this);
        closeBtn.setText("×");
        closeBtn.setTextColor(Theme.subText(this));
        closeBtn.setBackground(null);
        closeBtn.setOnClickListener(v -> {
            remove(panelView);
            if (backdropView != null) { try { wm.removeView(backdropView); } catch (Exception ignored) {} backdropView = null; }
        });
        header.addView(closeBtn);
        panel.addView(header);

        boolean wide = isLargeDisplay();

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        panel.addView(body, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        body.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT,
                wide ? 1 : 0));
        if (!wide) left.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 输入行：单行输入 + 截图/图库小按钮
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        questionEdit = new EditText(this);
        questionEdit.setHint("粘贴文字或输入问题…");
        questionEdit.setTextColor(Theme.text(this));
        questionEdit.setHintTextColor(Theme.hint(this));
        questionEdit.setTextSize(13);
        android.graphics.drawable.GradientDrawable inputBg = new android.graphics.drawable.GradientDrawable();
        inputBg.setColor(Theme.fieldBg(this));
        inputBg.setCornerRadius(dp(10));
        inputBg.setStroke(dp(1), Theme.fieldStroke(this));
        questionEdit.setBackground(inputBg);
        questionEdit.setPadding(dp(8), dp(5), dp(8), dp(5));
        questionEdit.setMinLines(1);
        questionEdit.setMaxLines(2);
        inputRow.addView(questionEdit, new LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView shotBtn = ghostChip(inputRow, "📷截图", v -> requestScreenshot());
        ((LinearLayout.LayoutParams) shotBtn.getLayoutParams()).leftMargin = dp(4);
        TextView galBtn = ghostChip(inputRow, "🖼图库", v -> requestLatestScreenshot());
        ((LinearLayout.LayoutParams) galBtn.getLayoutParams()).leftMargin = dp(3);
        left.addView(inputRow);

        statusView = new TextView(this);
        statusView.setTextSize(10);
        statusView.setTextColor(Theme.hint(this));
        statusView.setPadding(dp(2), dp(2), dp(2), 0);
        statusView.setVisibility(lastImageBase64 != null ? View.VISIBLE : View.GONE);
        left.addView(statusView);

        LinearLayout thumbRow = new LinearLayout(this);
        thumbRow.setOrientation(LinearLayout.HORIZONTAL);
        thumbRow.setGravity(Gravity.CENTER_VERTICAL);
        previewView = new ImageView(this);
        previewView.setVisibility(lastImageBase64 != null ? View.VISIBLE : View.GONE);
        previewView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        android.graphics.drawable.GradientDrawable pvBg = new android.graphics.drawable.GradientDrawable();
        pvBg.setColor(Color.rgb(38, 38, 46));
        pvBg.setCornerRadius(dp(10));
        previewView.setBackground(pvBg);
        previewView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
            }
        });
        previewView.setClipToOutline(true);
        LinearLayout.LayoutParams pvLp = new LinearLayout.LayoutParams(dp(64), dp(42));
        pvLp.topMargin = dp(4);
        previewView.setLayoutParams(pvLp);
        thumbRow.addView(previewView);
        if (lastImageBase64 != null) {
            TextView clr = ghostChip(thumbRow, "✕清除", v -> clearImage());
            ((LinearLayout.LayoutParams) clr.getLayoutParams()).leftMargin = dp(4);
        }
        left.addView(thumbRow);

        buildToneBlock(left);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        if (wide) {
            right.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) right.getLayoutParams();
            lp.leftMargin = dp(12);
        }
        body.addView(right);

        // 🤖 AI意图分析气泡（替我说之后显示：对方什么意思、这球怎么接）
        aiNoteView = new TextView(this);
        aiNoteView.setTextSize(10.5f);
        aiNoteView.setTextColor(Theme.subText(this));
        aiNoteView.setPadding(dp(9), dp(6), dp(9), dp(6));
        android.graphics.drawable.GradientDrawable anBg = new android.graphics.drawable.GradientDrawable();
        anBg.setColor(Theme.fieldBg(this));
        anBg.setCornerRadius(dp(10));
        aiNoteView.setBackground(anBg);
        lastAnalysis = getSharedPreferences(Config.PREFS, MODE_PRIVATE)
                .getString("last_analysis", "");
        if (lastAnalysis.isEmpty()) {
            aiNoteView.setVisibility(View.GONE);
        } else {
            aiNoteView.setText("🤖 " + lastAnalysis);
            aiNoteView.setVisibility(View.VISIBLE);
        }
        right.addView(aiNoteView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Theme.panelBg(this));
        LinearLayout svInner = new LinearLayout(this);
        svInner.setOrientation(LinearLayout.VERTICAL);
        candidateBox = new LinearLayout(this);
        candidateBox.setOrientation(LinearLayout.VERTICAL);
        svInner.addView(candidateBox);
        resultView = new TextView(this);
        resultView.setTextColor(Theme.text(this));
        resultView.setTextSize(12f);
        resultView.setPadding(dp(6), dp(6), dp(6), dp(6));
        if (lastAnswer.isEmpty()) {
            resultView.setText("候选会出在这里。粘贴文字或截个图，定好调，点替我说。");
            resultView.setTextColor(Theme.hint(this));
        } else {
            resultView.setText(lastAnswer);
        }
        svInner.addView(resultView);
        sv.addView(svInner);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, wide ? LinearLayout.LayoutParams.WRAP_CONTENT : dp(160));
        svLp.topMargin = dp(4);
        sv.setLayoutParams(svLp);
        right.addView(sv);
        candidateSv = sv;
        candSvFixedH = wide ? LinearLayout.LayoutParams.WRAP_CONTENT : dp(160);

        TextView goBtn = new TextView(this);
        goBtn.setText("🗣 替我说");
        goBtn.setTextColor(Color.WHITE);
        goBtn.setTextSize(13f);
        goBtn.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        goBtn.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable gbg = new android.graphics.drawable.GradientDrawable();
        gbg.setColor(Theme.primary());
        gbg.setCornerRadius(dp(100));
        goBtn.setBackground(gbg);
        goBtn.setPadding(dp(10), dp(8), dp(10), dp(8));
        goBtn.setOnClickListener(v -> send());
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        goLp.topMargin = dp(4);
        goBtn.setLayoutParams(goLp);
        right.addView(goBtn);

        int width = isLargeDisplay()
                ? Math.min(getScreenWidth() - dp(16), dp(720))
                : getScreenWidth() - dp(16);
        panelParams = new WindowManager.LayoutParams(
                width, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.BOTTOM | Gravity.START;
        panelParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        panelParams.x = Math.max(0, (getScreenWidth() - width) / 2);
        panelParams.y = dp(8);
        panelView = panel;
        wm.addView(panelView, panelParams);
        showCandidates();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (panelView == null) return;
            questionEdit.clearFocus();
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(panelView.getWindowToken(), 0);
        }, 120);
        new Handler(Looper.getMainLooper()).postDelayed(
                () -> pickLatestScreenshot(true), 300);
    }

    private Button addButton(LinearLayout parent, String text, View.OnClickListener l) {
        return addButton(parent, text, l, false);
    }

    // 紧凑幽灵小按钮（10.5sp、小内边距），替代老的大块 addButton
    private TextView ghostChip(LinearLayout parent, String text, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(10f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(7), dp(3), dp(7), dp(3));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Theme.fieldBg(this));
        bg.setStroke(dp(1), Theme.fieldStroke(this));
        bg.setCornerRadius(dp(100));
        b.setBackground(bg);
        b.setTextColor(Theme.accentText(this));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        b.setLayoutParams(lp);
        parent.addView(b);
        return b;
    }

    private Button addButton(LinearLayout parent, String text, View.OnClickListener l, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Theme.text(this));
        b.setTextSize(12);
        b.setAllCaps(false);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        if (primary) {
            bg.setColor(Color.rgb(255, 106, 0));
            bg.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT);
        } else {
            bg.setColor(Theme.fieldBg(this));
            bg.setStroke(dp(1), Theme.fieldStroke(this));
        }
        bg.setCornerRadius(dp(10));
        b.setBackground(bg);
        b.setPadding(dp(4), dp(7), dp(4), dp(7));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        lp.topMargin = dp(8);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        b.setLayoutParams(lp);
        parent.addView(b);
        return b;
    }

    private void showImagePreview(Bitmap bmp, String label) {
        android.util.Log.i("FloatAsk", "showImagePreview: pendingReopen=" + pendingReopen
                + " preview=" + (previewView != null));
        lastImageBitmap = bmp;
        lastImageBase64 = bitmapToBase64Jpeg(bmp);
        if (pendingReopen) {
            pendingReopen = false;
            showPanel();
        }
        if (pendingRestoreBall) {
            pendingRestoreBall = false;
            showBall();
        }
        if (previewView != null) {
            previewView.setImageBitmap(bmp);
            previewView.setVisibility(View.VISIBLE);
        }
        if (questionEdit != null && questionEdit.getText().toString().trim().isEmpty()) {
            questionEdit.setText("看懂这张图，生成合适的回复。");
        }
        if (statusView != null) {
            statusView.setText(label);
            statusView.setVisibility(View.VISIBLE);
        }
    }

    private void clearImage() {
        lastImageBitmap = null;
        lastImageBase64 = null;
        if (previewView != null) previewView.setVisibility(View.GONE);
        if (statusView != null) statusView.setVisibility(View.GONE);
        toast("已清除图片");
    }

    private void requestLatestScreenshot() {
        String perm = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
            pickLatestScreenshot();
        } else {
            startActivity(new Intent(this, PermissionActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            new Handler(Looper.getMainLooper()).postDelayed(this::pickLatestScreenshot, 900);
        }
    }

    private void pickLatestScreenshot() {
        pickLatestScreenshot(false);
    }

    private void pickLatestScreenshot(boolean auto) {
        try {
            String[] proj = {
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.DATA,
                    MediaStore.Images.Media.DATE_ADDED
            };
            android.database.Cursor cur = getContentResolver().query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj, null, null,
                    MediaStore.Images.Media.DATE_ADDED + " DESC");
            if (cur == null) { toast("没找到截图"); return; }
            android.net.Uri best = null;
            String bestName = "";
            while (cur.moveToNext()) {
                int idIdx = cur.getColumnIndex(MediaStore.Images.Media._ID);
                int nameIdx = cur.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME);
                int dataIdx = cur.getColumnIndex(MediaStore.Images.Media.DATA);
                String name = nameIdx >= 0 ? cur.getString(nameIdx) : "";
                String path = dataIdx >= 0 ? cur.getString(dataIdx) : "";
                String hay = ((name == null ? "" : name) + " " + (path == null ? "" : path)).toLowerCase();
                if (hay.contains("screenshot") || hay.contains("截屏") || hay.contains("截圖") || hay.contains("截图")) {
                    long id = idIdx >= 0 ? cur.getLong(idIdx) : -1;
                    if (id >= 0) {
                        if (auto && id == lastPickedId) return;
                        best = android.content.ContentUris.withAppendedId(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                        bestName = name;
                        lastPickedId = id;
                        break;
                    }
                }
            }
            cur.close();
            if (best == null) { toast("图库里没找到截图"); return; }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(best)) {
                BitmapFactory.decodeStream(in, null, opts);
            }
            if (opts.outWidth <= 0) { toast("这张图读不出来"); return; }
            int sample = 1;
            while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 2560) sample *= 2;
            BitmapFactory.Options decode = new BitmapFactory.Options();
            decode.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in = getContentResolver().openInputStream(best)) {
                bmp = BitmapFactory.decodeStream(in, null, decode);
            }
            if (bmp == null) { toast("这张图读不出来"); return; }
            showImagePreview(bmp, "已附最新截图：" + bestName);
        } catch (Exception e) {
            toast("找截图出错：" + e.getMessage());
        }
    }

    private void requestScreenshot() {
        android.util.Log.i("FloatAsk", "requestScreenshot: panel=" + (panelView != null));
        if (panelView != null) {
            remove(panelView);
            pendingReopen = true;
        }
        if (ballView != null) {
            remove(ballView);
            pendingRestoreBall = true;
        }
        new Handler(Looper.getMainLooper()).postDelayed(() ->
                FloatAccessibilityService.capture(new FloatAccessibilityService.ShotCallback() {
            @Override public void onShot(android.graphics.Bitmap bmp) {
                android.util.Log.i("FloatAsk", "onShot: bitmap=" + (bmp != null));
                saveToGallery(bmp);
                pickLatestScreenshot();
            }

            @Override public void onError(String msg) {
                android.util.Log.i("FloatAsk", "onError: " + msg);
                pendingReopen = false;
                pendingRestoreBall = false;
                if (panelView == null) showPanel();
                if (ballView == null) showBall();
                toast(msg);
            }
        }), 100);
    }

    private void doScreenshot() {
        try {
            if (panelView != null) {
                remove(panelView);
                pendingReopen = true;
            }
            if (ballView != null) {
                remove(ballView);
                pendingRestoreBall = true;
            }
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, buildNotification(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            }
            if (savedReader == null || savedVd == null) {
                MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                MediaProjection mp = mpm.getMediaProjection(captureResultCode, captureData);
                if (mp == null) {
                    toast("授权没拿到，再点一次截图");
                    return;
                }
                savedMp = mp;
                mp.registerCallback(new MediaProjection.Callback() {
                    @Override public void onStop() {
                        savedMp = null;
                        savedReader = null;
                        savedVd = null;
                    }
                }, new Handler(Looper.getMainLooper()));
                DisplayMetrics dm = getResources().getDisplayMetrics();
                savedReader = ImageReader.newInstance(dm.widthPixels, dm.heightPixels,
                        PixelFormat.RGBA_8888, 2);
                savedVd = mp.createVirtualDisplay("floatask", dm.widthPixels, dm.heightPixels,
                        dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        savedReader.getSurface(), null, null);
            }
            new Handler(Looper.getMainLooper()).postDelayed(() -> grab(0), 350);
        } catch (Exception e) {
            pendingReopen = false;
            pendingRestoreBall = false;
            if (panelView == null) showPanel();
            if (ballView == null) showBall();
            toast("截图出错：" + e.getMessage());
        }
    }

    private void grab(int attempt) {
        try {
            if (savedReader == null) { toast("截图通道断了，再点一次截图"); return; }
            Image img = savedReader.acquireLatestImage();
            if (img == null && attempt < 3) {
                new Handler(Looper.getMainLooper()).postDelayed(
                        () -> grab(attempt + 1), 250);
                return;
            }
            if (img == null) {
                pendingReopen = false;
                pendingRestoreBall = false;
                if (panelView == null) showPanel();
                if (ballView == null) showBall();
                toast("截图失败，再点一次截图");
                return;
            }
            Bitmap bmp = imageToBitmap(img);
            img.close();
            saveToGallery(bmp);
            pickLatestScreenshot();
        } catch (Exception e) {
            toast("截图出错：" + e.getMessage());
        }
    }

    private void saveToGallery(Bitmap bmp) {
        try {
            android.content.ContentValues values = new android.content.ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,
                    "Screenshot_" + System.currentTimeMillis() + ".png");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Screenshots");
            }
            android.net.Uri uri = getContentResolver().insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri != null) {
                try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, out);
                }
            }
        } catch (Exception ignored) {}
    }

    private static Bitmap imageToBitmap(Image image) {
        Image.Plane plane = image.getPlanes()[0];
        int pixelStride = plane.getPixelStride();
        int rowStride = plane.getRowStride();
        int rowPadding = rowStride - pixelStride * image.getWidth();
        Bitmap bmp = Bitmap.createBitmap(image.getWidth() + rowPadding / pixelStride,
                image.getHeight(), Bitmap.Config.ARGB_8888);
        ByteBuffer buffer = plane.getBuffer();
        bmp.copyPixelsFromBuffer(buffer);
        if (rowPadding == 0) return bmp;
        return Bitmap.createBitmap(bmp, 0, 0, image.getWidth(), image.getHeight());
    }

    private static String bitmapToBase64Jpeg(Bitmap bmp) {
        Bitmap scaled = bmp;
        if (bmp.getWidth() > 1280) {
            int nh = bmp.getHeight() * 1280 / bmp.getWidth();
            scaled = Bitmap.createScaledBitmap(bmp, 1280, nh, true);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    private void send() {
        if (CopilotTone.esc(this) && CopilotTone.level(this) < 4) {
            CopilotTone.setLevel(this, CopilotTone.level(this) + 1);
            updateFire();
            toast("🔥 自动升档 → "
                    + CopilotTone.byKey(CopilotTone.sceneKey(this)).levels[CopilotTone.level(this)]);
        }
        generateMatrix();
    }

    // ---- 候选矩阵：一次算完 方向×档位×3条，之后拖杆/切方向零等待 ----

    private String inputKey() {
        if (lastImageBase64 != null)
            return "img:" + lastImageBase64.length() + ":" + Integer.toHexString(lastImageBase64.hashCode());
        String q = questionEdit != null ? questionEdit.getText().toString().trim() : "";
        return "txt:" + q;
    }

    private void generateMatrix() {
        String q = questionEdit != null ? questionEdit.getText().toString().trim() : "";
        if (lastImageBase64 == null && q.isEmpty()) {
            toast("先粘贴文字，或者点截图");
            return;
        }
        final String sys = CopilotTone.matrixSystemPrompt(this);
        final String user = (q.isEmpty() ? "" : q + "\n") + CopilotTone.matrixInstructions(this);
        final String key = inputKey();
        final String style = CopilotTone.style(this);
        toneMatrix = null;
        matrixLoading = true;
        toneMatrixKey = key;
        toneMatrixStyle = style;
        CopilotTone.Scene s = CopilotTone.byKey(CopilotTone.sceneKey(this));
        if (resultView != null) {
            resultView.setText("🤖 思考中…一次算完【" + style + "】" + s.dirs.length + "方向×5档 全部候选");
            resultView.setTextColor(Theme.hint(this));
        }
        if (candidateBox != null) candidateBox.removeAllViews();
        ApiClient.Callback cb = new ApiClient.Callback() {
            @Override public void onResult(String text) { onMatrix(text, key, style); }
            @Override public void onError(String text) {
                matrixLoading = false;
                if (resultView != null) resultView.setText(text);
            }
        };
        if (lastImageBase64 != null) ApiClient.get().askImage(this, sys, user, lastImageBase64, cb);
        else ApiClient.get().askText(this, sys, user, cb);
    }

    private void onMatrix(String text, String key, String style) {
        matrixLoading = false;
        java.util.LinkedHashMap<String, java.util.List<String>> m = new java.util.LinkedHashMap<>();
        String analysis = "";
        for (String line : text.split("\n")) {
            String s = line.trim();
            if (s.isEmpty()) continue;
            if (analysis.isEmpty() && (s.startsWith("识别") || s.startsWith("🤖"))) {
                analysis = s.replaceFirst("^(🤖|识别)\\s*[:：]?\\s*", "");
                continue;
            }
            String[] p = s.split("\\|");
            if (p.length >= 3) {
                String d = p[0].trim();
                int lv;
                try { lv = Integer.parseInt(p[1].trim()); } catch (Exception e) { continue; }
                java.util.List<String> cs = new java.util.ArrayList<>();
                for (String part : p[2].split("\\s*/\\s*")) {
                    String t = part.trim().replaceFirst("^[0-9]+[、\\.\\)）]\\s*", "");
                    if (!t.isEmpty()) cs.add(t);
                    if (cs.size() >= 3) break;
                }
                if (!cs.isEmpty() && lv >= 0 && lv <= 4) m.put(d + "|" + lv, cs);
            }
        }
        toneMatrix = m;
        toneMatrixKey = key;
        toneMatrixStyle = style;
        lastAnalysis = analysis;
        getSharedPreferences(Config.PREFS, MODE_PRIVATE).edit()
                .putString("last_analysis", analysis).apply();
        if (aiNoteView != null) {
            if (analysis.isEmpty()) {
                aiNoteView.setVisibility(View.GONE);
            } else {
                aiNoteView.setText("🤖 " + analysis);
                aiNoteView.setVisibility(View.VISIBLE);
            }
        }
        android.util.Log.i("FloatAsk", "onMatrix: cells=" + m.size() + " analysis=" + analysis.length());
        renderCandsFromMatrix();
    }

    private java.util.List<String> matrixCell(String dir, int lv) {
        if (toneMatrix == null) return null;
        int[] order = {lv, lv - 1, lv + 1, lv - 2, lv + 2};
        for (int o : order) {
            if (o < 0 || o > 4) continue;
            java.util.List<String> c = toneMatrix.get(dir + "|" + o);
            if (c != null && !c.isEmpty()) return c;
        }
        for (int i = 0; i <= 4; i++) {
            java.util.List<String> c = toneMatrix.get(dir + "|" + i);
            if (c != null && !c.isEmpty()) return c;
        }
        return null;
    }

    private void renderCandsFromMatrix() {
        if (matrixLoading) {
            if (resultView != null) resultView.setText("🤖 思考中…");
            return;
        }
        if (toneMatrix == null) {
            boolean hasInput = lastImageBase64 != null
                    || (questionEdit != null && !questionEdit.getText().toString().trim().isEmpty());
            if (hasInput && !inputKey().equals(toneMatrixKey)) {
                generateMatrix();
                return;
            }
            candidates.clear();
            if (candidateBox != null) candidateBox.removeAllViews();
            if (resultView != null) {
                resultView.setText("候选会出在这里。粘贴文字或截个图，定好调，点替我说。");
                resultView.setTextColor(Theme.hint(this));
            }
            return;
        }
        String dir = CopilotTone.dir(this);
        int lv = CopilotTone.level(this);
        java.util.List<String> cell = matrixCell(dir, lv);
        candidates.clear();
        if (cell != null) candidates.addAll(cell);
        selectedCandidate = 0;
        selectedAnswer = candidates.isEmpty() ? "" : candidates.get(0);
        lastAnswer = selectedAnswer;
        showCandidates();
    }

    private void onCandidates(String text) {
        candidates.clear();
        java.util.List<String> raw = new java.util.ArrayList<>();
        for (String line : text.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty()) raw.add(s);
        }
        // 第一行 = 意图分析（模型按prompt以「识别：」开头）
        String analysis = "";
        if (!raw.isEmpty() && (raw.get(0).startsWith("识别") || raw.get(0).startsWith("🤖"))) {
            analysis = raw.get(0).replaceFirst("^(🤖|识别)\\s*[:：]?\\s*", "");
            raw.remove(0);
        }
        lastAnalysis = analysis;
        getSharedPreferences(Config.PREFS, MODE_PRIVATE).edit()
                .putString("last_analysis", analysis).apply();
        if (aiNoteView != null) {
            if (analysis.isEmpty()) {
                aiNoteView.setVisibility(View.GONE);
            } else {
                aiNoteView.setText("🤖 " + analysis);
                aiNoteView.setVisibility(View.VISIBLE);
            }
        }
        for (String s : raw) {
            s = s.replaceFirst("^[0-9１２３一二三]+[、\\.\\)）]\\s*", "");
            candidates.add(s);
            if (candidates.size() >= 3) break;
        }
        selectedCandidate = 0;
        lastAnswer = candidates.isEmpty() ? text : candidates.get(0);
        selectedAnswer = lastAnswer;
        showCandidates();
    }

    private void showCandidates() {
        if (candidateSv != null) {
            // 空态时收缩到内容高度，别留一大块空白
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) candidateSv.getLayoutParams();
            int h = candidates.isEmpty() ? LinearLayout.LayoutParams.WRAP_CONTENT : candSvFixedH;
            if (p.height != h) { p.height = h; candidateSv.setLayoutParams(p); }
        }
        if (candidateBox != null) candidateBox.removeAllViews();
        if (candidates.size() <= 1) {
            if (resultView != null) resultView.setText(selectedAnswer);
            return;
        }
        if (resultView != null) resultView.setText("");
        for (int i = 0; i < candidates.size(); i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            android.graphics.drawable.GradientDrawable rowBg = new android.graphics.drawable.GradientDrawable();
            rowBg.setColor(i == selectedCandidate
                    ? Theme.primary() : Theme.fieldBg(this));
            rowBg.setCornerRadius(dp(10));
            rowBg.setStroke(dp(1), i == selectedCandidate ? Color.argb(0, 0, 0, 0) : Theme.fieldStroke(this));
            row.setBackground(rowBg);
            TextView tv = new TextView(this);
            String lenTag = "";
            if (candidates.size() == 3) {
                lenTag = new String[]{"短", "中", "长"}[i] + " · ";
            }
            tv.setText((i + 1) + ". " + lenTag + candidates.get(i));
            tv.setTextColor(i == selectedCandidate ? Color.WHITE : Theme.text(this));
            tv.setTextSize(12f);
            tv.setPadding(dp(6), dp(4), dp(4), dp(4));
            row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            row.addView(iconButton(row, "复制", v -> {
                getSystemService(ClipboardManager.class)
                        .setPrimaryClip(ClipData.newPlainText("answer", candidates.get(idx)));
                toast("已复制，面板缩小了，点图标展开");
                shrinkToChip();
            }));
            row.addView(iconButton(row, "插入", v -> {
                remove(panelView);
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    if (FloatAccessibilityService.insertText(candidates.get(idx))) {
                        toast("已填进输入框，你检查一下再发送");
                    } else if (FloatAccessibilityService.tapInputBox()) {
                        toast("点了输入框，长按选粘贴就行");
                    } else {
                        toast("没找到输入框，答案已在剪贴板");
                        showPanel();
                    }
                }, 250);
            }));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(3);
            lp.leftMargin = dp(6);
            lp.rightMargin = dp(6);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                selectedCandidate = idx;
                selectedAnswer = candidates.get(idx);
                showCandidates();
            });
            candidateBox.addView(row);
        }
    }

    private TextView iconButton(LinearLayout parent, String text, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextColor(Theme.accentText(this));
        b.setTextSize(10);
        b.setPadding(dp(6), dp(4), dp(2), dp(4));
        b.setOnClickListener(l);
        return b;
    }

    private void shrinkToChip() {
        remove(panelView);
        if (backdropView != null) {
            try { wm.removeView(backdropView); } catch (Exception ignored) {}
            backdropView = null;
        }
        if (chipView != null) remove(chipView);
        Button chip = new Button(this);
        chip.setText("嘴替·展开");
        chip.setTextColor(Color.WHITE);
        chip.setTextSize(13);
        chip.setAllCaps(false);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.rgb(38, 38, 46));
        bg.setStroke(dp(1), Color.argb(80, 255, 255, 255));
        bg.setCornerRadius(dp(20));
        chip.setBackground(bg);
        chip.setPadding(dp(14), dp(6), dp(14), dp(6));
        chip.setOnClickListener(v -> {
            remove(chipView);
            showPanel();
        });
        chipParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        chipParams.gravity = Gravity.TOP | Gravity.START;
        chipParams.x = getScreenWidth() - dp(160) - dp(12);
        chipParams.y = dp(120);
        chipView = chip;
        wm.addView(chipView, chipParams);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (chipView != null) remove(chipView);
        }, 4000);
    }

    private void remove(View v) {
        if (v != null) {
            try { wm.removeView(v); } catch (Exception ignored) {}
            if (v == panelView) panelView = null;
            if (v == ballView) ballView = null;
            if (v == chipView) chipView = null;
            if (v == backdropView) backdropView = null;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int getScreenWidth() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---- 定调区（场景/方向/风格/火力）----

    private void buildToneBlock(LinearLayout left) {
        int pw = isLargeDisplay()
                ? Math.min(getScreenWidth() - dp(16), dp(720))
                : Math.min(getScreenWidth() - dp(16), dp(560));
        panelWidthPx = pw - dp(24);

        // 定调标题行：点一下收起/展开，摘要常驻可见
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headLp.topMargin = dp(6);
        TextView label = new TextView(this);
        label.setText("🎛 定调");
        label.setTextColor(Theme.hint(this));
        label.setTextSize(10.5f);
        head.addView(label, new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        toneSummary = new TextView(this);
        toneSummary.setTextSize(10);
        toneSummary.setTextColor(Theme.primary());
        toneSummary.setSingleLine(true);
        toneSummary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        sumLp.leftMargin = dp(6);
        head.addView(toneSummary, sumLp);
        toneArrow = new TextView(this);
        toneArrow.setTextSize(10);
        toneArrow.setTextColor(Theme.hint(this));
        head.addView(toneArrow, new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        head.setOnClickListener(v -> toggleTone());
        left.addView(head, headLp);

        toneBox = new LinearLayout(this);
        toneBox.setOrientation(LinearLayout.VERTICAL);
        toneScroll = new ScrollView(this);
        toneScroll.addView(toneBox, new ScrollView.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tsLp.topMargin = dp(2);
        left.addView(toneScroll, tsLp);

        toneSceneRow = chipRow(toneBox);
        toneDirRow = chipRow(toneBox);
        toneStyleRow = chipRow(toneBox);

        // 火力行1：档名(左) + 压住 + 自动升级(右)
        LinearLayout fireRow = new LinearLayout(this);
        fireRow.setOrientation(LinearLayout.HORIZONTAL);
        fireRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        frLp.topMargin = dp(4);
        toneBox.addView(fireRow, frLp);

        fireLabelView = new TextView(this);
        fireLabelView.setTextColor(Theme.primary());
        fireLabelView.setTextSize(10);
        fireLabelView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        fireRow.addView(fireLabelView, new LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView holdBtn = smallButton("🧊压住", v -> {
            int lv = CopilotTone.level(this);
            if (lv > 0) {
                CopilotTone.setLevel(this, lv - 1);
                updateFire();
                renderCandsFromMatrix();
                toast("🧊 压住 → " + CopilotTone.byKey(CopilotTone.sceneKey(this)).levels[CopilotTone.level(this)]);
            }
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.leftMargin = dp(4);
        fireRow.addView(holdBtn, hlp);

        escButton = smallButton("自动升级", v -> {
            CopilotTone.setEsc(this, !CopilotTone.esc(this));
            styleEsc();
            toast(CopilotTone.esc(this) ? "自动升级开：每点一次替我说升一档" : "自动升级关");
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.leftMargin = dp(4);
        fireRow.addView(escButton, elp);

        // 火力行2：整根滑杆
        fireSeekBar = new SeekBar(this);
        fireSeekBar.setMax(4);
        fireSeekBar.setSplitTrack(true);
        fireSeekBar.setProgress(CopilotTone.level(this));
        if (Build.VERSION.SDK_INT >= 29) {
            fireSeekBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Theme.primary()));
        }
        fireSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                CopilotTone.setLevel(FloatService.this, progress);
                updateFire();
                renderCandsFromMatrix();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(2);
        toneBox.addView(fireSeekBar, sbLp);

        // 火力行3：档位刻度（当前档橙色加粗）
        fireTicksView = new TextView(this);
        fireTicksView.setTextSize(8.5f);
        fireTicksView.setTextColor(Theme.hint(this));
        fireTicksView.setPadding(dp(2), dp(1), dp(2), 0);
        LinearLayout.LayoutParams tkLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        toneBox.addView(fireTicksView, tkLp);

        applyToneOpen();
        renderTone();
    }

    private void toggleTone() {
        CopilotTone.setOpen(this, !CopilotTone.open(this));
        applyToneOpen();
    }

    private void applyToneOpen() {
        boolean open = CopilotTone.open(this);
        if (toneScroll != null) toneScroll.setVisibility(open ? View.VISIBLE : View.GONE);
        if (toneArrow != null) toneArrow.setText(open ? "▾ 收起" : "▸ 展开");
    }

    private LinearLayout chipRow(LinearLayout parent) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        parent.addView(box, lp);
        return box;
    }

    private LinearLayout newChipRow(LinearLayout box) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return row;
    }

    // chips 按容器实际宽度自动换行：超宽折到下一行，不裁切
    private void wrapChips(final LinearLayout box) {
        box.post(new Runnable() {
            @Override public void run() {
                if (box.getWidth() <= 0) {
                    box.postDelayed(this, 120);
                    return;
                }
                if (box.getChildCount() == 0) return;
                View first = box.getChildAt(0);
                if (!(first instanceof LinearLayout)) return;
                LinearLayout src = (LinearLayout) first;
                java.util.List<View> chips = new java.util.ArrayList<>();
                for (int i = 0; i < src.getChildCount(); i++) chips.add(src.getChildAt(i));
                src.removeAllViews();
                box.removeAllViews();
                int avail = box.getWidth();
                LinearLayout cur = null;
                int x = 0;
                for (View c : chips) {
                    c.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    int w = c.getMeasuredWidth();
                    if (cur == null || x + w > avail) {
                        cur = new LinearLayout(FloatService.this);
                        cur.setOrientation(LinearLayout.HORIZONTAL);
                        box.addView(cur, new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT));
                        x = 0;
                    }
                    LinearLayout.LayoutParams clp =
                            (LinearLayout.LayoutParams) c.getLayoutParams();
                    if (clp == null) clp = new LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                    clp.leftMargin = 0;
                    clp.rightMargin = dp(3);
                    clp.topMargin = dp(1);
                    c.setLayoutParams(clp);
                    cur.addView(c);
                    x += w + dp(5);
                }
            }
        });
    }

    private TextView chip(LinearLayout parent, String text, boolean selected, boolean hot,
                          View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(10f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(7), dp(3), dp(7), dp(3));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        if (selected) {
            bg.setColor(hot ? Color.rgb(224, 43, 0) : Theme.primary());
        } else {
            bg.setColor(Theme.fieldBg(this));
            bg.setStroke(dp(1), Theme.fieldStroke(this));
        }
        bg.setCornerRadius(dp(100));
        b.setBackground(bg);
        b.setTextColor(selected ? Color.WHITE : Theme.text(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(5);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        parent.addView(b);
        return b;
    }

    private TextView smallButton(String text, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(10f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(7), dp(3), dp(7), dp(3));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Theme.fieldBg(this));
        bg.setStroke(dp(1), Theme.fieldStroke(this));
        bg.setCornerRadius(dp(100));
        b.setBackground(bg);
        b.setTextColor(Theme.text(this));
        b.setOnClickListener(l);
        return b;
    }

    private void renderTone() {
        if (toneSceneRow == null) return;
        final String curKey = CopilotTone.sceneKey(this);
        toneSceneRow.removeAllViews();
        LinearLayout sceneRow = newChipRow(toneSceneRow);
        for (final CopilotTone.Scene s : CopilotTone.SCENES) {
            chip(sceneRow, (s.hot ? "🔥" : "") + s.label, s.key.equals(curKey), s.hot,
                    v -> {
                        CopilotTone.setSceneKey(FloatService.this, s.key);
                        renderTone();
                        updateFire();
                        toneMatrix = null;
                        toneMatrixKey = "";
                        renderCandsFromMatrix();
                    });
        }
        wrapChips(toneSceneRow);

        final CopilotTone.Scene s = CopilotTone.byKey(curKey);
        final String curDir = CopilotTone.dir(this);
        toneDirRow.removeAllViews();
        LinearLayout dirRow = newChipRow(toneDirRow);
        for (final String d : s.dirs) {
            chip(dirRow, d, d.equals(curDir), false, v -> {
                CopilotTone.setDir(FloatService.this, d);
                renderTone();
                renderCandsFromMatrix();
            });
        }
        wrapChips(toneDirRow);

        final String curStyle = CopilotTone.style(this);
        toneStyleRow.removeAllViews();
        LinearLayout styleRow = newChipRow(toneStyleRow);
        for (final String st : CopilotTone.STYLES) {
            chip(styleRow, st, st.equals(curStyle), false, v -> {
                CopilotTone.setStyle(FloatService.this, st);
                renderTone();
                if (toneMatrix != null && !st.equals(toneMatrixStyle)) {
                    toneMatrix = null;
                    toneMatrixKey = "";
                }
                renderCandsFromMatrix();
            });
        }
        wrapChips(toneStyleRow);

        updateFire();
    }

    private void updateFire() {
        CopilotTone.Scene s = CopilotTone.byKey(CopilotTone.sceneKey(this));
        int lv = CopilotTone.level(this);
        if (fireLabelView != null)
            fireLabelView.setText(s.icon + s.meter + "·" + s.levels[lv]);
        if (toneSummary != null)
            toneSummary.setText(s.label + "·" + CopilotTone.dir(this) + "·"
                    + CopilotTone.style(this) + "·" + s.icon + s.meter + "·" + s.levels[lv]);
        if (fireSeekBar != null && fireSeekBar.getProgress() != lv)
            fireSeekBar.setProgress(lv);
        if (fireTicksView != null) {
            android.text.SpannableStringBuilder ssb = new android.text.SpannableStringBuilder();
            for (int i = 0; i < s.levels.length; i++) {
                if (i > 0) ssb.append("  ");
                int start = ssb.length();
                ssb.append(s.levels[i]);
                if (i == lv) {
                    ssb.setSpan(new android.text.style.ForegroundColorSpan(Theme.primary()),
                            start, ssb.length(), android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                            start, ssb.length(), android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            fireTicksView.setText(ssb);
        }
        styleEsc();
    }

    private void styleEsc() {
        if (escButton == null) return;
        boolean on = CopilotTone.esc(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(on ? Theme.primary() : Theme.fieldBg(this));
        if (!on) bg.setStroke(dp(1), Theme.fieldStroke(this));
        bg.setCornerRadius(dp(7));
        escButton.setBackground(bg);
        escButton.setTextColor(on ? Color.WHITE : Theme.text(this));
    }
}
