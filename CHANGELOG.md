# Historique XanaOS

## 0.3.0 — 2027-01-02

- Met à jour le moteur Windows vers PocketNT v0.6.5 (commit `e030b4b3ea4328b6d4c7272efcda9c33606b5336`).
- Préserve les pilotes vidéo, caméra et capture : `pntvideo`, `pntcamera`, `pntmf`, `pntdevenum` et `pntcapture`, pour ARM64/x64 et x86.
- Vérifie leur présence dans les assets APK et leur copie par `Kernel.updatePrograms()` dans les rootfs Windows existants.
- Intègre les améliorations amont : caméra dans les applications Windows, lecteurs SD/USB montés par Android, barre des tâches enrichie, bureaux virtuels et corrections de stabilité/compatibilité.
- Conserve Android compile SDK 36, target SDK 36 et min SDK 26 ; aucune hausse du niveau Android cible n'est introduite.
- Corrige le nom d'application dans le chemin de build PocketNT personnalisé pour garantir le libellé Android `XanaOS` après compilation.

## 0.2.3

- Ajoute trois modes d'ouverture par application : Automatique, Toujours essayer en fenêtre et Toujours en plein écran.
- En mode Automatique, vérifie le contenu rendu sur l'écran virtuel ; en cas de refus ou d'écran inutilisable, ouvre l'application normalement en plein écran.
- Mémorise le résultat par version de l'application et retente automatiquement après une mise à jour.
- Ferme la fenêtre Win32 provisoire après le repli plein écran et affiche une notification explicite.

## 0.2.2

- Met en attente l'ouverture d'une application Android et ne transmet la commande Win32 qu'après le retour de MainActivity au premier plan.
- Réessaie brièvement lorsque la session PocketNT n'est pas encore prête et affiche une erreur si le lancement ne peut pas être transmis.
- Diffère de 350 ms l'actualisation du catalogue après les broadcasts de paquets pour éviter de lire une liste d'applications momentanément obsolète.
- Ajoute des contrôles de régression sur l'ordre de lancement et le rafraîchissement du catalogue.

## 0.2.1

- Actualise automatiquement le catalogue Android lors de l'installation, du remplacement, de l'activation ou de la suppression d'une application.
- Toute application Android lançable découverte dans le catalogue utilise le chemin d'ouverture en fenêtre Win32 PocketNT.
- Corrige le lancement des applications Android sur écran virtuel : contexte de l'activité XanaOS visible et appel sur le thread principal Android.
- Ajoute des contrôles de régression empêchant un retour au lancement depuis le contexte global de l'application.
- Ajoute des fenêtres Android hébergées dans de véritables fenêtres Win32 PocketNT via un helper ARM64, un écran virtuel Android et un flux d'images partagé.
- Ajoute le transfert tactile facultatif vers l'écran virtuel via un service d'accessibilité sans lecture du contenu des fenêtres.
- Corrige la compilation du routage tactile réflexif et l'utilisation de Surface.isValid().
- Renforce les tests de régression pour ces API Android.
- Remplace le téléchargement via navigateur par un programme de mise à jour intégré aux releases publiques XanaOS.
- Recherche la dernière release stable du dépôt GitHub public et compare les versions sémantiques.
- Télécharge l’APK dans le cache avec progression et possibilité d’annuler.
- Vérifie SHA-256, identifiant de paquet et version de l’APK avant installation.
- Prépare une session PackageInstaller et laisse Android afficher sa confirmation.
- Demande l’autorisation Android d’installer les mises à jour provenant de XanaOS.
- Publie SHA256SUMS.txt avec chaque APK officielle pour les vérifications et les récupérations.
- Conserve l’APK de chaque version dans les Releases GitHub comme support d’installation propre.

## 0.2.0

- Mise à jour du moteur PocketNT vers la version stable v0.5.5.
- Catalogue Android enrichi : favoris, menu d'actions, fiche de paramètres Android et désinstallation confirmée par le système.
- Création de lanceurs batch sur le bureau Windows virtuel pour démarrer les applications Android via un pont local XanaOS.
- Diagnostic des manettes Bluetooth/USB, affichage des sources, axes, boutons et test de vibration.
- Filtre amont des manettes assoupli pour ne plus exiger uniquement KEYCODE_BUTTON_A.
- Vérifications de compilation étendues au catalogue, aux raccourcis et au diagnostic des manettes.

## 0.1.0

- Première base XanaOS dédiée au Galaxy Z Flip6.
- Préparation de PocketNT en launcher Android HOME.
- Autorisation de l’orientation portrait et paysage.
- Identité applicative et icône propres à XanaOS.
- Vérification automatisée des releases PocketNT et des SDK Android stables.
- Publication conditionnée à une clé de signature persistante.
