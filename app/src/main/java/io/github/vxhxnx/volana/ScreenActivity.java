package io.github.vxhxnx.volana;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.function.IntConsumer;

/** Building blocks of the app screens: pages, cards, controls and the bottom bar. */
abstract class ScreenActivity extends Activity {
    static final int HOME = 0, SKY = 1, SETTINGS = 2, BAR = 10;
    static final int ACCENT = 0xFFB9C6EE, WHITE = 0xFFEEF0FA, MUTED = 0xFFA9ACB8;
    /** Screen, cards, unselected chips and top card: grey or pure black. */
    static int BACK, BLOCK, PILL, HERO;

    SharedPreferences prefs;
    /** Where the next control goes. */
    LinearLayout page;
    android.widget.FrameLayout frame;
    int screen = HOME;
    final android.util.SparseArray<ScrollView> screens = new android.util.SparseArray<>();
    private final TextView[] tabs = new TextView[3];
    private final TextView[] tabIcons = new TextView[3];
    private android.window.OnBackInvokedCallback back;

    void theme() {
        boolean black = prefs.getInt(Config.BLACK, 0) == 1;
        BACK = black ? 0xFF000000 : 0xFF0E0F14;
        BLOCK = black ? 0xFF0D0D0F : 0xFF23252F;
        PILL = black ? 0xFF1B1B1F : 0xFF353845;
        HERO = black ? 0xFF0D0D0F : 0xFF445273;
    }

    void newScreen(int id, String title) {
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(12), dp(12), dp(24));
        TextView heading = text(title, 22);
        heading.setPadding(dp(6), dp(4), dp(6), dp(12));
        if (id >= BAR) heading.setOnClickListener(v -> show(SETTINGS));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        frame.addView(scroll);
        screens.put(id, scroll);
    }

    /** Adds a rounded block to the screen; what follows goes into it. */
    void group(String title, int color, int radius) {
        if (title != null) header(title);
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        block.setBackground(shape);
        block.setClipToOutline(true);
        block.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        page.addView(block, lp);
        page = block;
    }

    void header(String title) {
        TextView view = text(title, 14);
        view.setTextColor(ACCENT);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        view.setPadding(dp(16), dp(14), dp(16), 0);
    }

    void note(String value) {
        TextView view = text(value, 13);
        view.setTextColor(MUTED);
        view.setPadding(0, dp(4), 0, dp(4));
    }

    /** One line of the settings list; opens a category. */
    void row(String title, String subtitle, int target, boolean first, boolean last) {
        android.text.SpannableString value = new android.text.SpannableString(title + "\n" + subtitle);
        value.setSpan(new android.text.style.RelativeSizeSpan(0.82f), title.length(), value.length(), 0);
        value.setSpan(new android.text.style.ForegroundColorSpan(MUTED), title.length(), value.length(), 0);
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(16);
        view.setPadding(dp(18), dp(14), dp(18), dp(14));
        float top = dp(first ? 18 : 6), bottom = dp(last ? 18 : 6);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF000000);
        shape.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
        view.setBackground(ripple(shape));
        view.setOnClickListener(v -> show(target));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(first ? 8 : 3);
        page.addView(view, lp);
    }

    android.graphics.drawable.Drawable ripple(GradientDrawable shape) {
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33B9C6EE), shape, null);
    }

    Button pill(String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(0xFF1C2440);
        button.setStateListAnimator(null);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ACCENT);
        shape.setCornerRadius(dp(24));
        button.setBackground(ripple(shape));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    RadioButton radio(String label, int id) {
        RadioButton button = new RadioButton(this);
        button.setText(label);
        button.setId(id);
        button.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        return button;
    }

    LinearLayout navigation() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFF000000);
        bar.setPadding(0, dp(8), 0, dp(8));
        String[] icons = {"☾", "✦", "⚙\uFE0E"};
        String[] names = {L.t("Accueil", "Home"), L.t("Ciel", "Sky"), L.t("Réglages", "Settings")};
        for (int i = 0; i < 3; i++) {
            final int target = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            tabIcons[i] = new TextView(this);
            tabIcons[i].setText(icons[i]);
            tabIcons[i].setTextSize(18);
            tabIcons[i].setGravity(Gravity.CENTER);
            item.addView(tabIcons[i], new LinearLayout.LayoutParams(dp(60), dp(32)));
            tabs[i] = new TextView(this);
            tabs[i].setText(names[i]);
            tabs[i].setTextSize(12);
            tabs[i].setGravity(Gravity.CENTER);
            item.addView(tabs[i]);
            item.setOnClickListener(v -> show(target));
            bar.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return bar;
    }

    void show(int target) {
        if (screens.get(target) == null) target = HOME;
        screen = target;
        for (int i = 0; i < screens.size(); i++) {
            screens.valueAt(i).setVisibility(screens.keyAt(i) == target
                    ? android.view.View.VISIBLE : android.view.View.GONE);
        }
        int tab = target >= BAR ? SETTINGS : target;
        for (int i = 0; i < 3; i++) {
            int color = i == tab ? 0xFFFFFFFF : MUTED;
            tabs[i].setTextColor(color);
            tabIcons[i].setTextColor(color);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(i == tab ? 0xFF353C52 : 0);
            shape.setCornerRadius(dp(16));
            tabIcons[i].setBackground(shape);
        }
        handleBack();
    }

    /** Android 13 and later: the back gesture is only taken away from the home screen. */
    void handleBack() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        if (back == null) back = this::goBack;
        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
        if (screen != HOME) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, back);
        }
    }

    void goBack() {
        show(screen >= BAR ? SETTINGS : HOME);
    }

    /** Android 11 and 12. */
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (screen == HOME) super.onBackPressed();
        else goBack();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("screen", screen);
    }

    void centered(String value, int size, int color) {
        TextView view = text(value, size);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        view.setTextColor(color);
    }

    TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(WHITE);
        page.addView(view);
        return view;
    }

    Switch toggle(String label, String key, boolean fallback) {
        Switch button = new Switch(this);
        button.setText(label);
        button.setTextSize(16);
        button.setPadding(0, dp(8), 0, dp(8));
        button.setChecked(prefs.getBoolean(key, fallback));
        int[][] states = {{android.R.attr.state_checked}, {}};
        button.setThumbTintList(new android.content.res.ColorStateList(states, new int[]{ACCENT, 0xFFBBBBBB}));
        button.setTrackTintList(new android.content.res.ColorStateList(states, new int[]{0xFF6B78A8, 0xFF4A4D59}));
        page.addView(button);
        return button;
    }

    void button(LinearLayout into, String label, Runnable action) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46));
        lp.topMargin = dp(8);
        into.addView(pill(label, action), lp);
    }

    TextView line(LinearLayout into, String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(WHITE);
        view.setPadding(0, dp(6), 0, dp(6));
        into.addView(view);
        return view;
    }

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    static String format(String pattern, long time) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, L.locale());
        format.setTimeZone(Sky.ZONE);
        return format.format(new Date(time));
    }

    void slider(String label, int min, int max, int value, IntConsumer onChange) {
        TextView title = text(label + " : " + value, 16);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                title.setText(label + " : " + v);
                if (user) onChange.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        page.addView(bar);
    }
}
