# Catalogue et gestion des applications Android

Le menu PocketNT ouvre **Applications Android**, un catalogue avec trois onglets : **Windows**, **Android** et **Favoris**. L'onglet Windows ouvre le catalogue existant de PocketNT qui liste les programmes Windows installés ; l'onglet Android affiche les applications du téléphone ; Favoris filtre les applications Android épinglées. L'onglet Android liste les activités de lancement visibles via les filtres `MAIN` et `LAUNCHER`. Aucune permission globale `QUERY_ALL_PACKAGES` n'est demandée.

## Utilisation

- Appui simple : lancer l'application. Elle s'exécute comme application Android native au-dessus du bureau PocketNT.
- Appui long : ouvrir son menu de gestion.
- **Paramètres de l'application** : ouvrir directement la fiche Android de l'application (stockage, autorisations, notifications et autres options proposées par le système).
- **Désinstaller** : demander à Android d'ouvrir son interface système de confirmation. XanaOS ne désinstalle pas silencieusement les applications.
- **Favoris** : ajouter ou retirer une application de la rubrique Favoris. La sélection est stockée localement dans les préférences XanaOS.
- **Créer un raccourci sur le bureau Windows** : ajouter un fichier batch au bureau Windows virtuel. Lorsqu'il est lancé dans Windows, il dépose une demande locale que le pont Android actif de XanaOS consomme et utilise pour lancer l'application correspondante.

## Limites d'intégration

Les applications Android ne deviennent pas des exécutables Windows et ne sont pas exécutées dans une fenêtre Win32. Le raccourci du bureau est un lanceur Windows qui demande à l'hôte Android d'ouvrir une activité Android. Les fenêtres et le rendu de l'application restent gérés par Android.

Les raccourcis sont créés dans `C:\Users\user\Desktop` du disque C: virtuel de PocketNT. Le pont ne surveille les demandes que lorsque le bureau XanaOS est au premier plan ; il s'arrête lorsque l'application quitte le premier plan. Une demande non traitée reste dans le dossier local jusqu'au retour du bureau.

## Confidentialité

Le catalogue utilise la visibilité limitée déclarée dans le manifeste : seules les activités de lancement exposées par Android sont affichées. Il ne demande pas l'accès global aux paquets installés.


## Évolution prévue : fenêtres intégrées à PocketNT

Le catalogue et le lancement natif décrits ci-dessus constituent le comportement de compatibilité actuel. L'objectif suivant est de présenter chaque application Android comme une fenêtre du bureau Windows PocketNT, avec composition dans le même ordre Z que les fenêtres Win32 et routage des entrées vers une tâche Android dédiée. Cette intégration n'est pas encore implémentée : elle nécessite une passerelle de surfaces et une extension du compositeur win32k, pas seulement un changement du catalogue ou du lanceur.

L'architecture et le plan de réalisation sont documentés dans [ANDROID-WINDOWS-ARCHITECTURE.md](ANDROID-WINDOWS-ARCHITECTURE.md).