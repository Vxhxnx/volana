package io.github.vxhxnx.volana;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;

public class SettingsActivity extends ScreenActivity {
    private static final int LOOK = 11, AGENDA_NOTES = 12, NOTIFICATIONS = 13, LANGUAGE = 14,
            HELP = 15, ABSENT = 16, ABOUT = 17;
    private static final int NOTIFY = 2, AGENDA = 3, EXPORT = 4, IMPORT = 5;

    private HeroView hero;
    private NotesPanel notes;
    private Switch agendaSwitch;
    private long redUntil;
    private TextView cometText;
    private TextView weatherText;
    private TextView placeText;
    private TextView inactive;
    private boolean moduleActive;
    /** Waiting for the notification permission. */
    private Switch asking;
    private Runnable granted;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(Config.PREFS, MODE_PRIVATE);
        L.en = prefs.getBoolean(Config.ENGLISH, false);
        Place.load(prefs);
        theme();
        frame = new android.widget.FrameLayout(this);
        screens.clear();
        rules.clear();
        outer.clear();

        long now = System.currentTimeMillis();
        double p = Moon.phase(now);
        long full = Moon.nextFull(now);
        Calendar midnight = Calendar.getInstance(Sky.ZONE);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);

        // Home: the moon, the place, then the calendar.
        newScreen(HOME, "Volana");
        inactive = warning();
        Bitmap texture = null;
        try {
            texture = MoonView.loadTexture(this);
        } catch (java.io.IOException e) {
            text(L.t("Image indisponible", "Image unavailable"), 14);
        }
        LinearLayout home = page;
        group(null, HERO, 30);
        if (texture != null) {
            hero = new HeroView(this, texture, Sky.south(), tint(), appStyle());
            hero.options(prefs);
            page.addView(hero, new LinearLayout.LayoutParams(-1, dp(240)));
        }
        centered(format("EEEE d MMMM", now), 14, 0xFFC6CFF0);
        centered(Moon.name(p), 24, 0xFFFFFFFF);
        centered(Math.round(Moon.illumination(p) * 100) + L.t(" % éclairée", " % lit"), 15, 0xFFEBEEF8);
        centered(L.t("Prochaine pleine lune : ", "Next full moon: ")
                + (full < 0 ? "-" : format(L.t("d MMMM 'vers' HH:mm", "d MMMM 'around' HH:mm"), full)),
                13, 0xFFFFE0A8);
        page = home;

        button(page, L.t("Météo et prévisions", "Weather and forecast"),
                () -> startActivity(new android.content.Intent(this, WeatherActivity.class)));
        Switch widgets = toggle(L.t("Météo sur les widgets", "Weather on the widgets"), "", false);
        widgets.setChecked(Forecast.prefs(this).getBoolean(Forecast.WIDGETS, false));
        widgets.setOnCheckedChangeListener((b, checked) -> {
            if (checked) {
                allowForecast(() -> setForecast(Forecast.WIDGETS, true),
                        () -> widgets.setChecked(false));
            } else {
                setForecast(Forecast.WIDGETS, false);
            }
        });
        slider(L.t("Fond des widgets (0 = transparent, 10 = noir)",
                "Widget background (0 = transparent, 10 = black)"), 0, 10,
                prefs.getInt(Config.WIDGET_BACK, 9), v -> {
            prefs.edit().putInt(Config.WIDGET_BACK, v).apply();
            Widgets.update(this);
        });

        // Rise and set times.
        riseSetCard(L.t("Lune", "Moon"), Sky.riseSet(midnight.getTimeInMillis(), true));
        Switch sun = toggle(L.t("Afficher le soleil", "Show the sun"), Config.SUN, false);
        page = home;
        View sunCard = riseSetCard(L.t("Soleil", "Sun"),
                Sky.riseSet(midnight.getTimeInMillis(), false));
        sunCard.setVisibility(sun.isChecked() ? View.VISIBLE : View.GONE);
        sun.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(Config.SUN, checked).apply();
            sunCard.setVisibility(checked ? View.VISIBLE : View.GONE);
        });
        page = home;

        group(null, 0xFF000000, 18);
        placeText = text("", 15);
        showPlace();
        button(page, L.t("Utiliser ma position (GPS)", "Use my location (GPS)"), this::locate);
        button(page, L.t("Saisir ma position", "Enter my location"), this::typePlace);
        page = home;

        notes = new NotesPanel(this);
        if (texture != null) {
            group(null, BLOCK, 18);
            notes.build(texture, Sky.south(), tint(), appStyle());
            page = home;
        }

        // Sky: events, comets, red moon.
        newScreen(SKY, L.t("Ciel", "Sky"));
        LinearLayout sky = page;
        group(L.t("Prochains événements", "Upcoming events"), BLOCK, 18);
        long tonight = Events.upcoming(now);
        int listed = 0;
        String last = "";
        for (long night = tonight; night < tonight + 400 && listed < 8; night++) {
            int type = Events.of(night);
            String name = type == Events.NONE ? "" : Events.name(night, type);
            // A planetary encounter lasts several nights: a single line.
            boolean repeated = name.equals(last);
            last = name;
            if (type == Events.NONE || repeated) continue;
            listed++;
            String when = type == Events.SOLAR || type == Events.SEASON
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
        page = sky;

        group(L.t("Comètes", "Comets"), BLOCK, 18);
        Switch comets = toggle(L.t("Chercher les comètes sur Internet (cobs.si)",
                "Look for comets online (cobs.si)"), Config.COMETS_ON, false);
        note(L.t("Envoie à cobs.si votre position arrondie au degré, une fois par jour.",
                "Sends your location, rounded to the degree, to cobs.si once a day."));
        cometText = text("", 15);
        begin(null, () -> prefs.getBoolean(Config.COMETS_ON, false));
        button(page, L.t("Actualiser les comètes", "Refresh comets"), this::fetchComets);
        end();
        showComets();
        comets.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(Config.COMETS_ON, checked).apply();
            if (checked) fetchComets();
            else showComets();
            send();
        });
        page = sky;

        long[] eclipse = Sky.nextVisibleEclipse(now);
        group(L.t("Lune rouge", "Red moon"), BLOCK, 18);
        text(eclipse == null ? L.t("Aucune éclipse totale connue.", "No known total eclipse.")
                : L.t("Prochaine éclipse totale visible : ", "Next visible total eclipse: ")
                + format(L.t("d MMMM yyyy, 'de' HH:mm", "d MMMM yyyy, 'from' HH:mm"), eclipse[0])
                + format(L.t(" 'à' HH:mm", " 'to' HH:mm"), eclipse[1]), 15);
        button(page, L.t("Aperçu lune rouge (30 s)", "Red moon preview (30 s)"), () -> {
            redUntil = System.currentTimeMillis() + 30000;
            prefs.edit().putLong(Config.RED_UNTIL, redUntil).apply();
            send();
            redraw();
            frame.postDelayed(this::redraw, 30100);
            toast(L.t("Regarde la barre d'état ou l'accueil pendant 30 secondes.",
                    "Look at the status bar or the home tab for 30 seconds."));
        });

        // Settings, by category.
        newScreen(SETTINGS, L.t("Réglages", "Settings"));
        header(L.t("Lune", "Moon"));
        row(L.t("Barre d'état", "Status bar"), L.t("Position, taille, écran verrouillé",
                "Position, size, lock screen"), BAR, true, false);
        row(L.t("Apparence", "Appearance"), L.t("Style, teinte, halo, étoiles",
                "Style, tint, halo, stars"), LOOK, false, false);
        row(L.t("Lune absente", "Moon not up"), L.t("Horizon, ciel, météo, soleil",
                "Horizon, sky, weather, sun"), ABSENT, false, true);
        header(L.t("Mes données", "My data"));
        row(L.t("Agenda et notes", "Calendar and notes"), L.t("Calendrier Volana, export, import",
                "Volana calendar, export, import"), AGENDA_NOTES, true, false);
        row("Notifications", L.t("Lune du jour, lever, sans root",
                "Moon of the day, moonrise, no root"), NOTIFICATIONS, false, true);
        header(L.t("Application", "App"));
        row("Langue / Language", L.en ? "English" : "Français", LANGUAGE, true, false);
        row(L.t("Aide", "Help"), L.t("Redémarrer l'interface, journal",
                "Restart System UI, debug log"), HELP, false, false);
        row(L.t("À propos", "About"), L.t("Auteur, licence, vie privée",
                "Author, licence, privacy"), ABOUT, false, true);

        newScreen(BAR, "‹  " + L.t("Barre d'état", "Status bar"));
        LinearLayout sub = page;
        group("Position", BLOCK, 18);
        radios(new String[]{L.t("A. À droite de l'heure", "A. Right of the clock"),
                L.t("B. Au centre (sous la caméra)", "B. Centre (under the camera)"),
                L.t("C. À côté des icônes système", "C. Next to the system icons"),
                L.t("D. À gauche du pourcentage de batterie", "D. Left of the battery percentage"),
                L.t("E. À droite du pourcentage de batterie", "E. Right of the battery percentage")},
                Config.POSITION, 0);
        page = sub;
        group(null, BLOCK, 18);
        slider(L.t("Taille", "Size"), 8, 28, prefs.getInt(Config.SIZE, Config.DEFAULT_SIZE),
                v -> save(Config.SIZE, v));
        slider(L.t("Décalage horizontal", "Horizontal offset"), -60, 60, prefs.getInt(Config.OFFSET, 0),
                v -> save(Config.OFFSET, v));
        page = sub;
        group(null, BLOCK, 18);
        sendOnChange(toggle(L.t("Lune en haut de l'écran verrouillé", "Moon at the top of the lock screen"),
                Config.LOCK_TOP, true), Config.LOCK_TOP);
        note(L.t("Elle suit la position choisie ci-dessus.",
                "It follows the position chosen above."));
        sendOnChange(toggle(L.t("Icône des événements à côté de la lune", "Event icon next to the moon"),
                Config.EVENTS, true), Config.EVENTS);
        Switch tap = toggle(L.t("Toucher l'icône : voir la météo (module)",
                "Tap the icon: show the weather (module)"), "", false);
        tap.setChecked(prefs.getBoolean(Config.TAP, false));
        tap.setOnCheckedChangeListener((b, checked) -> {
            Runnable apply = () -> {
                prefs.edit().putBoolean(Config.TAP, tap.isChecked()).apply();
                send();
            };
            if (checked) allowForecast(apply, () -> tap.setChecked(false));
            else apply.run();
        });
        begin(L.t("Demande « Toucher l'icône » et « Lune en haut de l'écran verrouillé ».",
                "Needs “Tap the icon” and “Moon at the top of the lock screen”."),
                () -> module() && prefs.getBoolean(Config.TAP, false)
                        && prefs.getBoolean(Config.LOCK_TOP, true));
        sendOnChange(toggle(L.t("Aussi sur l'écran verrouillé",
                "Also on the lock screen"), Config.TAP_LOCK, false), Config.TAP_LOCK);
        end();
        page = sub;
        group(L.t("Lever et coucher du soleil", "Sunrise and sunset"), BLOCK, 18);
        look(L.t("Animation au lever", "Sunrise animation"), Config.SUNRISE, false);
        look(L.t("Animation au coucher", "Sunset animation"), Config.SUNSET, false);
        note(L.t("Quelques secondes à l'allumage de l'écran, dans le quart d'heure autour.",
                "A few seconds when the screen turns on, within a quarter of an hour."));
        button(page, L.t("Aperçu du lever", "Sunrise preview"), () -> previewSun(false));
        button(page, L.t("Aperçu du coucher", "Sunset preview"), () -> previewSun(true));
        wholeScreen(sub, L.t("Module non actif : ces réglages demandent le module (root).",
                "Module not active: these settings need the module (root)."), this::module);

        newScreen(LOOK, "‹  " + L.t("Apparence", "Appearance"));
        sub = page;
        group(L.t("Fond de l'application", "App background"), BLOCK, 18);
        choices(new String[]{L.t("Actuel", "Current"), L.t("Noir total", "Pure black")},
                prefs.getInt(Config.BLACK, 0)).setOnCheckedChangeListener((g, id) -> {
            if (id - 100 == prefs.getInt(Config.BLACK, 0)) return;
            prefs.edit().putInt(Config.BLACK, id - 100).apply();
            recreate();
        });
        page = sub;
        group(L.t("Style de la lune", "Moon style"), BLOCK, 18);
        radios(new String[]{L.t("Simple (couleur de l'heure)", "Simple (clock colour)"),
                L.t("A. Actuelle", "A. Classic"), L.t("B. Photo lumineuse", "B. Bright photo"),
                L.t("C. Dessin épuré", "C. Clean drawing")}, Config.STYLE, 0);
        page = sub;
        group(L.t("Teinte (styles A, B et C)", "Tint (styles A, B and C)"), BLOCK, 18);
        radios(new String[]{L.t("Argent", "Silver"), L.t("Ivoire", "Ivory"), L.t("Dorée", "Golden")},
                Config.TINT, Config.DEFAULT_TINT);
        page = sub;
        group(L.t("Apparence selon le ciel", "Sky appearance"), BLOCK, 18);
        radios(new String[]{
                L.t("Naturelle : pâle, puis orangée, puis blanche", "Natural: faint, then orange, then white"),
                L.t("Simple : pâle sous l'horizon", "Simple: faint below the horizon"),
                L.t("Fixe : toujours pleine", "Fixed: always full")}, Config.SKY, Look.sky(prefs));
        note(L.t("Dans l'appli, seule la teinte orangée s'applique.",
                "In the app, only the orange tint applies."));
        page = sub;
        group(L.t("Effets", "Effects"), BLOCK, 18);
        look(L.t("Animations (la nuit)", "Animations (at night)"), Config.ANIM, true);
        begin(L.t("Demande les animations.", "Needs the animations."),
                () -> prefs.getBoolean(Config.ANIM, true));
        look(L.t("Petites étoiles", "Tiny stars"), Config.SPARKS, true);
        end();
        begin(L.t("Demande les animations et les petites étoiles.",
                "Needs the animations and the tiny stars."),
                () -> prefs.getBoolean(Config.ANIM, true) && prefs.getBoolean(Config.SPARKS, true));
        note(L.t("Taille des petites étoiles", "Tiny star size"));
        radios(new String[]{L.t("Très petites", "Very small"), L.t("Petites", "Small"),
                L.t("Moyennes", "Medium")}, Config.SPARK_SIZE, 0);
        end();
        look("Halo", Config.HALO, false);
        note(L.t("Le jour, rien ne bouge. Dans la barre d'état, quelques secondes à l'allumage de l'écran.",
                "Nothing moves by day. In the status bar, a few seconds when the screen turns on."));

        newScreen(AGENDA_NOTES, "‹  " + L.t("Agenda et notes", "Calendar and notes"));
        sub = page;
        group(null, BLOCK, 18);
        agendaSwitch = toggle(L.t("Calendrier Volana dans mon agenda",
                "Volana calendar in my agenda"), Config.AGENDA, false);
        agendaSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (checked && !Agenda.allowed(this)) {
                requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR,
                        android.Manifest.permission.WRITE_CALENDAR}, AGENDA);
                return;
            }
            setAgenda(checked);
        });
        note(L.t("Phases et événements d'un an, dans un calendrier à part.",
                "A year of phases and events, in a separate calendar."));
        page = sub;
        group(L.t("Mes notes", "My notes"), BLOCK, 18);
        button(page, L.t("Exporter mes notes", "Export my notes"), () -> startActivityForResult(
                new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(android.content.Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(android.content.Intent.EXTRA_TITLE, "volana-notes.json"), EXPORT));
        button(page, L.t("Importer des notes", "Import notes"), () -> startActivityForResult(
                new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(android.content.Intent.CATEGORY_OPENABLE)
                        .setType("*/*"), IMPORT));

        notificationsScreen();
        absentScreen();
        aboutScreen();

        newScreen(LANGUAGE, "‹  Langue / Language");
        group(null, BLOCK, 18);
        RadioGroup languages = new RadioGroup(this);
        languages.setSaveFromParentEnabled(false);
        String[] choices = {"Français", "English"};
        for (int i = 0; i < 2; i++) {
            RadioButton button = radio(choices[i], 200 + i);
            languages.addView(button);
        }
        languages.check(L.en ? 201 : 200);
        languages.setOnCheckedChangeListener((g, id) -> {
            L.en = id == 201;
            prefs.edit().putBoolean(Config.ENGLISH, L.en).putLong(Config.COMETS_TIME, 0)
                    .putLong(Config.AGENDA_TIME, 0)
                    .remove(Config.COMETS).apply();
            send();
            recreate();
        });
        page.addView(languages);

        newScreen(HELP, "‹  " + L.t("Aide", "Help"));
        sub = page;
        group(null, BLOCK, 18);
        button(page, L.t("Appliquer les réglages", "Apply settings"), this::send);
        button(page, L.t("Redémarrer l'interface", "Restart System UI"), this::restartSystemUi);
        page = sub;
        group(null, BLOCK, 18);
        button(page, L.t("Partager le journal de débogage", "Share the debug log"),
                () -> new Thread(() -> {
                    String log = Report.build(getApplicationContext());
                    runOnUiThread(() -> startActivity(android.content.Intent.createChooser(
                            new android.content.Intent(android.content.Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(android.content.Intent.EXTRA_TEXT, log), "Volana")));
                }).start());
        note(L.t("Modèle, version d'Android et journal de Volana. Jamais votre position.",
                "Model, Android version and Volana log. Never your location."));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(BACK);
        getWindow().getDecorView().setBackgroundColor(BACK);
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(navigation(), new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        prefs.registerOnSharedPreferenceChangeListener(changed);
        Forecast.prefs(this).registerOnSharedPreferenceChangeListener(changed);
        applyRules();
        show(state == null ? HOME : state.getInt("screen", HOME));

        Widgets.update(this);
        Notice.update(this);
        FetchJob.schedule(this);
        FetchJob.scheduleWeather(this);
        if (Forecast.wanted(this)
                && now - Forecast.prefs(this).getLong(Forecast.TIME, 0) > 1800000L) {
            new Thread(() -> Forecast.refresh(getApplicationContext())).start();
        }
        if (now - prefs.getLong(Config.WEATHER_TIME, 0) > 1800000L) fetchWeather();
        if (now - prefs.getLong(Config.AGENDA_TIME, 0) > 12 * 3600000L) syncAgenda();
        if (prefs.getBoolean(Config.COMETS_ON, false)
                && now - prefs.getLong(Config.COMETS_TIME, 0) > 12 * 3600000L) {
            fetchComets();
        }
    }

    private View riseSetCard(String title, long[] times) {
        group(null, 0xFF101424, 16);
        LinearLayout card = page;
        text(title, 18);
        LinearLayout columns = new LinearLayout(this);
        String[] values = {L.t("Lever", "Rise") + "\n" + clock(times[0]),
                L.t("Coucher", "Set") + "\n" + clock(times[1])};
        for (String value : values) {
            TextView view = new TextView(this);
            view.setText(value);
            view.setTextSize(19);
            view.setTextColor(WHITE);
            view.setGravity(Gravity.CENTER);
            view.setPadding(0, dp(6), 0, dp(6));
            columns.addView(view, new LinearLayout.LayoutParams(0, -2, 1));
        }
        card.addView(columns);
        return card;
    }

    private String clock(long time) {
        return time < 0 ? "—" : format("HH:mm", time);
    }

    private void notificationsScreen() {
        newScreen(NOTIFICATIONS, "‹  Notifications");
        LinearLayout sub = page;
        group(null, BLOCK, 18);
        Switch daily = toggle(L.t("La lune du jour", "Moon of the day"), Config.DAILY, false);
        note(L.t("Une notification par jour, qu'on peut effacer. Elle peut avoir un peu de retard.",
                "One notification a day, can be swiped away. It may be a little late."));
        begin(null, () -> prefs.getBoolean(Config.DAILY, false));
        Button[] time = new Button[1];
        time[0] = pill(dailyTime(), () -> new android.app.TimePickerDialog(this, (picker, h, m) -> {
            prefs.edit().putInt(Config.DAILY_HOUR, h).putInt(Config.DAILY_MINUTE, m).apply();
            time[0].setText(dailyTime());
            startDaily(prefs.getBoolean(Config.DAILY, false));
        }, prefs.getInt(Config.DAILY_HOUR, 18), prefs.getInt(Config.DAILY_MINUTE, 0), true).show());
        page.addView(time[0], new LinearLayout.LayoutParams(-1, dp(46)));
        end();
        notifying(daily, this::startDaily);

        page = sub;
        group(null, BLOCK, 18);
        Switch rise = toggle(L.t("Me prévenir au lever de la lune",
                "Tell me when the moon rises"), Config.MOONRISE, false);
        note(L.t("Une notification silencieuse.", "A silent notification."));
        notifying(rise, on -> {
            prefs.edit().putBoolean(Config.MOONRISE, on)
                    .putLong(Config.MOONRISE_SENT, System.currentTimeMillis() - 600000L).apply();
            Notice.update(this);
        });

        page = sub;
        group(L.t("Notification permanente", "Permanent notification"), BLOCK, 18);
        RadioGroup pinned = choices(new String[]{L.t("Aucune", "None"),
                L.t("Météo par heure", "Hourly weather"),
                L.t("Lune (aussi sans root)", "Moon (also without root)")}, pinnedChoice());
        note(L.t("La météo se met à jour toute seule, parfois avec un peu de retard. Android "
                + "permet parfois de la balayer : elle revient à la mise à jour suivante.",
                "The weather updates by itself, sometimes a little late. Android may let you "
                + "swipe it away: it comes back at the next update."));
        pinned.setOnCheckedChangeListener((radioGroup, id) -> {
            int choice = id - 100;
            Runnable apply = () -> {
                prefs.edit().putBoolean(Config.NOTICE, choice == 2).apply();
                setForecast(Forecast.PINNED, choice == 1);
                showWarning();
            };
            if (choice == 0) {
                apply.run();
                return;
            }
            Runnable permitted = choice == 1
                    ? () -> allowForecast(apply, () -> radioGroup.check(100 + pinnedChoice()))
                    : apply;
            if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                asking = null;
                granted = permitted;
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFY);
                return;
            }
            permitted.run();
        });
    }

    private int pinnedChoice() {
        return Forecast.prefs(this).getBoolean(Forecast.PINNED, false) ? 1
                : prefs.getBoolean(Config.NOTICE, false) ? 2 : 0;
    }

    /** Asks once before the position is sent for the forecast. */
    private void allowForecast(Runnable yes, Runnable no) {
        if (Forecast.prefs(this).getBoolean(Forecast.ALLOWED, false)
                || prefs.getInt(Config.ABSENT, 0) == SkyState.MODE_WEATHER) {
            yes.run();
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(L.t("Afficher la météo ?", "Show the weather?"))
                .setMessage(L.t("Il faut une connexion Internet. Votre position, arrondie à environ "
                        + "10 km, est envoyée au service Open-Meteo. Vous pouvez la désactiver à "
                        + "tout moment.",
                        "An Internet connection is needed. Your location, rounded to about 10 km, "
                        + "is sent to the Open-Meteo service. You can turn it off at any time."))
                .setNegativeButton(L.t("Non merci", "No thanks"), (d, w) -> no.run())
                .setPositiveButton(L.t("Activer", "Turn on"), (d, w) -> {
                    Forecast.prefs(this).edit().putBoolean(Forecast.ALLOWED, true).apply();
                    yes.run();
                })
                .setOnCancelListener(d -> no.run())
                .show();
    }

    /** Turns the weather of the widgets or of the notification on or off. */
    private void setForecast(String key, boolean on) {
        Forecast.prefs(this).edit().putBoolean(key, on).apply();
        FetchJob.scheduleWeather(this);
        send();
        if (on) new Thread(() -> Forecast.refresh(getApplicationContext())).start();
    }

    private String dailyTime() {
        return L.t("Heure : ", "Time: ") + String.format(java.util.Locale.ROOT, "%02d:%02d",
                prefs.getInt(Config.DAILY_HOUR, 18), prefs.getInt(Config.DAILY_MINUTE, 0));
    }

    /** A time already past today starts tomorrow. */
    private void startDaily(boolean on) {
        Calendar time = Calendar.getInstance(Sky.ZONE);
        int today = Notice.day(time);
        time.set(Calendar.HOUR_OF_DAY, prefs.getInt(Config.DAILY_HOUR, 18));
        time.set(Calendar.MINUTE, prefs.getInt(Config.DAILY_MINUTE, 0));
        prefs.edit().putBoolean(Config.DAILY, on).putInt(Config.DAILY_SENT,
                time.getTimeInMillis() <= System.currentTimeMillis() ? today : 0).apply();
        Notice.update(this);
    }

    /** A switch that needs the notification permission. */
    private void notifying(Switch button, java.util.function.Consumer<Boolean> set) {
        button.setOnCheckedChangeListener((b, checked) -> {
            if (checked && android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                asking = button;
                granted = () -> set.accept(true);
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFY);
                return;
            }
            set.accept(checked);
            if (checked && !getSystemService(android.app.NotificationManager.class)
                    .areNotificationsEnabled()) {
                toast(L.t("Les notifications de Volana sont désactivées dans Android : activez-les.",
                        "Volana notifications are turned off in Android: turn them on."));
            }
        });
    }

    private void absentScreen() {
        newScreen(ABSENT, "‹  " + L.t("Lune absente", "Moon not up"));
        LinearLayout sub = page;
        note(L.t("Avec le module (root) : barre d'état et écran verrouillé. "
                + "L'application et les widgets montrent toujours la lune.",
                "With the module (root): status bar and lock screen. "
                + "The app and the widgets always show the moon."));
        group(L.t("Quand la lune n'est pas dans le ciel", "When the moon is not up"), BLOCK, 18);
        begin(L.t("Module non actif : ce choix demande le module (root).",
                "Module not active: this choice needs the module (root)."), this::module);
        RadioGroup modes = choices(new String[]{L.t("La garder visible", "Keep it visible"),
                L.t("Ne rien afficher", "Show nothing"),
                L.t("Un trait d'horizon", "A horizon line"),
                L.t("Ciel vivant : soleil ou étoiles", "Living sky: sun or stars"),
                L.t("La météo (Internet)", "The weather (Internet)")},
                prefs.getInt(Config.ABSENT, 0));
        end();
        begin(L.t("Choisissez autre chose que « La garder visible ».",
                "Choose something else than “Keep it visible”."),
                () -> module() && prefs.getInt(Config.ABSENT, 0) != SkyState.MODE_MOON);
        button(page, L.t("Aperçu « lune absente » (30 s)", "“Moon not up” preview (30 s)"), () -> {
            prefs.edit().putLong(Config.ABSENT_UNTIL, System.currentTimeMillis() + 30000).apply();
            send();
            toast(L.t("Regardez la barre d'état pendant 30 secondes.",
                    "Look at the status bar for 30 seconds."));
        });
        end();

        page = sub;
        group(L.t("Météo", "Weather"), BLOCK, 18);
        begin(L.t("Aucune météo n'est affichée.", "No weather is shown anywhere."),
                () -> weatherInBar() || Forecast.wanted(this));
        note(L.t("Actualiser toutes les :", "Refresh every:"));
        int[] values = {2, 0, 1};
        int saved = prefs.getInt(Config.WEATHER_EVERY, 0);
        RadioGroup every = choices(new String[]{L.t("15 minutes", "15 minutes"),
                L.t("30 minutes", "30 minutes"), L.t("1 heure", "1 hour")},
                saved == 2 ? 0 : saved == 1 ? 2 : 1);
        every.setOnCheckedChangeListener((g, id) -> {
            prefs.edit().putInt(Config.WEATHER_EVERY, values[id - 100]).apply();
            FetchJob.scheduleWeather(this);
            send();
        });
        note(L.t("Avec le module, ce délai est tenu tant que l'écran est allumé. Sans lui, "
                + "Android peut retarder.", "With the module, this delay is kept while the screen "
                + "is on. Without it, Android may be late."));
        weatherText = text("", 14);
        button(page, L.t("Actualiser la météo", "Refresh the weather"), this::fetchWeather);
        end();
        begin(L.t("Ci-dessous : seulement avec « La météo » dans la barre d'état.",
                "Below: only with “The weather” in the status bar."), this::weatherInBar);
        look(L.t("Afficher la température", "Show the temperature"), Config.WEATHER_TEMP, false);
        begin(L.t("Activez la température.", "Turn the temperature on."),
                () -> weatherInBar() && prefs.getBoolean(Config.WEATHER_TEMP, false));
        radios(new String[]{L.t("En haut à droite", "Top right"), L.t("À côté", "Beside")},
                Config.TEMP_PLACE, 0);
        slider(L.t("Taille de la température (1 = minuscule)", "Temperature size (1 = tiny)"), 1, 10,
                prefs.getInt(Config.TEMP_SIZE, Config.DEFAULT_TEMP_SIZE),
                v -> save(Config.TEMP_SIZE, v));
        end();
        note(L.t("Taille de l'icône :", "Icon size:"));
        radios(new String[]{L.t("Petite", "Small"), L.t("Moyenne", "Medium"),
                L.t("Grande", "Large")}, Config.WEATHER_SIZE, 0);
        end();
        note("Weather data by Open-Meteo.com (CC BY 4.0)");
        showWeather();

        modes.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            private void choose(int mode) {
                prefs.edit().putInt(Config.ABSENT, mode).apply();
                send();
                FetchJob.scheduleWeather(SettingsActivity.this);
                if (mode == SkyState.MODE_WEATHER) fetchWeather();
            }

            @Override public void onCheckedChanged(RadioGroup group, int id) {
                int mode = id - 100, before = prefs.getInt(Config.ABSENT, 0);
                if (mode == before) return;
                if (mode != SkyState.MODE_WEATHER) {
                    choose(mode);
                    return;
                }
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(L.t("Afficher la météo ?", "Show the weather?"))
                        .setMessage(L.t("Il faut une connexion Internet. Votre position, arrondie "
                                + "à environ 10 km, est envoyée au service Open-Meteo. Vous pouvez "
                                + "la désactiver à tout moment.",
                                "An Internet connection is needed. Your location, rounded to about "
                                + "10 km, is sent to the Open-Meteo service. You can turn it off "
                                + "at any time."))
                        .setNegativeButton(L.t("Non merci", "No thanks"),
                                (d, w) -> group.check(100 + before))
                        .setPositiveButton(L.t("Activer", "Turn on"), (d, w) -> choose(mode))
                        .setOnCancelListener(d -> group.check(100 + before))
                        .show();
            }
        });

        page = sub;
        begin(L.t("Seulement avec le ciel vivant ou la météo.",
                "Only with the living sky or the weather."), () -> module()
                && (prefs.getInt(Config.ABSENT, 0) == SkyState.MODE_SKY
                || weatherInBar() && prefs.getInt(Config.ICONS, 0) == 0));
        group(L.t("Style du soleil", "Sun style"), BLOCK, 18);
        radios(new String[]{L.t("A. Rayons qui tournent", "A. Turning rays"),
                L.t("B. Halo qui respire", "B. Breathing halo"),
                L.t("C. Rayons qui scintillent", "C. Twinkling rays")}, Config.SUN_STYLE, 0);
        end();
        page = sub;
        begin(L.t("Seulement avec le ciel vivant ou la météo.",
                "Only with the living sky or the weather."), () -> module()
                && (prefs.getInt(Config.ABSENT, 0) == SkyState.MODE_SKY || weatherInBar()));
        group(L.t("Animer le soleil et la météo", "Animate the sun and the weather"), BLOCK, 18);
        radios(new String[]{L.t("Jamais", "Never"),
                L.t("À l'allumage de l'écran", "When the screen turns on"),
                L.t("Toutes les minutes (écran allumé)", "Every minute (screen on)"),
                L.t("En continu (écran allumé)", "Continuously (screen on)")},
                Config.MOTION, 1);
        note(L.t("En continu utilise plus de batterie.", "Continuously uses more battery."));
        end();
        page = sub;
        group(L.t("Icônes météo", "Weather icons"), BLOCK, 18);
        radios(new String[]{"Volana", "Breezy"}, Config.ICONS, 0);
    }

    private void previewSun(boolean set) {
        prefs.edit().putBoolean(Config.SUN_PREVIEW_SET, set)
                .putLong(Config.SUN_PREVIEW_UNTIL, System.currentTimeMillis() + 3000).apply();
        send();
    }

    /** A part of a screen that is greyed out while it has no effect. */
    private static final class Rule {
        View target;
        TextView why;
        java.util.function.BooleanSupplier ok;
    }

    private final java.util.List<Rule> rules = new java.util.ArrayList<>();
    private final java.util.ArrayDeque<LinearLayout> outer = new java.util.ArrayDeque<>();
    private boolean moduleKnown;
    // Kept in a field: the preferences only hold their listeners weakly.
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener changed =
            (p, key) -> runOnUiThread(() -> {
                applyRules();
                if (weatherText != null) showWeather();
            });

    /** False only once the module has not answered. */
    private boolean module() {
        return moduleActive || !moduleKnown;
    }

    private boolean weatherInBar() {
        return module() && prefs.getInt(Config.ABSENT, 0) == SkyState.MODE_WEATHER;
    }

    private Rule rule(View target, String reason, java.util.function.BooleanSupplier ok) {
        Rule rule = new Rule();
        rule.target = target;
        rule.ok = ok;
        if (reason != null) {
            rule.why = new TextView(this);
            rule.why.setText(reason);
            rule.why.setTextSize(12);
            rule.why.setTextColor(0xFFFFD68C);
            rule.why.setPadding(dp(4), dp(8), dp(4), 0);
        }
        rules.add(rule);
        return rule;
    }

    /** What is added until end() depends on the condition. */
    private void begin(String reason, java.util.function.BooleanSupplier ok) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Rule rule = rule(box, reason, ok);
        if (rule.why != null) page.addView(rule.why);
        page.addView(box);
        outer.push(page);
        page = box;
    }

    private void end() {
        page = outer.pop();
    }

    /** The whole screen but its title. */
    private void wholeScreen(LinearLayout screenPage, String reason,
                             java.util.function.BooleanSupplier ok) {
        for (int i = 1; i < screenPage.getChildCount(); i++) {
            Rule rule = rule(screenPage.getChildAt(i), null, ok);
            // Before the rules of its parts, which are applied after.
            rules.remove(rule);
            rules.add(0, rule);
        }
        Rule banner = rule(new View(this), reason, ok);
        screenPage.addView(banner.why, 1);
    }

    private void applyRules() {
        for (Rule rule : rules) {
            boolean ok = rule.ok.getAsBoolean();
            enable(rule.target, ok);
            rule.target.setAlpha(ok ? 1f : 0.4f);
            if (rule.why != null) rule.why.setVisibility(ok ? View.GONE : View.VISIBLE);
        }
    }

    private static void enable(View view, boolean on) {
        view.setEnabled(on);
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) enable(group.getChildAt(i), on);
        }
    }

    private void fetchWeather() {
        if (!weatherInBar() && !Forecast.wanted(this)) return;
        weatherText.setText(L.t("Recherche de la météo…", "Getting the weather…"));
        new Thread(() -> {
            Weather.fetch(getApplicationContext());
            runOnUiThread(this::showWeather);
        }).start();
    }

    private void showWeather() {
        long time = prefs.getLong(Config.WEATHER_TIME, 0);
        String value = time == 0 ? L.t("Pas encore de météo.", "No weather yet.")
                : L.t("Dernière météo : ", "Last weather: ") + prefs.getInt(Config.WEATHER_DEG, 0)
                + "°, " + format("HH:mm", time);
        String error = prefs.getString(Config.WEATHER_ERROR, null);
        if (error != null) value += L.t("\nDernier essai impossible : ", "\nLast try failed: ") + error;
        weatherText.setText(value);
    }

    private void aboutScreen() {
        newScreen(ABOUT, "‹  " + L.t("À propos", "About"));
        LinearLayout sub = page;
        group(null, HERO, 30);
        centered("Volana", 24, 0xFFFFFFFF);
        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            // The version stays empty.
        }
        centered("Version " + version, 14, 0xFFC6CFF0);
        centered(L.t("Créée par Van Gray", "Made by Van Gray"), 14, 0xFFC6CFF0);

        card(sub, L.t("Code source", "Source code"), "github.com/Vxhxnx/volana");
        button(page, L.t("Ouvrir", "Open"), () -> open("https://github.com/Vxhxnx/volana"));
        card(sub, L.t("Licence", "Licence"), L.t("Logiciel libre, GPL-3.0 : chacun peut l'utiliser, "
                + "le modifier et le partager sous la même licence. Sans garantie.",
                "Free software, GPL-3.0: anyone may use, change and share it under the same "
                + "licence. No warranty."));
        card(sub, L.t("Image de la lune", "Moon image"), L.t("Dérivée de la carte de Stellarium, "
                + "par Ruslan Kabatsayev, données NASA LRO. CC BY-SA 4.0.",
                "Derived from the Stellarium map by Ruslan Kabatsayev, NASA LRO data. "
                + "CC BY-SA 4.0."));
        card(sub, L.t("Icônes météo Breezy", "Breezy weather icons"), L.t("Issues de Breezy "
                + "Weather, LGPL-3.0. Animations adaptées par Volana.",
                "From Breezy Weather, LGPL-3.0. Animations adapted by Volana."));
        card(sub, L.t("Calculs et données", "Computations and data"),
                L.t("Formules de Jean Meeus, éléments planétaires NASA JPL, comètes COBS "
                + "(cobs.si), météo Open-Meteo.com (CC BY 4.0).",
                "Formulas by Jean Meeus, NASA JPL planetary elements, comets from COBS "
                + "(cobs.si), weather from Open-Meteo.com (CC BY 4.0)."));
        card(sub, "Contact", "Telegram : @van_gray");
        button(page, L.t("Écrire", "Write"), () -> open("https://t.me/van_gray"));
        card(sub, L.t("Vie privée", "Privacy"), L.t("Pas de compte, pas de publicité, pas de "
                + "pistage.", "No account, no ads, no tracking."));
        topic("Position", L.t("Gardée sur le téléphone. Utilisée pour les heures de lever et de "
                + "coucher.", "Kept on the phone. Used for rise and set times."));
        topic(L.t("Comètes, si activées", "Comets, if on"), L.t("Position arrondie au degré, "
                + "envoyée à cobs.si.", "Location rounded to the degree, sent to cobs.si."));
        topic(L.t("Météo et prévisions, si utilisées", "Weather and forecast, if used"),
                L.t("Position arrondie à environ 10 km, envoyée à Open-Meteo (météo et qualité de "
                + "l'air). La dernière prévision est gardée sur le téléphone.",
                "Location rounded to about 10 km, sent to Open-Meteo (weather and air quality). "
                + "The last forecast is kept on the phone."));
        topic(L.t("Agenda, si activé", "Calendar, if on"), L.t("Calendrier local sur le téléphone. "
                + "Les autres applications d'agenda peuvent le voir.",
                "A local calendar on the phone. Other calendar apps can see it."));
        topic("Notes", L.t("Gardées sur le téléphone. Elles en sortent si vous les exportez, les "
                + "ajoutez à un agenda en ligne, ou via la sauvegarde Android.",
                "Kept on the phone. They leave it if you export them, add them to an online "
                + "calendar, or through Android backup."));
        topic(L.t("Journal de débogage", "Debug log"), L.t("Envoyé seulement si vous le partagez. "
                + "Sans votre position.", "Sent only if you share it. Without your location."));
    }

    private void card(LinearLayout screenPage, String title, String value) {
        page = screenPage;
        group(null, BLOCK, 18);
        text(title, 15).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        note(value);
    }

    private void topic(String title, String value) {
        TextView view = text(title, 14);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(10), 0, 0);
        note(value);
    }

    private void open(String address) {
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    Uri.parse(address)));
        } catch (android.content.ActivityNotFoundException e) {
            toast(address);
        }
    }

    private RadioGroup choices(String[] labels, int checked) {
        RadioGroup group = new RadioGroup(this);
        group.setSaveFromParentEnabled(false);
        for (int i = 0; i < labels.length; i++) group.addView(radio(labels[i], 100 + i));
        group.check(100 + checked);
        page.addView(group);
        return group;
    }

    @Override protected void onResume() {
        super.onResume();
        checkModule();
        applyRules();
        if (weatherText != null) showWeather();
    }

    /** Warning hidden as long as the module answers. */
    private TextView warning() {
        TextView view = text("", 15);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        view.setVisibility(android.view.View.GONE);
        return view;
    }

    /** Without root, the missing module is normal: a simple grey line is enough. */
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
                + "Sans root : Réglages, Notifications, « Lune en notification ».",
                "⚠ Module not active: the moon cannot show in the status bar.\n\n"
                + "With root:\n1. Open LSPosed (Vector).\n2. Enable the Volana module.\n"
                + "3. Tick “System UI”.\n4. Reboot the phone.\n\n"
                + "Without root: Settings, Notifications, “Moon as a notification”."));
    }

    /** Only the module, loaded in the system UI, answers this question. */
    private void checkModule() {
        sendOrderedBroadcast(new android.content.Intent(Config.PING).setPackage("com.android.systemui"),
                null, new android.content.BroadcastReceiver() {
                    @Override public void onReceive(android.content.Context c, android.content.Intent i) {
                        moduleActive = getResultCode() == RESULT_OK;
                        moduleKnown = true;
                        applyRules();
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

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == AGENDA) {
            if (Agenda.allowed(this)) {
                setAgenda(true);
            } else {
                agendaSwitch.setChecked(false);
                toast(L.t("Autorisation refusée : autorisez l'agenda dans les réglages d'Android.",
                        "Permission denied: allow calendar access in Android settings."));
            }
            return;
        }
        if (code == NOTIFY) {
            if (results.length > 0
                    && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                if (granted != null) granted.run();
            } else if (asking == null) {
                recreate();
            } else {
                asking.setChecked(false);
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
        prefs.edit().putLong(Config.AGENDA_TIME, 0).apply();
        send();
        recreate();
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

    private void setAgenda(boolean on) {
        prefs.edit().putBoolean(Config.AGENDA, on).apply();
        if (on) {
            syncAgenda();
        } else {
            new Thread(() -> Agenda.remove(getApplicationContext())).start();
        }
    }

    private void syncAgenda() {
        if (!prefs.getBoolean(Config.AGENDA, false)) return;
        new Thread(() -> {
            if (!Agenda.sync(getApplicationContext())) {
                runOnUiThread(() -> toast(L.t("Agenda : mise à jour impossible.",
                        "Calendar: update failed.")));
            }
        }).start();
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

    @Override protected void onActivityResult(int code, int result, android.content.Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (code == EXPORT) notes.exportNotes(data.getData());
        else if (code == IMPORT) notes.importNotes(data.getData());
    }

    private int tint() { return prefs.getInt(Config.TINT, Config.DEFAULT_TINT); }

    /** The app always shows a color moon. */
    private int appStyle() {
        int style = prefs.getInt(Config.STYLE, 0);
        return style > 0 ? style : MoonPixels.BRIGHT;
    }

    private void radios(String[] labels, String key, int fallback) {
        RadioGroup group = new RadioGroup(this);
        // Do not restore the state on language change: ids repeat from one group
        // to another and the settings were changing by themselves.
        group.setSaveFromParentEnabled(false);
        for (int i = 0; i < labels.length; i++) {
            group.addView(radio(labels[i], 100 + i));
        }
        group.check(100 + prefs.getInt(key, fallback));
        group.setOnCheckedChangeListener((g, id) -> {
            save(key, id - 100);
            if (hero != null) hero.options(prefs);
            redraw();
        });
        page.addView(group);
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
        if (notes != null) notes.redraw(Sky.south(), tint(), appStyle());
    }

    /** Restarts System UI only (asks for root access). */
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

    private void save(String key, int value) {
        prefs.edit().putInt(key, value).apply();
        send();
    }

    private void send() {
        Config.send(this, redUntil);
    }
}
