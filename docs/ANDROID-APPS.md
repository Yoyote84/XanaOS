# Catalogue et gestion des applications Android

Le menu PocketNT ouvre **Applications Android**, avec trois onglets : **Windows**, **Android** et **Favoris**. Windows liste les programmes installés dans PocketNT ; Android liste les activités Android visibles avec `MAIN` et `LAUNCHER` ; Favoris filtre les applications Android épinglées. XanaOS ne demande pas `QUERY_ALL_PACKAGES`.

Le catalogue se rafraîchit au retour à l'écran et écoute aussi les événements Android d'installation, de remplacement, d'activation et de suppression des paquets. Après un événement, il attend 350 ms avant de relire PackageManager afin d'éviter de récupérer une liste encore momentanément obsolète. Une nouvelle application qui expose une activité `MAIN`/`LAUNCHER` apparaît donc sans réinstaller XanaOS ni relancer manuellement le catalogue. Chaque entrée Android utilise le mode d'ouverture configuré. Par défaut, **Automatique** tente une fenêtre Win32 PocketNT ; si Android refuse l'écran secondaire ou si aucune image exploitable n'arrive, XanaOS ferme la fenêtre provisoire et ouvre l'application normalement en plein écran sur le téléphone. Le résultat est mémorisé par version de l'application : une mise à jour déclenche un nouvel essai. L'application n'est pas lancée automatiquement dès son installation : elle est disponible dans le catalogue et s'ouvre lorsqu'on la sélectionne.

## Ouvrir une application dans le bureau Windows

Un appui sur une application met d'abord la commande en attente, puis revient au bureau PocketNT. `MainActivity` transmet la commande au shell seulement après avoir repris le premier plan et vérifié que la session Windows est prête. Cela évite d'envoyer une commande à la session pendant que l'activité du bureau est encore en pause. PocketNT lance alors `C:\Windows\System32\XanaOSAndroid.exe`. Ce helper crée une vraie fenêtre Win32 de premier niveau ; son titre reprend le nom de l'application. PocketNT gère ensuite le cadre, la barre de titre, le déplacement, le redimensionnement, l'ordre Z, la barre des tâches et Alt+Tab comme pour un programme Windows ordinaire.

Le contenu de la fenêtre n'est pas un exécutable Windows : il provient de la véritable activité Android lancée sur un écran virtuel dédié. XanaOS capture les images de cet écran puis les transmet au helper Win32 par un fichier partagé. Les données, autorisations, notifications et cycle de vie de l'application restent ceux d'Android.

## Actions du catalogue

- **Appui simple** : ouvrir l'application selon son mode d'ouverture (Automatique par défaut).
- **Appui long → Mode d'ouverture** : choisir **Automatique**, **Toujours essayer en fenêtre** ou **Toujours en plein écran**. Le choix est mémorisé séparément pour chaque application.
- **Appui long → Paramètres** : ouvrir la fiche Android de l'application.
- **Appui long → Désinstaller** : demander à Android d'afficher sa confirmation système.
- **Appui long → Favori** : ajouter ou retirer l'application de la liste des favoris.
- **Appui long → Créer un raccourci** : ajouter un fichier batch au bureau Windows ; il lance le même helper Win32.
- **Activer le contrôle tactile** : ouvrir les paramètres Accessibilité pour permettre au service Contrôle tactile XanaOS d'envoyer des gestes vers l'écran virtuel.

## Contrôle tactile

Le tactile nécessite l'activation manuelle du service **Contrôle tactile XanaOS** dans Paramètres Android → Accessibilité. Le service ne demande pas l'accès au contenu des fenêtres (`canRetrieveWindowContent=false`) ; il utilise uniquement la capacité d'envoyer des gestes. Le prototype prend en charge les clics, glissements, appuis longs et défilements.

## Détection et repli

En mode Automatique, XanaOS distingue un refus immédiat d'un lancement qui n'arrive pas à dessiner sur l'écran virtuel. Après huit secondes sans contenu visible, l'application est ouverte normalement sur l'écran principal. Les applications ainsi détectées comme incompatibles sont ouvertes directement en plein écran la fois suivante. Le résultat est associé à la version et à la date de mise à jour du paquet ; une mise à jour réactive le test.

Le mode **Toujours essayer en fenêtre** désactive ce repli et garde un message d'erreur dans la fenêtre. Le mode **Toujours en plein écran** ne crée pas d'écran virtuel. On peut rétablir le comportement adaptatif à tout moment en choisissant Automatique.

Certaines applications n'acceptent pas les écrans secondaires, le redimensionnement ou la capture d'écran (DRM, `FLAG_SECURE`, certaines banques et certains jeux). Elles restent néanmoins lançables en plein écran normal.

Le prototype n'injecte pas encore le clavier ou l'IME Windows dans l'application Android. Le presse-papiers et le routage audio par application ne sont pas encore synchronisés. L'icône affichée dans la barre des tâches est actuellement l'icône générique du helper ; le titre de la fenêtre utilise le nom Android. Le rendu copie les pixels via ImageReader et un fichier mappé CPU ; une voie GPU sera nécessaire pour optimiser la fluidité et la batterie.

## Confidentialité

Le catalogue utilise la visibilité limitée déclarée dans le manifeste : seules les activités de lancement exposées par Android sont affichées. Il ne demande pas l'accès global aux applications installées. Le service d'accessibilité ne lit pas le contenu des écrans et doit être activé manuellement.

Voir [ANDROID-WINDOWS-ARCHITECTURE.md](ANDROID-WINDOWS-ARCHITECTURE.md) pour le protocole, les composants natifs et les tests matériels restants.
