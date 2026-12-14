"""French texts of the website. Values are HTML."""

T = {
    "title": "AcciDetect – détection d'accidents pour les applications de parapente",
    "description": "Noyau ouvert de détection d'accidents de parapente pour les applications Android et iPhone : après une fin de vol suspecte, il interroge le pilote et donne l'alerte si personne ne répond. Non commercial, en développement.",
    "nav_label": "Sommaire",
    "nav_why": "Pourquoi",
    "nav_flow": "Fonctionnement",
    "nav_sensors": "Capteurs",
    "nav_test": "Tester",
    "nav_track": "Suivi en direct",
    "track_h2": "Suivi en direct des vols de test",
    "track_p": "Avec l'application de test, chacun peut montrer son vol en direct sur une carte : position, trace, niveau d'alerte actuel et chaque événement avec sa justification. L'application ouvre la carte avec « Open tracking map » ou partage le lien avec « Share map link ». Le lien contient l'identifiant aléatoire de l'appareil ; sans lui, rien n'est visible.",
    "track_label": "Identifiant de l'appareil (affiché dans l'application sous « Test tracking »)",
    "track_btn": "Ouvrir la carte",
    "track_note": "Avant la carte, vous confirmez d'un clic que vous êtes une personne. La vérification se fait dans votre navigateur, sans tiers. Uniquement pour des tests – pas un service d'alerte.",
    "nav_join": "Participer",
    "nav_disclaimer": "Avertissement",
    "nav_privacy": "Confidentialité",
    "lang_label": "Langue",

    "h1": "Utiliser les capteurs existants pour plus de sécurité",
    "lead": "AcciDetect est un noyau ouvert que les applications de vol sur Android et iPhone peuvent intégrer. Il lit le GNSS, le capteur de mouvement et, s'il existe, le baromètre. Après une fin de vol suspecte, il interroge le pilote et donne l'alerte si personne ne répond. Qui s'en va en marchant ou en courant va bien.",
    "status_note": "État décembre 2026 : ébauche et phase de test. Les seuils sont des premières hypothèses, pas encore vérifiées sur de vrais vols. Pas pour les situations d'urgence réelles.",
    "scene_label": "Paysage alpin dessiné. Un parapente décolle d'une crête à gauche, la trace descend jusqu'à un pré. Là, un impact de 8 g, suivi d'une demande de confirmation, d'une sirène et d'alertes à deux contacts.",
    "scene_caption": "Dessiné d'après la démo de rejeu du projet : vol d'essai synthétique avec un impact violent, évalué par le noyau. Temps depuis le début de l'enregistrement.",

    "why_h2": "Pourquoi AcciDetect est nécessaire",
    "why_intro": "Les accidents de parapente se produisent souvent là où personne ne regarde : en forêt, dans un couloir, derrière la prochaine crête. Ce qui compte alors, c'est la rapidité avec laquelle quelqu'un l'apprend.",
    "why1_h": "Montres et téléphones ne sont pas faits pour voler",
    "why1_p": "La détection d'accident et de chute des montres connectées et des smartphones est conçue pour les accidents de voiture et les chutes du quotidien. En vol libre, accélérations, altitudes et vitesses sont tout autres ; ces fonctions ne conviennent donc que très partiellement : elles peuvent se déclencher à tort dès qu'un atterrissage n'est pas parfait, ou manquer un accident sans impact violent, par exemple un atterrissage dans un arbre. Un bouton SOS n'aide que si l'on peut encore l'actionner.",
    "why2_h": "Voler seul, c'est n'être remarqué par personne",
    "why2_p": "Beaucoup de pilotes volent seuls, surtout en cross. Qui ne peut plus donner l'alerte lui-même après un accident risque de ne pas être retrouvé du tout, ou seulement quand quelqu'un remarque son absence, passe par hasard ou le suit par hasard sur le suivi en direct. Un temps précieux s'écoule, décisif en cas de blessures graves.",
    "why3_h": "Plus de sécurité en compétition",
    "why3_p": "En compétition, les participants comptent sur l'organisation. Par le passé, l'issue tragique de certains accidents pour lesquels l'alerte a été donnée trop tard aurait sans doute pu être évitée. Un affichage d'état simple à comprendre et des indications claires sur de possibles accidents rendent le sport plus sûr.",
    "why_closing": "AcciDetect est un noyau ouvert que toute application de vol peut intégrer. Ainsi, aucune application ne doit combler seule cette lacune, et toutes profitent des mêmes règles éprouvées.",

    "flow_h2": "Le noyau dit toujours pourquoi",
    "flow_p": "Chaque décision est accompagnée de ses raisons : quel module, quelle mesure, quel seuil. L'application les affiche, le suivi les enregistre. On peut ainsi comprendre après coup chaque alerte et chaque levée d'alerte, et ajuster les seuils de façon ciblée.",
    "log": """00:00:15  Phase : VOL
00:03:21  Fin de vol détectée, <span class="r">suspicion ÉLEVÉE</span>
          ● [E1] Pic d'impact 8.0 g (seuil 6.0 g),
                 1.0 s avant la fin du vol
00:03:26  CONFIRMATION « Tout va bien ? », délai 60 s
          ● [N1] Aucun déplacement depuis 0.3 min
00:04:06  <span class="r">SIRÈNE</span> à plein volume
00:04:26  <span class="r">ALERTE au contact 1</span>, position ±5 m
00:07:26  ALERTE au contact 2""",
    "log_caption": "Sortie de la démo de rejeu, sans les messages des capteurs. Le noyau journalise en allemand ; traduit ici.",
    "phone_label": "Téléphone affichant la demande de confirmation de l'application de test : alerte dans 42 secondes, boutons Tout va bien et À l'aide",
    "phone_warn": "Application de test – ne remplace pas une alerte d'urgence",
    "phone_state": "APRÈS_LE_VOL · CONFIRMATION",
    "phone_countdown": "Alerte dans 42 s",
    "phone_reasons": "<b>●</b> [E1] Pic d'impact 8.0 g (seuil 6.0 g)<br><b>●</b> [N1] Aucun déplacement depuis 0.3 min",
    "phone_sensors": "<i>gnss</i><i>accéléromètre</i><i>gyroscope</i><i>baromètre</i>",
    "phone_ok": "Tout va bien",
    "phone_help": "À l'aide !",

    "chain_h2": "Après le vol : attendre, demander, puis alerter",
    "chain_p": "La durée d'attente dépend du niveau de suspicion. Marcher, courir, redécoller ou « Tout va bien » interrompt la chaîne à tout moment.",
    "chain_note": "Longueur des barres : valeurs par défaut pour une suspicion ÉLEVÉE. Avec une suspicion ACCRUE, le noyau attend 2 min, sans suspicion 5 min, après un atterrissage en douceur 10 min. Toutes les durées sont des paramètres.",
    "chain_c1": "<b>Les contacts l'un après l'autre.</b> Si un contact ne confirme pas dans les 3 min, le suivant est alerté. Dès que l'alerte avec les coordonnées est transmise, la sirène s'arrête et le téléphone indique : les secours sont informés.",
    "chain_c2": "<b>Mieux vaut une question de trop.</b> Un accident manqué pèse plus lourd qu'une fausse alerte. Après chaque fin de vol sans mouvement ensuite, le noyau finit par demander.",
    "chain_c3": "<b>Pas de serveur, pas de frais.</b> Le noyau décide, l'application exécute. Les canaux utilisés (SMS, propre serveur, FANET) sont le choix de l'application.",

    "sens_h2": "Fonctionne avec le minimum, s'améliore avec chaque capteur",
    "sens_p": "Le noyau détecte lui-même quels capteurs fournissent des données et indique quels modules peuvent fonctionner avec. Si un capteur tombe en panne, on le voit immédiatement dans l'application et dans le suivi.",
    "sens_legend": "● complet &nbsp; ◐ limité &nbsp; – impossible. Sous le trait : prévu, pas encore réalisé. Chaque niveau inclut le précédent.",


    "test_h2": "Comment nous testons",
    "test_p": "Avant que quoi que ce soit puisse aider dans une vraie urgence, il faut beaucoup de vrais vols. Le projet dispose pour cela de trois outils.",
    "tool1_h": "Application de test Android",
    "tool1_p": "Enregistre les données brutes, affiche l'état et les raisons, tous les paramètres sont réglables. Sur demande, envoie de vrais SMS de test aux contacts enregistrés. Avec simulation pour des essais à blanc au sol.",
    "tool2_h": "Suivi de test",
    "tool2_p": "Petit serveur avec vue web : carte, trace, niveau d'alerte actuel, capteurs et chaque changement d'état avec sa raison. L'application met les données en mémoire pendant les zones sans réseau et les envoie plus tard.",
    "tool3_h": "Rejeu",
    "tool3_p": "Rejoue des vols enregistrés avec d'autres paramètres. Mêmes données, même résultat, car le noyau n'utilise que l'horodatage des mesures.",
    "copy": "Copier",
    "cmds": """./gradlew :core:jvmTest                                  # tests du noyau
./gradlew :tools-replay:run --args="--demo --with-baro"  # démo dans le terminal
./gradlew :tools-replay:run --args="--sensors"           # aperçu des niveaux de capteurs
./gradlew :tools-tracker:run --args="--port 8080"        # suivi avec vue web
./gradlew -p android-testapp :app:assembleDebug          # application de test (SDK Android requis)""",

    "join_h2": "Participer",
    "join_p": "AcciDetect est un projet communautaire ouvert à tous les développeurs et développeuses d'applications intéressés. Le noyau est publié sous Mozilla Public License 2.0 : l'intégrer est libre, les modifications du noyau sont partagées.",
    "join_pilots": "<b>Pilotes :</b> enregistrez vos vols avec l'application de test et partagez les données brutes. Les vols normaux sont déjà précieux, car ils montrent la fréquence des fausses alertes. Les enregistrements de stages de sécurité au-dessus de l'eau sont particulièrement recherchés : spirales, fermetures, décrochages et lancers de secours sous supervision. Ne provoquez pas d'accidents, comme des atterrissages dans les arbres, pour cela.",
    "join_apps": "<b>Équipes d'applications et compétitions :</b> intégrez le noyau et dites-nous ce qui manque. L'interface est volontairement réduite : des mesures en entrée, des événements en sortie. Contact : <a href=\"mailto:accidetect@zagboom.ch\">accidetect@zagboom.ch</a>",

    "disc_h2": "Avertissement et exclusion de responsabilité",
    "disc_p": "AcciDetect est un <b>projet communautaire non commercial</b> en phase de développement et de test. Il ne poursuit aucun but lucratif, ne vend rien et ne collecte aucune donnée.",
    "disc1_h": "Utilisation à vos propres risques",
    "disc1_p": "Toute utilisation du noyau, de l'application de test et du suivi se fait à vos propres risques. Le logiciel est fourni tel quel, sans garantie. Dans la mesure permise par la loi, les participants déclinent toute responsabilité pour les dommages résultant de l'utilisation ou de la non-utilisation. La licence MPL-2.0 s'applique en outre.",
    "disc2_h": "Aucune garantie qu'un accident soit détecté",
    "disc2_list": "<li>Les seuils sont des hypothèses non vérifiées.</li><li>Des capteurs peuvent manquer ou être bridés.</li><li>La batterie, le téléphone ou le réseau mobile peuvent tomber en panne.</li><li>Certains accidents ressemblent pour les capteurs à un atterrissage normal, par exemple rester suspendu dans un arbre sans impact.</li>",
    "disc3_h": "Aucune garantie contre les fausses alertes",
    "disc3_p": "AcciDetect peut donner l'alerte alors que rien ne s'est passé, et l'accepte délibérément. Qui enregistre des contacts les prévient que des alertes de test sont possibles et convient avec eux de la manière de réagir.",
    "disc4_h": "Ne remplace pas l'appel d'urgence",
    "disc4_p": "Si vous le pouvez, donnez l'alerte vous-même : <b>112</b>, en Suisse Rega <b>1414</b>. AcciDetect ne remplace ni le parachute de secours, ni une balise de détresse, ni le suivi en direct, ni la radio, ni un compagnon de vol. Ce n'est pas un produit certifié d'urgence, de protection ou médical. Ne prenez pas plus de risques à cause d'AcciDetect.",
    "disc5_h": "Application de test",
    "disc5_p": "Un outil de collecte de données, pas pour les situations d'urgence réelles. Les SMS ne partent que s'ils sont activés, portent la mention TEST et peuvent occasionner des frais. La sirène est très forte.",
    "disc6_h": "Données et vie privée",
    "disc6_p": "Le noyau calcule uniquement sur le téléphone. L'application de test n'envoie des données qu'à un serveur de suivi que l'on saisit soi-même. Les données de vol partagées ne servent qu'au développement, sont anonymisées avant toute publication, et les données d'accidents sont traitées avec respect envers les personnes concernées.",
    "disc7_h": "Contributions bienvenues",
    "disc7_p": "Rapports d'erreurs, données de vol, expériences de sauvetage, remarques sur les seuils et code sont expressément bienvenus :",

    "priv_h2": "Protection des données",
    "priv1_h": "Responsable",
    "country": "Suisse",
    "priv2_h": "Ce que ce site collecte",
    "priv2_p": "Rien. Pas de cookies, pas de suivi, pas d'outils d'analyse et aucun contenu de tiers. Polices et graphiques sont servis depuis le même serveur.",
    "priv3_h": "Journaux du serveur",
    "priv3_p": "L'hébergeur (Metanet AG, Suisse) enregistre lors de chaque accès des données techniquement nécessaires comme l'adresse IP, l'heure et la page consultée dans des fichiers journaux, afin d'assurer le fonctionnement et la sécurité. Elles ne sont pas analysées et sont supprimées après la durée de conservation de l'hébergeur.",
    "priv6_h": "Suivi de test",
    "priv6_p": "Si vous utilisez l'application de test Android avec le suivi activé, elle envoie votre position, l'état du vol et les événements à ce serveur. Les données sont stockées chez Metanet en Suisse, ne sont consultables que par le lien contenant l'identifiant aléatoire de l'appareil créé par l'application, et servent uniquement à tester la détection. Avant l'affichage de la carte, le navigateur confirme par un petit calcul qu'une personne y accède ; le serveur pose ensuite un cookie techniquement nécessaire (acci_human, valable 12 heures, sans données personnelles). Aucun tiers n'intervient dans cette vérification. Elles sont supprimées dès qu'un appareil n'a plus rien envoyé pendant 30 jours, ou plus tôt sur demande. La carte du suivi charge la bibliothèque Leaflet depuis unpkg.com et les tuiles de carte d'OpenStreetMap ; votre adresse IP est alors transmise à ces services.",
    "priv4_h": "E-mail",
    "priv4_p": "Si vous écrivez un e-mail, vos données ne sont utilisées que pour répondre et pour la collaboration au projet, et ne sont pas transmises.",
    "priv5_h": "Vos droits",
    "priv5_p": "Selon la loi fédérale sur la protection des données (LPD), vous pouvez demander l'accès à vos données, leur rectification et leur effacement. Un e-mail à l'adresse ci-dessus suffit.",

    "footer_left": "AcciDetect · non commercial · licence MPL-2.0 · ébauche, pas pour les urgences réelles",
    "contact": "Contact",
}

