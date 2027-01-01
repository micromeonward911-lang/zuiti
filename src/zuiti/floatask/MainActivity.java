package zuiti.floatask;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
        root.setBackgroundColor(Theme.panelBg(this));
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("嘴替");
        title.setTextColor(Theme.text(this));
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView sub = new TextView(this);
        sub.setText("你的聊天军师");
        sub.setTextColor(Theme.subText(this));
        sub.setTextSize(13);
        header.addView(sub);
        root.addView(header);

        root.addView(card(
                "模型服务",
                "接任意 OpenAI 兼容服务，默认走家里 8080。",
                baseEdit = edit("服务地址", Config.base(this)),
                modelEdit = edit("模型", Config.model(this))));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        root.addView(wrap(actions));

        Button save = button("保存设置", false);
        save.setOnClickListener(v -> {
            Config.save(this, baseEdit.getText().toString(), modelEdit.getText().toString());
            toast("已保存");
        });
        actions.addView(save);

        Button test = button("测试连接", false);
        test.setOnClickListener(v -> {
            status.setText("测试中…");
            ApiClient.get().testConnection(this, new ApiClient.Callback() {
                @Override public void onResult(String text) { status.setText(text); }
                @Override public void onError(String text) { status.setText(text); }
            });
        });
        actions.addView(test);

        Button show = button("显示浮球", true);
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
        actions.addView(show);

        Button hide = button("隐藏浮球", false);
        hide.setOnClickListener(v -> {
            stopService(new Intent(this, FloatService.class));
            toast("浮球已隐藏");
        });
        actions.addView(hide);

        Button a11y = button("开启无障碍", false);
        a11y.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        actions.addView(a11y);

        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(themeRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        String[][] themes = {{"跟随系统", Theme.AUTO}, {"深色", Theme.DARK}, {"浅色", Theme.LIGHT}};
        for (String[] th : themes) {
            Button tb = button(th[0], th[1].equals(Theme.mode(this)));
            tb.setOnClickListener(v -> {
                Theme.setMode(this, th[1]);
                recreate();
            });
            themeRow.addView(tb, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }

        status = new TextView(this);
        status.setTextColor(Theme.subText(this));
        status.setTextSize(13);
        status.setPadding(dp(12), dp(12), dp(12), dp(12));
        android.graphics.drawable.GradientDrawable stBg = new android.graphics.drawable.GradientDrawable();
        stBg.setColor(Theme.fieldBg(this));
        stBg.setCornerRadius(dp(14));
        status.setBackground(stBg);
        ScrollView sv = new ScrollView(this);
        sv.addView(status);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(220));
        svLp.topMargin = dp(16);
        sv.setLayoutParams(svLp);
        root.addView(sv);

        setContentView(root);
    }

    private LinearLayout wrap(LinearLayout inner) {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.addView(inner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return holder;
    }

    private LinearLayout card(String name, String desc, View... views) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Theme.fieldBg(this));
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), Theme.fieldStroke(this));
        card.setBackground(bg);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        card.setLayoutParams(lp);

        TextView t = new TextView(this);
        t.setText(name);
        t.setTextColor(Theme.text(this));
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t);
        if (desc != null && !desc.isEmpty()) {
            TextView d = new TextView(this);
            d.setText(desc);
            d.setTextColor(Theme.subText(this));
            d.setTextSize(12);
            d.setPadding(0, dp(4), 0, dp(8));
            card.addView(d);
        }
        for (View v : views) card.addView(v);
        return card;
    }

    private EditText edit(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setTextColor(Theme.text(this));
        e.setHintTextColor(Theme.hint(this));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Theme.fieldBg(this));
        bg.setCornerRadius(dp(12));
        e.setBackground(bg);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        e.setLayoutParams(lp);
        return e;
    }

    private Button button(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Theme.text(this));
        b.setTextSize(14);
        b.setAllCaps(false);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        if (primary) {
            bg.setColors(new int[]{Color.rgb(56, 130, 246), Color.rgb(139, 92, 246)});
            bg.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT);
        } else {
            bg.setColor(Theme.fieldBg(this));
            bg.setStroke(dp(1), Theme.fieldStroke(this));
        }
        bg.setCornerRadius(dp(14));
        b.setBackground(bg);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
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
