/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import java.util.Locale

/**
 * Texts in the languages of the pilot and of each contact (German, French, English for now).
 * Covers what matters in an emergency: the pilot's prompts and buttons, and the SMS to the
 * contacts, and all screens of the app (the test tools in the settings included).
 */
object Texts {
    val LANGS = listOf("de", "fr", "en")
    val LANG_NAMES = listOf("Deutsch", "Français", "English")

    fun defaultLang(): String = Locale.getDefault().language.takeIf { it in LANGS } ?: "en"

    /** Text [key] in [lang]; {name}-style placeholders are filled from [args]. */
    fun get(lang: String, key: String, vararg args: Pair<String, Any>): String {
        var s = TEXTS[key]?.let { it[lang] ?: it["en"] } ?: key
        for ((k, v) in args) s = s.replace("{$k}", v.toString())
        return s
    }

    private val TEXTS: Map<String, Map<String, String>> = mapOf(
        // --- Pilot -------------------------------------------------------------------------------
        "btn_ok" to mapOf("de" to "Alles OK", "fr" to "Tout va bien", "en" to "I'm OK"),
        "btn_help" to mapOf("de" to "Hilfe!", "fr" to "À l'aide !", "en" to "Help!"),
        "ask_title" to mapOf("de" to "Alles OK?", "fr" to "Tout va bien ?", "en" to "Are you OK?"),
        "ask_text" to mapOf(
            "de" to "Bitte bestätigen, sonst wird Alarm ausgelöst.",
            "fr" to "Veuillez confirmer, sinon l'alerte sera donnée.",
            "en" to "Please confirm, otherwise the alarm is raised."),
        "alarm_title" to mapOf("de" to "ALARM wird ausgelöst", "fr" to "ALERTE en cours", "en" to "ALARM being raised"),
        "alarm_text" to mapOf(
            "de" to "Kontakt {n} wird alarmiert.",
            "fr" to "Le contact {n} est alerté.",
            "en" to "Contact {n} is being alerted."),
        "alarm_text_none" to mapOf(
            "de" to "Keine Kontakte hinterlegt – niemand wird benachrichtigt.",
            "fr" to "Aucun contact enregistré – personne n'est averti.",
            "en" to "No contacts entered – nobody is informed."),
        "delivered_title" to mapOf("de" to "Alarm ist ausgelöst", "fr" to "L'alerte est donnée", "en" to "Alarm raised"),
        "delivered_text" to mapOf(
            "de" to "Hilfe ist informiert. Bleib ruhig und beweg dich möglichst wenig.",
            "fr" to "Les secours sont informés. Restez calme et bougez le moins possible.",
            "en" to "Help has been informed. Stay calm and move as little as possible."),
        "acked_title" to mapOf("de" to "Kontakt {n} hat bestätigt", "fr" to "Le contact {n} a confirmé", "en" to "Contact {n} has confirmed"),
        "acked_text" to mapOf(
            "de" to "Hilfe ist unterwegs. Der Kontakt versucht, dich zu erreichen.",
            "fr" to "Les secours sont en route. Le contact essaie de vous joindre.",
            "en" to "Help is on the way. The contact is trying to reach you."),
        "countdown_alarm" to mapOf("de" to "Alarm in {s} s", "fr" to "Alerte dans {s} s", "en" to "Alarm in {s} s"),
        "countdown_ask" to mapOf("de" to "Rückfrage in {s} s", "fr" to "Question dans {s} s", "en" to "Check-back in {s} s"),

        // --- SMS to the contacts ------------------------------------------------------------------
        "pilot_default" to mapOf("de" to "Pilot/in", "fr" to "pilote", "en" to "the pilot"),
        "sms_alarm" to mapOf(
            "de" to "AcciDetect TEST: Möglicher Unfall von {name}. {pos} Live-Karte – bitte dort bestätigen, dass Sie versuchen, {name} zu erreichen, und sonst Hilfe holen: {link}",
            "fr" to "AcciDetect TEST : accident possible de {name}. {pos} Carte en direct – veuillez y confirmer que vous essayez de joindre {name} et, sinon, d'appeler les secours : {link}",
            "en" to "AcciDetect TEST: possible accident of {name}. {pos} Live map – please confirm there that you will try to reach {name} and call for help otherwise: {link}"),
        "sms_alarm_no_map" to mapOf(
            "de" to "AcciDetect TEST: Möglicher Unfall von {name}. {pos} Bitte versuchen Sie, {name} zu erreichen. Gelingt das nicht, rufen Sie die Rettung (Schweiz: Rega 1414, Europa: 112) und nennen Sie diese Position.",
            "fr" to "AcciDetect TEST : accident possible de {name}. {pos} Veuillez essayer de joindre {name}. Si vous n'y parvenez pas, appelez les secours (Suisse : Rega 1414, Europe : 112) et indiquez cette position.",
            "en" to "AcciDetect TEST: possible accident of {name}. {pos} Please try to reach {name}. If you cannot reach them, call the rescue service (Switzerland: Rega 1414, Europe: 112) and give this position."),
        "sms_pos" to mapOf(
            "de" to "Position: {lat}, {lon} (±{acc} m). what3words: {w3w}.",
            "fr" to "Position : {lat}, {lon} (±{acc} m). what3words : {w3w}.",
            "en" to "Position: {lat}, {lon} (±{acc} m). what3words: {w3w}."),
        "sms_pos_unknown" to mapOf("de" to "Position unbekannt.", "fr" to "Position inconnue.", "en" to "Position unknown."),
        "sms_thanks" to mapOf(
            "de" to "AcciDetect TEST: Danke, Ihre Bestätigung ist angekommen. Es werden keine weiteren Kontakte alarmiert. Bitte versuchen Sie jetzt, {name} zu erreichen. Gelingt das nicht, rufen Sie die Rettung (Schweiz: Rega 1414, Europa: 112) und nennen Sie die Position aus der Karte.",
            "fr" to "AcciDetect TEST : merci, votre confirmation est bien arrivée. Aucun autre contact ne sera alerté. Essayez maintenant de joindre {name}. Si vous n'y parvenez pas, appelez les secours (Suisse : Rega 1414, Europe : 112) et indiquez la position figurant sur la carte.",
            "en" to "AcciDetect TEST: Thank you, your confirmation has been received. No further contacts will be alerted. Please try to reach {name} now. If you cannot reach them, call the rescue service (Switzerland: Rega 1414, Europe: 112) and give the position from the map."),
        "sms_allclear" to mapOf(
            "de" to "AcciDetect TEST: Entwarnung – {name} ist OK.",
            "fr" to "AcciDetect TEST : fin d'alerte – {name} va bien.",
            "en" to "AcciDetect TEST: all-clear – {name} is OK."),

        // --- Screens of the app ----------------------------------------------------------------------
        "nav_tracking" to mapOf("de" to "Tracking", "fr" to "Suivi", "en" to "Tracking"),
        "nav_flights" to mapOf("de" to "Flüge", "fr" to "Vols", "en" to "Flights"),
        "nav_settings" to mapOf("de" to "Einstellungen", "fr" to "Réglages", "en" to "Settings"),
        "consent_title" to mapOf("de" to "Das passiert beim Tracking", "fr" to "Ce qui se passe pendant le suivi", "en" to "What happens during tracking"),
        "consent_live_h" to mapOf("de" to "Live auf der Karte", "fr" to "En direct sur la carte", "en" to "Live on the map"),
        "consent_live" to mapOf("de" to "Position, Flugstatus und Ereignisse gehen an den Server des Projekts in der Schweiz. Alle mit dem Kartenlink sehen dich dort mit deinem Anzeigenamen. Hat ein Handy 30 Tage nichts gesendet, werden diese Daten gelöscht.", "fr" to "La position, l'état du vol et les événements sont envoyés au serveur du projet en Suisse. Toute personne ayant le lien de la carte vous y voit avec votre nom d'affichage. Si un téléphone n'envoie rien pendant 30 jours, ces données sont supprimées.", "en" to "Position, flight status and events go to the project's server in Switzerland. Anyone with the map link sees you there under your display name. If a phone sends nothing for 30 days, this data is deleted."),
        "consent_rec_h" to mapOf("de" to "Flug wird aufgezeichnet und hochgeladen", "fr" to "Le vol est enregistré et envoyé", "en" to "The flight is recorded and uploaded"),
        "consent_rec" to mapOf("de" to "Position, Bewegung und Luftdruck, auch bei ausgeschaltetem Bildschirm. Nach dem Flug geht die Aufzeichnung an den Projektserver, auch über mobile Daten (etwa 3 MB pro Flugstunde). Sie ist nicht öffentlich und dient der Forschung bis zum Ende der Testphase, längstens 2 Jahre. Löschen auf Wunsch: accidetect@zagboom.ch", "fr" to "Position, mouvements et pression, même écran éteint. Après le vol, l'enregistrement est envoyé au serveur du projet, aussi par les données mobiles (environ 3 Mo par heure de vol). Il n'est pas public et sert à la recherche jusqu'à la fin de la phase de test, au plus 2 ans. Suppression sur demande : accidetect@zagboom.ch", "en" to "Position, motion and air pressure, even with the screen off. After the flight the recording goes to the project's server, also over mobile data (about 3 MB per flight hour). It is not public and is used for research until the end of the test phase, at most 2 years. Deletion on request: accidetect@zagboom.ch"),
        "consent_sms_h" to mapOf("de" to "SMS bei Alarm", "fr" to "SMS en cas d'alerte", "en" to "SMS in an alarm"),
        "consent_sms" to mapOf("de" to "Dein Name und deine Position gehen an die Kontakte, die du einträgst, auch in einer Simulation. Informiere sie vorher.", "fr" to "Votre nom et votre position sont envoyés aux contacts que vous saisissez, même en simulation. Prévenez-les avant.", "en" to "Your name and position go to the contacts you enter, even in a simulation. Tell them beforehand."),
        "consent_test" to mapOf("de" to "Testversion: Sie ersetzt keinen Notruf und erkennt nicht jeden Unfall. Keine Werbung, kein Konto, der Quellcode ist öffentlich.", "fr" to "Version de test : elle ne remplace pas un appel d'urgence et ne détecte pas tous les accidents. Pas de publicité, pas de compte, le code source est public.", "en" to "Test version: it does not replace an emergency call and does not detect every accident. No advertising, no account, the source code is public."),
        "consent_ok" to mapOf("de" to "Einverstanden", "fr" to "D'accord", "en" to "I agree"),
        "consent_later" to mapOf("de" to "Nicht jetzt", "fr" to "Pas maintenant", "en" to "Not now"),
        "consent_privacy" to mapOf("de" to "Datenschutz", "fr" to "Confidentialité", "en" to "Privacy"),
        "consent_needed" to mapOf("de" to "Ohne deine Zustimmung startet kein Tracking.", "fr" to "Sans votre accord, aucun suivi ne démarre.", "en" to "Tracking does not start without your agreement."),
        "ready_title" to mapOf("de" to "Bereit zum Fliegen", "fr" to "Prêt à voler", "en" to "Ready to fly"),
        "chk_location_ok" to mapOf("de" to "Standort erlaubt", "fr" to "Position autorisée", "en" to "Location allowed"),
        "chk_location_no" to mapOf("de" to "Standort nicht erlaubt – tippen zum Erlauben", "fr" to "Position non autorisée – toucher pour autoriser", "en" to "Location not allowed – tap to allow"),
        "chk_contacts" to mapOf("de" to "{n} Notfallkontakt(e)", "fr" to "{n} contact(s) d'urgence", "en" to "{n} emergency contact(s)"),
        "chk_contacts_none" to mapOf("de" to "Keine Notfallkontakte – niemand wird alarmiert", "fr" to "Aucun contact d'urgence – personne n'est alerté", "en" to "No emergency contacts – nobody is alerted"),
        "chk_sms_ok" to mapOf("de" to "Alarm-SMS bereit", "fr" to "SMS d'alerte prêts", "en" to "Alarm SMS ready"),
        "chk_sms_no" to mapOf("de" to "Alarm-SMS nicht möglich: {why}", "fr" to "SMS d'alerte impossibles : {why}", "en" to "Alarm SMS not possible: {why}"),
        "btn_start" to mapOf("de" to "Tracking starten", "fr" to "Démarrer le suivi", "en" to "Start tracking"),
        "start_hint" to mapOf("de" to "Dein Flug ist dann live auf der Karte sichtbar und wird aufgezeichnet.", "fr" to "Votre vol est alors visible en direct sur la carte et enregistré.", "en" to "Your flight is then visible live on the map and recorded."),
        "running_title" to mapOf("de" to "Tracking läuft", "fr" to "Suivi en cours", "en" to "Tracking running"),
        "running_sim" to mapOf("de" to "Simulation läuft", "fr" to "Simulation en cours", "en" to "Simulation running"),
        "lbl_duration" to mapOf("de" to "Dauer", "fr" to "Durée", "en" to "Duration"),
        "lbl_alt" to mapOf("de" to "Höhe", "fr" to "Altitude", "en" to "Altitude"),
        "live_ok" to mapOf("de" to "Live auf der Karte", "fr" to "En direct sur la carte", "en" to "Live on the map"),
        "live_sent" to mapOf("de" to "zuletzt gesendet vor {s}", "fr" to "dernier envoi il y a {s}", "en" to "last sent {s} ago"),
        "live_wait" to mapOf("de" to "wartet auf Netz – wird nachgesendet", "fr" to "attend le réseau – sera envoyé plus tard", "en" to "waiting for network – will be sent later"),
        "rec_running" to mapOf("de" to "Aufzeichnung läuft", "fr" to "Enregistrement en cours", "en" to "Recording"),
        "btn_map" to mapOf("de" to "Karte öffnen", "fr" to "Ouvrir la carte", "en" to "Open map"),
        "btn_share" to mapOf("de" to "Kartenlink teilen", "fr" to "Partager le lien", "en" to "Share map link"),
        "share_text" to mapOf("de" to "AcciDetect Live-Karte: {url}", "fr" to "Carte en direct AcciDetect : {url}", "en" to "AcciDetect live map: {url}"),
        "btn_stop_hold" to mapOf("de" to "Zum Beenden halten", "fr" to "Maintenir pour terminer", "en" to "Hold to stop"),
        "stop_hint" to mapOf("de" to "Beenden heisst «Alles OK».", "fr" to "Terminer signifie « Tout va bien ».", "en" to "Stopping means \"I'm OK\"."),
        "stop_tap" to mapOf("de" to "Zum Beenden gedrückt halten", "fr" to "Maintenir appuyé pour terminer", "en" to "Press and hold to stop"),
        "state_watch" to mapOf("de" to "beobachtet", "fr" to "observe", "en" to "observing"),
        "state_wait" to mapOf("de" to "wartet auf Bewegung", "fr" to "attend un mouvement", "en" to "waiting for movement"),
        "state_ask" to mapOf("de" to "Rückfrage", "fr" to "question", "en" to "check-back"),
        "state_siren" to mapOf("de" to "Sirene", "fr" to "sirène", "en" to "siren"),
        "state_alarm" to mapOf("de" to "Alarm läuft", "fr" to "alerte en cours", "en" to "alarm running"),
        "state_all" to mapOf("de" to "alle Kontakte alarmiert", "fr" to "tous les contacts alertés", "en" to "all contacts alerted"),
        "state_acked" to mapOf("de" to "Kontakt hat bestätigt", "fr" to "un contact a confirmé", "en" to "a contact has confirmed"),
        "state_clear" to mapOf("de" to "Entwarnung", "fr" to "fin d'alerte", "en" to "all-clear"),
        "flights_title" to mapOf("de" to "Deine Flüge", "fr" to "Vos vols", "en" to "Your flights"),
        "flights_hint" to mapOf("de" to "Nach jedem Flug wird die Aufzeichnung automatisch hochgeladen. Eine Kopie bleibt auf dem Handy.", "fr" to "Après chaque vol, l'enregistrement est envoyé automatiquement. Une copie reste sur le téléphone.", "en" to "After every flight the recording is uploaded automatically. A copy stays on the phone."),
        "flights_none" to mapOf("de" to "Noch keine Aufzeichnungen.", "fr" to "Pas encore d'enregistrement.", "en" to "No recordings yet."),
        "fl_uploaded" to mapOf("de" to "hochgeladen", "fr" to "envoyé", "en" to "uploaded"),
        "fl_waiting" to mapOf("de" to "wartet auf Upload", "fr" to "en attente d'envoi", "en" to "waiting for upload"),
        "fl_running" to mapOf("de" to "läuft", "fr" to "en cours", "en" to "running"),
        "fl_local" to mapOf("de" to "nur auf dem Handy", "fr" to "seulement sur le téléphone", "en" to "only on this phone"),
        "fl_sim" to mapOf("de" to "Simulation", "fr" to "simulation", "en" to "simulation"),
        "btn_upload_now" to mapOf("de" to "Jetzt hochladen", "fr" to "Envoyer maintenant", "en" to "Upload now"),
        "btn_save" to mapOf("de" to "Kopie speichern", "fr" to "Enregistrer une copie", "en" to "Save a copy"),
        "saved" to mapOf("de" to "Gespeichert", "fr" to "Enregistré", "en" to "Saved"),
        "save_failed" to mapOf("de" to "Speichern fehlgeschlagen", "fr" to "Échec de l'enregistrement", "en" to "Saving failed"),
        "uploading" to mapOf("de" to "Lade hoch…", "fr" to "Envoi…", "en" to "Uploading…"),
        "set_pilot" to mapOf("de" to "Pilot", "fr" to "Pilote", "en" to "Pilot"),
        "set_name" to mapOf("de" to "Name (erscheint in der SMS)", "fr" to "Nom (figure dans le SMS)", "en" to "Name (appears in the SMS)"),
        "set_display" to mapOf("de" to "Anzeigename auf der Karte, z. B. Kim B.", "fr" to "Nom affiché sur la carte, p. ex. Kim B.", "en" to "Display name on the map, e.g. Kim B."),
        "set_lang" to mapOf("de" to "Sprache der App", "fr" to "Langue de l'application", "en" to "App language"),
        "set_contacts" to mapOf("de" to "Notfallkontakte", "fr" to "Contacts d'urgence", "en" to "Emergency contacts"),
        "set_contact_hint" to mapOf("de" to "Telefonnummer Kontakt {n}", "fr" to "Numéro du contact {n}", "en" to "Phone number contact {n}"),
        "set_contacts_note" to mapOf("de" to "Jeder Alarm geht wirklich als SMS an diese Kontakte, auch in einer Simulation. Die SMS sind als TEST markiert. Die Sprache gilt für SMS und Karte.", "fr" to "Chaque alerte est réellement envoyée par SMS à ces contacts, même en simulation. Les SMS sont marqués TEST. La langue vaut pour le SMS et la carte.", "en" to "Every alarm is really sent as SMS to these contacts, even in a simulation. The SMS are marked as TEST. The language applies to SMS and map."),
        "btn_test_sms" to mapOf("de" to "Test-SMS an Kontakt 1", "fr" to "SMS de test au contact 1", "en" to "Test SMS to contact 1"),
        "set_discipline" to mapOf("de" to "Disziplin", "fr" to "Discipline", "en" to "Discipline"),
        "set_gps_only" to mapOf("de" to "Basisversion: nur GPS", "fr" to "Version de base : GPS seulement", "en" to "Base version: GPS only"),
        "set_gps_only_note" to mapOf("de" to "Bewegungssensoren aus, braucht am wenigsten Akku. Aufprall und Schritte werden nicht erkannt; 40 m vom Landepunkt weggehen gibt die Entwarnung. Gilt ab dem nächsten Start der Überwachung.", "fr" to "Capteurs de mouvement éteints, consomme le moins de batterie. Les chocs et les pas ne sont pas détectés ; s'éloigner de 40 m du point d'atterrissage lève l'alerte. Valable au prochain démarrage de la surveillance.", "en" to "Motion sensors off, uses the least battery. Impacts and steps are not detected; walking 40 m away from the landing point gives the all-clear. Applies from the next start of monitoring."),
        "btn_privacy" to mapOf("de" to "Daten und Datenschutz", "fr" to "Données et confidentialité", "en" to "Data and privacy"),
        "set_tools" to mapOf("de" to "Testwerkzeuge", "fr" to "Outils de test", "en" to "Test tools"),
        "set_tools_hint" to mapOf("de" to "Zum Ausprobieren am Boden. Simulationen senden echte SMS an deine Kontakte.", "fr" to "Pour essayer au sol. Les simulations envoient de vrais SMS à vos contacts.", "en" to "For trying it out on the ground. Simulations send real SMS to your contacts."),
        "sim_impact" to mapOf("de" to "Simulation: Aufprall", "fr" to "Simulation : impact", "en" to "Simulation: impact"),
        "sim_walk" to mapOf("de" to "Simulation: Weggehen", "fr" to "Simulation : marche", "en" to "Simulation: walking"),
        "sim_spiral" to mapOf("de" to "Simulation: Spirale", "fr" to "Simulation : spirale", "en" to "Simulation: spiral"),
        "sim_launch" to mapOf("de" to "Simulation: Startunfall", "fr" to "Simulation : accident au décollage", "en" to "Simulation: launch accident"),
        "lib_trial" to mapOf("de" to "Bibliothek ausprobieren: Stufe 3", "fr" to "Essayer la bibliothèque : niveau 3", "en" to "Try library: stage 3"),
        "btn_end_flight" to mapOf("de" to "Flug beenden (ohne Rückfrage)", "fr" to "Terminer le vol (sans question)", "en" to "End flight (no check-back)"),
        "btn_ack_test" to mapOf("de" to "Kontakt hat bestätigt (Test)", "fr" to "Contact a confirmé (test)", "en" to "Contact confirmed (test)"),
        "btn_reset" to mapOf("de" to "Zurücksetzen – neu beginnen", "fr" to "Réinitialiser – recommencer", "en" to "Reset – start over"),
        "tracker_addr" to mapOf("de" to "Tracker-Adresse (leer = Test-Tracking des Projekts)", "fr" to "Adresse du serveur (vide = suivi de test du projet)", "en" to "Tracker address (empty = project test tracking)"),
        "device_id" to mapOf("de" to "Geräte-ID: {id}", "fr" to "ID de l'appareil : {id}", "en" to "Device ID: {id}"),
        "device_id_hint" to mapOf("de" to "Wer diese ID kennt, sieht die Details dieses Handys. Nicht weitergeben.", "fr" to "Qui connaît cet ID voit les détails de ce téléphone. Ne pas la partager.", "en" to "Anyone who knows this ID sees the details of this phone. Do not pass it on."),
        "btn_test_conn" to mapOf("de" to "Verbindung testen", "fr" to "Tester la connexion", "en" to "Test connection"),
        "btn_params" to mapOf("de" to "Parameter bearbeiten", "fr" to "Modifier les paramètres", "en" to "Edit parameters"),
        "history" to mapOf("de" to "Verlauf", "fr" to "Historique", "en" to "History"),
        "version" to mapOf("de" to "Version {v} · Test-App", "fr" to "Version {v} · application de test", "en" to "Version {v} · test app"),
        "running_block" to mapOf("de" to "Läuft bereits – zuerst beenden.", "fr" to "Déjà en cours – terminez d'abord.", "en" to "Already running – stop it first."),
        "notif_title" to mapOf("de" to "AcciDetect – Tracking läuft", "fr" to "AcciDetect – suivi en cours", "en" to "AcciDetect – tracking running"),
        "notif_sim" to mapOf("de" to "AcciDetect – Simulation läuft", "fr" to "AcciDetect – simulation en cours", "en" to "AcciDetect – simulation running"),
        "notif_text" to mapOf("de" to "Tippen zum Öffnen. Beenden in der App.", "fr" to "Toucher pour ouvrir. Terminer dans l'application.", "en" to "Tap to open. Stop in the app."),
    )
}