ACCI = {
    "start": "Décollage 0:15",
    "tags": [["3:06", "Impact 8 g", 1], ["3:26", "« Tout va bien ? »", 0], ["4:06", "Sirène, plein volume", 1],
             ["4:26", "Alerte au contact 1", 1], ["7:26", "Alerte au contact 2", 1]],
    "steps": [["w", "Attendre", "Marche, course, vol ?", 20, "20 s"],
              ["q", "Confirmation", "« Tout va bien ? » avec vibration", 40, "40 s"],
              ["s", "Sirène", "plein volume", 20, "20 s"],
              ["c", "Contact 1", "alerte avec position", 180, "3 min"],
              ["c", "Contact 2 …", "sans confirmation", 180, "3 min"]],
    "tiers": [["Minimum", "GNSS + capteur de mouvement"], ["+ Baromètre", "vario, atterrissage"],
              ["+ Cartes", "terrain, atterrissages"], ["+ Trafic", "FLARM, FANET, OGN"]],
    "head": "Module",
    "planned": ", prévu",
    "rows": [["P1", "Phase de vol", "fonction de base"], ["P2", "Vario", "fonction de base"],
             ["C1", "Marche ou course", "levée d'alerte"], ["C2", "Nouveau vol", "levée d'alerte"],
             ["E1", "Impact violent", "scénario"], ["N1", "Longtemps sans déplacement", "scénario"],
             ["M1", "Comportement à l'atterrissage", "amplificateur / atténuateur"], ["E5", "Accident au décollage", "scénario"],
             ["F1", "Spirale, autorotation", "scénario"], ["F2", "Fermeture près du sol", "scénario"],
             ["F3", "Sous le parachute de secours", "scénario"], ["F4", "Collision", "scénario"],
             ["H2", "Téléphone perdu", "scénario"], ["E2", "Fin de vol au-dessus du sol", "amplificateur seul"],
             ["E3", "Terrain non atterrissable", "amplificateur"], ["E4", "Eau", "amplificateur"],
             ["M2", "Atterrissage connu", "atténuateur"], ["H1", "Téléphone posé", "atténuateur"]],
    "copy": ["Copier", "Copié", "Impossible"],
}
