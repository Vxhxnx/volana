package io.github.vxhxnx.volana;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.function.IntConsumer;

public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout page;
    private HeroView hero;
    private CalendarView calendar;
    private LinearLayout sunCard;
    private long redUntil;
    private TextView cometText;
    private TextView placeText;
    private TextView inactive;
    private Switch noticeSwitch;
    private boolean moduleActive;
    private static final int NOTIFY = 2;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(Config.PREFS, MODE_PRIVATE);
        L.en = prefs.getBoolean(Config.ENGLISH, false);
        Place.load(prefs);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        page.setPadding(pad, pad, pad, pad);

        long now = System.currentTimeMillis();
        double p = Moon.phase(now);
        long full = Moon.nextFull(now);
        text("Volana", 28).setGravity(Gravity.CENTER_HORIZONTAL);
        inactive = warning();
        Bitmap texture = null;
        try {
            texture = MoonView.loadTexture(this);
        } catch (java.io.IOException e) {
            text(L.t("Image indisponible", "Image unavailable"), 14);
        }
        if (texture != null) {
            hero = new HeroView(this, texture, Sky.south(), tint(), appStyle());
            hero.options(prefs);
            page.addView(hero, new LinearLayout.LayoutParams(-1, dp(260)));
        }
        centered(format("EEEE d MMMM", now), 15, 0xFF969EB4);
        centered(Moon.name(p), 26, 0xFFEBEEF8);
        centered(Math.round(Moon.illumination(p) * 100) + L.t(" % éclairée", " % lit"), 16, 0xFFEBEEF8);
        centered(L.t("Prochaine pleine lune : ", "Next full moon: ")
                + (full < 0 ? "-" : format(L.t("d MMMM 'vers' HH:mm", "d MMMM 'around' HH:mm"), full)),
                15, 0xFFFFD68C);

        noticeSwitch = toggle(L.t("Lune en notification (sans root)",
                "Moon as a notification (no root)"), Config.NOTICE, false);
        noticeSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (checked && android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFY);
                return;
            }
            setNotice(checked);
        });
        text(L.t("La phase du jour en blanc dans la barre d'état, place choisie par Android.",
                "Today's phase in white in the status bar, placed by Android."), 13);

        Calendar midnight = Calendar.getInstance(Sky.ZONE);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);
        text("\n" + L.t("Aujourd'hui", "Today"), 18);
        placeText = text("", 15);
        showPlace();
        Button locate = new Button(this);
        locate.setText(L.t("Utiliser ma position (GPS)", "Use my location (GPS)"));
        locate.setOnClickListener(v -> locate());
        page.addView(locate);
        Button manual = new Button(this);
        manual.setText(L.t("Saisir ma position", "Enter my location"));
        manual.setOnClickListener(v -> typePlace());
        page.addView(manual);
        page.addView(card(L.t("Lune", "Moon"), Sky.riseSet(midnight.getTimeInMillis(), true)));
        sunCard = card(L.t("Soleil", "Sun"), Sky.riseSet(midnight.getTimeInMillis(), false));
        page.addView(sunCard);
        Switch sun = toggle(L.t("Afficher le soleil", "Show the sun"), Config.SUN, false);
        sun.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(Config.SUN, checked).apply();
            sunCard.setVisibility(checked ? LinearLayout.VISIBLE : LinearLayout.GONE);
        });
        sunCard.setVisibility(sun.isChecked() ? LinearLayout.VISIBLE : LinearLayout.GONE);

        text(L.t("\nProchains événements", "\nUpcoming events"), 18);
        long tonight = Events.upcoming(now);
        int listed = 0;
        String last = "";
        for (long night = tonight; night < tonight + 400 && listed < 8; night++) {
            int type = Events.of(night);
            String name = type == Events.NONE ? "" : Events.name(night, type);
            // Une rencontre de planètes dure plusieurs nuits : une seule ligne.
            boolean repeated = name.equals(last);
            last = name;
            if (type == Events.NONE || repeated) continue;
            listed++;
            String when = type == Events.SOLAR
                    ? format("d MMMM yyyy", Events.bestTime(night, type))
                    : night == tonight ? L.t("Cette nuit", "Tonight")
                    : format(L.t("'Nuit du' d MMMM yyyy", "'Night of' d MMMM yyyy"),
                    Events.nightStart(night));
            long best = Events.bestTime(night, type);
            if (best > 0) when += L.t(", vers ", ", around ") + format("HH:mm", best);
            eventRow(type, when + "\n" + name
                    + (type == Events.METEORS && Moon.illumination(Moon.phase(
                    Events.nightStart(night) + 43200000L)) > 0.6
                    ? L.t(" (lune gênante)", " (bright moon)") : ""));
        }

        text(L.t("\nComètes", "\nComets"), 18);
        Switch comets = toggle(L.t("Chercher les comètes sur Internet (cobs.si)",
                "Look for comets online (cobs.si)"), Config.COMETS_ON, false);
        text(L.t("Envoie à cobs.si votre position arrondie au degré, une fois par jour.",
                "Sends your location, rounded to the degree, to cobs.si once a day."), 13);
        cometText = text("", 15);
        Button update = new Button(this);
        update.setText(L.t("Actualiser les comètes", "Refresh comets"));
        update.setOnClickListener(v -> fetchComets());
        page.addView(update);
        showComets();
        comets.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(Config.COMETS_ON, checked).apply();
            if (checked) fetchComets();
            else showComets();
            send();
        });
        sendOnChange(toggle(L.t("Icône des événements à côté de la lune", "Event icon next to the moon"), Config.EVENTS, true),
                Config.EVENTS);

        long[] eclipse = Sky.nextVisibleEclipse(now);
        text(L.t("\nLune rouge", "\nRed moon"), 18);
        text(eclipse == null ? L.t("Aucune éclipse totale connue.", "No known total eclipse.")
                : L.t("Prochaine éclipse totale visible : ", "Next visible total eclipse: ")
                + format(L.t("d MMMM yyyy, 'de' HH:mm", "d MMMM yyyy, 'from' HH:mm"), eclipse[0])
                + format(L.t(" 'à' HH:mm", " 'to' HH:mm"), eclipse[1]), 15);
        Button preview = new Button(this);
        preview.setText(L.t("Aperçu lune rouge (30 s)", "Red moon preview (30 s)"));
        preview.setOnClickListener(v -> {
            redUntil = System.currentTimeMillis() + 30000;
            send();
            redraw();
            page.postDelayed(this::redraw, 30100);
        });
        page.addView(preview);

        if (texture != null) {
            calendar = new CalendarView(this, texture, Sky.south(), tint(), appStyle());
            LinearLayout header = new LinearLayout(this);
            header.setPadding(0, pad, 0, pad / 2);
            TextView title = new TextView(this);
            title.setTextSize(19);
            title.setGravity(Gravity.CENTER);
            Runnable name = () -> title.setText(new SimpleDateFormat("LLLL yyyy", L.locale())
                    .format(calendar.month().getTime()));
            Button previous = new Button(this);
            previous.setText("‹");
            previous.setOnClickListener(v -> { calendar.move(-1); name.run(); });
            Button following = new Button(this);
            following.setText("›");
            following.setOnClickListener(v -> { calendar.move(1); name.run(); });
            name.run();
            header.addView(previous, new LinearLayout.LayoutParams(dp(56), -2));
            header.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
            header.addView(following, new LinearLayout.LayoutParams(dp(56), -2));
            page.addView(header);
            page.addView(calendar, new LinearLayout.LayoutParams(-1, -2));
        }

        text(L.t("\nRéglages", "\nSettings"), 22);
        text("\nLangue / Language", 18);
        RadioGroup languages = new RadioGroup(this);
        languages.setSaveFromParentEnabled(false);
        String[] choices = {"Français", "English"};
        for (int i = 0; i < 2; i++) {
            RadioButton button = new RadioButton(this);
            button.setText(choices[i]);
            button.setId(200 + i);
            languages.addView(button);
        }
        languages.check(L.en ? 201 : 200);
        languages.setOnCheckedChangeListener((g, id) -> {
            L.en = id == 201;
            prefs.edit().putBoolean(Config.ENGLISH, L.en).putLong(Config.COMETS_TIME, 0)
                    .remove(Config.COMETS).apply();
            send();
            recreate();
        });
        page.addView(languages);
        text("\nPosition", 18);
        radios(new String[]{L.t("A. À droite de l'heure", "A. Right of the clock"),
                L.t("B. Au centre (sous la caméra)", "B. Centre (under the camera)"),
                L.t("C. À côté des icônes système", "C. Next to the system icons"),
                L.t("D. À gauche du pourcentage de batterie", "D. Left of the battery percentage"),
                L.t("E. À droite du pourcentage de batterie", "E. Right of the battery percentage")},
                Config.POSITION, 0);
        text(L.t("\nStyle de la lune", "\nMoon style"), 18);
        radios(new String[]{L.t("Simple (couleur de l'heure)", "Simple (clock colour)"),
                L.t("A. Actuelle", "A. Classic"), L.t("B. Photo lumineuse", "B. Bright photo"),
                L.t("C. Dessin épuré", "C. Clean drawing")}, Config.STYLE, 0);
        text(L.t("\nTeinte (styles A, B et C)", "\nTint (styles A, B and C)"), 18);
        radios(new String[]{L.t("Argent", "Silver"), L.t("Ivoire", "Ivory"), L.t("Dorée", "Golden")}, Config.TINT, Config.DEFAULT_TINT);

        slider(L.t("Taille", "Size"), 8, 28, prefs.getInt(Config.SIZE, Config.DEFAULT_SIZE),
                v -> save(Config.SIZE, v));
        slider(L.t("Décalage horizontal", "Horizontal offset"), -60, 60, prefs.getInt(Config.OFFSET, 0),
                v -> save(Config.OFFSET, v));

        text(L.t("\nApparence selon le ciel (barre d'état)", "\nSky appearance (status bar)"), 18);
        radios(new String[]{
                L.t("Naturelle : pâle, puis orangée, puis blanche", "Natural: faint, then orange, then white"),
                L.t("Simple : pâle sous l'horizon", "Simple: faint below the horizon"),
                L.t("Fixe : toujours pleine", "Fixed: always full")}, Config.SKY, Look.sky(prefs));
        look(L.t("Animations (la nuit)", "Animations (at night)"), Config.ANIM, true);
        look(L.t("Petites étoiles", "Tiny stars"), Config.SPARKS, true);
        look("Halo", Config.HALO, false);
        text(L.t("Le jour, rien ne bouge. Dans la barre d'état, quelques secondes à l'allumage de l'écran.",
                "Nothing moves by day. In the status bar, a few seconds when the screen turns on."), 13);
        sendOnChange(toggle(L.t("Lune en haut de l'écran verrouillé", "Moon at the top of the lock screen"), Config.LOCK_TOP, true),
                Config.LOCK_TOP);

        Button apply = new Button(this);
        apply.setText(L.t("Appliquer", "Apply"));
        apply.setOnClickListener(v -> send());
        page.addView(apply);

        Button restart = new Button(this);
        restart.setText(L.t("Redémarrer l'interface", "Restart System UI"));
        restart.setOnClickListener(v -> restartSystemUi());
        page.addView(restart);

        Button report = new Button(this);
        report.setText(L.t("Partager le journal de débogage", "Share the debug log"));
        report.setOnClickListener(v -> new Thread(() -> {
            String log = Report.build(getApplicationContext());
            runOnUiThread(() -> startActivity(android.content.Intent.createChooser(
                    new android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, log), "Volana")));
        }).start());
        page.addView(report);
        text(L.t("Modèle, version d'Android et journal de Volana. Jamais votre position.",
                "Model, Android version and Volana log. Never your location."), 13);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(0xFF090B14);
        scroll.addView(page);
        setContentView(scroll);

        Widgets.update(this);
        Notice.update(this);
        FetchJob.schedule(this);
        if (prefs.getBoolean(Config.COMETS_ON, false)
                && now - prefs.getLong(Config.COMETS_TIME, 0) > 12 * 3600000L) {
            fetchComets();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        checkModule();
    }

    /** Avertissement caché tant que le module répond. */
    private TextView warning() {
        TextView view = text("", 15);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        view.setVisibility(android.view.View.GONE);
        return view;
    }

    /** Sans root, l'absence du module est normale : une simple ligne grise suffit. */
    private void showWarning() {
        inactive.setVisibility(moduleActive ? android.view.View.GONE : android.view.View.VISIBLE);
        if (prefs.getBoolean(Config.NOTICE, false)) {
            inactive.setBackground(null);
            inactive.setTextColor(0xFF969EB4);
            inactive.setText(L.t("Module non actif (normal sans root) : la lune est dans la notification.",
                    "Module not active (normal without root): the moon is in the notification."));
            return;
        }
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF3A2410);
        shape.setStroke(dp(1), 0xFFFFD68C);
        shape.setCornerRadius(dp(16));
        inactive.setBackground(shape);
        inactive.setTextColor(0xFFFFE7BC);
        inactive.setText(L.t("⚠ Module non actif : la lune ne peut pas s'afficher dans la barre d'état.\n\n"
                + "Avec root :\n1. Ouvrez LSPosed (Vector).\n2. Activez le module Volana.\n"
                + "3. Cochez « Interface système ».\n4. Redémarrez le téléphone.\n\n"
                + "Sans root : activez « Lune en notification » ci-dessous.",
                "⚠ Module not active: the moon cannot show in the status bar.\n\n"
                + "With root:\n1. Open LSPosed (Vector).\n2. Enable the Volana module.\n"
                + "3. Tick “System UI”.\n4. Reboot the phone.\n\n"
                + "Without root: turn on “Moon as a notification” below."));
    }

    /** Seul le module, chargé dans l'interface système, répond à cette question. */
    private void checkModule() {
        sendOrderedBroadcast(new android.content.Intent(Config.PING).setPackage("com.android.systemui"),
                null, new android.content.BroadcastReceiver() {
                    @Override public void onReceive(android.content.Context c, android.content.Intent i) {
                        moduleActive = getResultCode() == RESULT_OK;
                        showWarning();
                    }
                }, null, RESULT_CANCELED, null, null);
    }

    private void showPlace() {
        placeText.setText(Place.chosen(prefs) ? Place.label() : L.t(
                "Position par défaut (Antananarivo). Choisissez la vôtre.",
                "Default location (Antananarivo). Choose yours."));
    }

    private void locate() {
        if (!Locator.allowed(this)) {
            requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION}, 1);
            return;
        }
        placeText.setText(L.t("Recherche de la position (jusqu'à 2 minutes)…",
                "Looking for your location (up to 2 minutes)…"));
        Locator.find(this, (location, status) -> {
            if (isDestroyed()) return;
            if (location == null) {
                showPlace();
                toast(status == Locator.OFF
                        ? L.t("La localisation est désactivée dans Android : activez-la.",
                        "Location is turned off in Android: turn it on.")
                        : L.t("Pas de signal. Essayez dehors ou saisissez votre position.",
                        "No signal. Try outdoors or type your location in."));
                return;
            }
            if (status == Locator.LAST_KNOWN) {
                toast(L.t("Pas de signal : dernière position connue utilisée.",
                        "No signal: using the last known location."));
            }
            usePlace(location.getLatitude(), location.getLongitude());
        });
    }

    private void setNotice(boolean on) {
        prefs.edit().putBoolean(Config.NOTICE, on).apply();
        Notice.update(this);
        showWarning();
        if (on && !getSystemService(android.app.NotificationManager.class)
                .areNotificationsEnabled()) {
            toast(L.t("Les notifications de Volana sont désactivées dans Android : activez-les.",
                    "Volana notifications are turned off in Android: turn them on."));
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == NOTIFY) {
            if (results.length > 0
                    && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                setNotice(true);
            } else {
                noticeSwitch.setChecked(false);
                toast(L.t("Autorisation refusée : autorisez les notifications dans les réglages d'Android.",
                        "Permission denied: allow notifications in Android settings."));
            }
            return;
        }
        if (Locator.allowed(this)) locate();
        else toast(L.t("Autorisation refusée : autorisez la position dans les réglages d'Android, ou saisissez-la.",
                "Permission denied: allow location in Android settings, or type it in."));
    }

    private void typePlace() {
        EditText lat = coordinate(L.t("Latitude (sud : -18.9)", "Latitude (south: -18.9)"));
        EditText lon = coordinate(L.t("Longitude (ouest : -74.0)", "Longitude (west: -74.0)"));
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), 0, dp(20), 0);
        fields.addView(lat);
        fields.addView(lon);
        new android.app.AlertDialog.Builder(this)
                .setTitle(L.t("Ma position", "My location"))
                .setView(fields)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        double a = Double.parseDouble(lat.getText().toString().trim().replace(',', '.'));
                        double o = Double.parseDouble(lon.getText().toString().trim().replace(',', '.'));
                        if (Math.abs(a) > 90 || Math.abs(o) > 180) throw new NumberFormatException();
                        usePlace(a, o);
                    } catch (NumberFormatException e) {
                        toast(L.t("Coordonnées invalides.", "Invalid coordinates."));
                    }
                })
                .show();
    }

    private EditText coordinate(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        return field;
    }

    private void usePlace(double lat, double lon) {
        Place.save(prefs, lat, lon);
        send();
        recreate();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void fetchComets() {
        if (!prefs.getBoolean(Config.COMETS_ON, false)) return;
        cometText.setText(L.t("Recherche des comètes…", "Looking for comets…"));
        new Thread(() -> {
            Comets.fetch(getApplicationContext());
            runOnUiThread(this::showComets);
        }).start();
    }

    private void showComets() {
        if (!prefs.getBoolean(Config.COMETS_ON, false)) {
            cometText.setText("");
            return;
        }
        String error = prefs.getString(Config.COMETS_ERROR, null);
        long time = prefs.getLong(Config.COMETS_TIME, 0);
        String list = prefs.getString(Config.COMETS, "");
        String value = time == 0 ? L.t("Pas encore vérifié.", "Not checked yet.") : (list.isEmpty()
                ? L.t("Aucune comète assez brillante en ce moment.", "No bright enough comet right now.")
                : list) + L.t("\n\nVérifié le ", "\n\nChecked on ")
                + format(L.t("d MMMM 'à' HH:mm", "d MMMM 'at' HH:mm"), time) + " (source: cobs.si)";
        if (error != null) {
            value += L.t("\nDernière vérification impossible : ", "\nLast check failed: ") + error;
        }
        cometText.setText(value);
    }

    private void eventRow(int type, String value) {
        TextView row = new TextView(this);
        row.setText(value);
        row.setTextSize(15);
        row.setPadding(0, dp(6), 0, dp(6));
        int side = dp(26);
        Bitmap image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        EventIcons.draw(new android.graphics.Canvas(image),
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), type, 0, 0, side);
        row.setCompoundDrawablesWithIntrinsicBounds(
                new android.graphics.drawable.BitmapDrawable(getResources(), image), null, null, null);
        row.setCompoundDrawablePadding(dp(12));
        row.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(row);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }


    private int tint() { return prefs.getInt(Config.TINT, Config.DEFAULT_TINT); }

    /** L'appli montre toujours une lune en couleur. */
    private int appStyle() {
        int style = prefs.getInt(Config.STYLE, 0);
        return style > 0 ? style : MoonPixels.BRIGHT;
    }

    private static String format(String pattern, long time) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, L.locale());
        format.setTimeZone(Sky.ZONE);
        return format.format(new Date(time));
    }

    private LinearLayout card(String name, long[] times) {
        LinearLayout card = new LinearLayout(this);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF101424);
        shape.setCornerRadius(dp(16));
        card.setBackground(shape);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(name);
        title.setTextSize(18);
        card.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        String[] labels = {L.t("Lever", "Rise"), L.t("Coucher", "Set")};
        for (int i = 0; i < 2; i++) {
            TextView value = new TextView(this);
            value.setText(labels[i] + "\n" + (times[i] < 0 ? "—" : format("HH:mm", times[i])));
            value.setTextSize(19);
            value.setGravity(Gravity.CENTER);
            card.addView(value, new LinearLayout.LayoutParams(dp(90), -2));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        card.setLayoutParams(lp);
        return card;
    }

    private void radios(String[] labels, String key, int fallback) {
        RadioGroup group = new RadioGroup(this);
        // Ne pas restaurer l'état au changement de langue : les numéros se répètent d'un groupe
        // à l'autre et les réglages se modifiaient tout seuls.
        group.setSaveFromParentEnabled(false);
        for (int i = 0; i < labels.length; i++) {
            RadioButton button = new RadioButton(this);
            button.setText(labels[i]);
            button.setId(100 + i);
            group.addView(button);
        }
        group.check(100 + prefs.getInt(key, fallback));
        group.setOnCheckedChangeListener((g, id) -> {
            save(key, id - 100);
            if (hero != null) hero.options(prefs);
            redraw();
        });
        page.addView(group);
    }

    private Switch toggle(String label, String key, boolean fallback) {
        Switch button = new Switch(this);
        button.setText(label);
        button.setTextSize(16);
        button.setPadding(0, dp(8), 0, dp(8));
        button.setChecked(prefs.getBoolean(key, fallback));
        page.addView(button);
        return button;
    }

    private void look(String label, String key, boolean fallback) {
        toggle(label, key, fallback).setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            send();
            if (hero != null) hero.options(prefs);
        });
    }

    private void sendOnChange(Switch button, String key) {
        button.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            send();
        });
    }

    private void redraw() {
        boolean red = System.currentTimeMillis() < redUntil;
        if (hero != null) hero.update(Sky.south(), tint(), appStyle(), red);
        if (calendar != null) calendar.update(Sky.south(), tint(), appStyle());
    }

    /** Redémarre uniquement System UI (demande l'accès root). */
    private void restartSystemUi() {
        new Thread(() -> {
            int code;
            try {
                code = Runtime.getRuntime()
                        .exec(new String[]{"su", "-c", "killall com.android.systemui"})
                        .waitFor();
            } catch (Exception e) {
                code = -1;
            }
            if (code != 0) runOnUiThread(() -> Toast.makeText(this,
                    L.t("Échec : autorise l'accès root pour Volana", "Failed: allow root access for Volana"), Toast.LENGTH_LONG).show());
        }).start();
    }

    private void centered(String value, int size, int color) {
        TextView view = text(value, size);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        view.setTextColor(color);
    }

    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        page.addView(view);
        return view;
    }

    private void slider(String label, int min, int max, int value, IntConsumer onChange) {
        TextView title = text("\n" + label + " : " + value, 18);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                title.setText("\n" + label + " : " + v);
                if (user) onChange.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        page.addView(bar);
    }

    private void save(String key, int value) {
        prefs.edit().putInt(key, value).apply();
        send();
    }

    private void send() {
        Config.send(this, redUntil);
    }
}
