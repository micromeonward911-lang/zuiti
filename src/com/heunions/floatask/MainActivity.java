package com.heunions.floatask;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private EditText baseEdit, modelEdit;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        TextView title = new TextView(this);
        title.setText("浮球问答");
        title.setTextSize(22);
        root.addView(title);

        TextView desc = new TextView(this);
        desc.setText("显示浮球后，浮球会挂在最上层。点浮球打开面板：粘贴文字提问，或截当前屏提问，答案直接显示在面板里。");
        desc.setTextSize(14);
        root.addView(desc);

        baseEdit = edit("服务地址", Config.base(this));
        root.addView(baseEdit);
        modelEdit = edit("模型", Config.model(this));
        root.addView(modelEdit);

        Button save = button("保存设置");
        save.setOnClickListener(v -> {
            Config.save(this, baseEdit.getText().toString(), modelEdit.getText().toString());
            toast("已保存");
        });
        root.addView(save);

        Button test = button("测试连接");
        test.setOnClickListener(v -> {
            status.setText("测试中…");
            ApiClient.get().testConnection(this, new ApiClient.Callback() {
                @Override public void onResult(String text) { status.setText(text); }
                @Override public void onError(String text) { status.setText(text); }
            });
        });
        root.addView(test);

        Button show = button("显示浮球");
        show.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) {
                try {
                    startActivity(new Intent("android.settings.action.MANAGE_OVERLAY_SETTINGS")
                            .setData(Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                }
                toast("先打开悬浮窗权限，再回来点显示浮球");
                return;
            }
            startForegroundService(new Intent(this, FloatService.class));
            toast("浮球已显示");
        });
        root.addView(show);

        Button hide = button("隐藏浮球");
        hide.setOnClickListener(v -> {
            stopService(new Intent(this, FloatService.class));
            toast("浮球已隐藏");
        });
        root.addView(hide);

        Button a11y = button("开启无障碍");
        a11y.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(a11y);

        status = new TextView(this);
        status.setTextSize(13);
        ScrollView sv = new ScrollView(this);
        sv.addView(status);
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(200)));

        setContentView(root);
    }

    private EditText edit(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        e.setLayoutParams(lp);
        return e;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
