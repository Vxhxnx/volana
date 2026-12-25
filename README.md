# Volana

![Volana demo: the moon and the weather in the status bar](https://raw.githubusercontent.com/Vxhxnx/volana/main/docs/volana_demo.gif)

*[English](#english) · [Français](#français)*

"Volana" means "moon" in Malagasy.

## English

Shows the **real moon phase in your status bar**, **with or without root**.

- Status bar and lock screen moon, 5 positions, 4 styles, 3 tints
- Sky appearance, optional halo, night-only animations
- Calendar notes, optional Volana calendar in your agenda, equinoxes and solstices
- Works in both hemispheres: GPS or typed location
- Moonrise, moonset, calendar, three home screen widgets
- Sky event signs: supermoon, lunar and solar eclipses, meteor showers, Moon near Venus or Jupiter, close planets, comets (optional)

**Requirements:** Android 11 or later.
- With root and LSPosed or Vector: the moon sits where you want, with texture and colour.
- Without root: turn on *Moon as a notification*. One white icon, placed by Android.

**Tested on:** LG V60, LineageOS, Android 16. Other phones and ROMs are untested: please report with the in-app debug log.

**Install with root:** install the APK, enable Volana in LSPosed/Vector for *System UI*, restart System UI, then choose your location in the app.

**Privacy:** your location stays on the phone. Only if you turn comet search on, it is sent to [cobs.si](https://cobs.si) rounded to the degree; only if you choose the weather or open the forecast, it is sent to [Open-Meteo](https://open-meteo.com) rounded to about 10 km. The debug log never contains it.

**Never look at a solar eclipse without certified eclipse glasses.** Times are approximate.

## Français

Affiche la **vraie phase de la lune dans la barre d'état**, **avec ou sans root**.

- Lune dans la barre d'état et sur l'écran verrouillé, 5 positions, 4 styles, 3 teintes
- Apparence selon le ciel, halo en option, animations la nuit seulement
- Notes dans le calendrier, calendrier Volana en option dans votre agenda, équinoxes et solstices
- Les deux hémisphères : position GPS ou saisie à la main
- Lever, coucher, calendrier, trois widgets
- Signes des événements : super lune, éclipses de lune et de soleil, étoiles filantes, Lune près de Vénus ou Jupiter, planètes proches, comètes (en option)

**Il faut :** Android 11 ou plus.
- Avec root et LSPosed ou Vector : la lune à la place voulue, avec texture et couleur.
- Sans root : activez *Lune en notification*. Une icône blanche, placée par Android.

**Testé sur :** LG V60, LineageOS, Android 16. Les autres téléphones ne sont pas testés : envoyez le journal de débogage depuis l'appli.

**Installation avec root :** installer l'APK, activer Volana dans LSPosed/Vector pour *l'interface système*, redémarrer l'interface, puis choisir sa position dans l'appli.

**Vie privée :** la position reste sur le téléphone. Elle n'est envoyée à [cobs.si](https://cobs.si), arrondie au degré, que si vous activez la recherche des comètes, ou à [Open-Meteo](https://open-meteo.com), arrondie à environ 10 km, que si vous choisissez la météo ou ouvrez les prévisions. Le journal de débogage ne la contient jamais.

**Ne regardez jamais une éclipse de soleil sans lunettes spéciales.** Les heures sont approximatives.

## Credits / Crédits

- Moon image: derived (cropped, projected, converted to grayscale) from the Moon map of [Stellarium](https://github.com/Stellarium/stellarium), by Ruslan Kabatsayev from NASA LRO data, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
- Breezy weather icons: from [Breezy Weather](https://github.com/breezy-weather/breezy-weather), LGPL-3.0 (see [app/src/main/assets/breezy/LICENSE](app/src/main/assets/breezy/LICENSE)). Animations adapted for Volana.
- Astronomy: formulas after Jean Meeus, *Astronomical Algorithms*; planetary elements from NASA JPL.
- Comets: [COBS](https://cobs.si).
- Weather: [Open-Meteo](https://open-meteo.com), CC BY 4.0.

## License

GPL-3.0 (see [LICENSE](LICENSE)).
