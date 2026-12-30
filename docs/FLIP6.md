# Intégration Galaxy Z Flip6

## Écran intérieur : bureau XanaOS principal

L’activité principale de PocketNT est déclarée comme activité HOME et reste aussi accessible depuis le tiroir d’applications. Après avoir choisi XanaOS comme application d’accueil par défaut, le bouton Accueil ramène au bureau Windows sur l’écran intérieur.

L’activité est redimensionnable et utilise `fullSensor` au lieu du verrouillage paysage de PocketNT. Android et One UI peuvent ainsi lui transmettre les dimensions et l’orientation disponibles. Le moteur Windows doit néanmoins être testé en portrait sur l’écran intérieur 22:9.

## Écran externe : FlexWindow avec Lib Launcher

Le compagnon recommandé pour l'écran de couverture du Galaxy Z Flip6 est **[Lib Launcher - Z Flip](https://play.google.com/store/apps/details?id=com.libratech.liblauncher)** de Libra tech. Il est conçu pour le FlexWindow : écran d'accueil personnalisable, applications, widgets, dossiers, recherche, applications récentes et raccourcis flottants.

La fiche officielle indique la compatibilité Android 16/17 et One UI 8.5/9. Le développeur indique avoir testé l'application sur le Flip6. Lib Launcher est une application compagnon indépendante : ce n'est pas le bureau Windows et il ne remplace pas l'accueil système Samsung.

### Deux façons d'afficher XanaOS sur le FlexWindow

**A. Continuer XanaOS après avoir fermé le téléphone — méthode à tester en premier**

1. Installer Lib Launcher depuis Google Play et terminer son assistant de configuration.
2. Sur l'écran intérieur, démarrer XanaOS et attendre que le bureau PocketNT soit visible.
3. Replier le Galaxy Z Flip6 et réveiller le FlexWindow dans le délai configuré.
4. Dans Lib Launcher, utiliser l'action **Continue XanaOS** si elle apparaît.
5. Pour rendre le comportement automatique : Lib Launcher → Settings → When the cover screen turns on → Per-app settings → XanaOS, puis choisir le comportement Always / toujours continuer.
6. Si le FlexWindow revient à l'accueil Lib au lieu de reprendre XanaOS, vérifier **Keep open app** et **Auto-open Home on wake** dans les mêmes paramètres.

Cette fonction est conçue pour rouvrir sur l'écran externe l'application utilisée sur l'écran principal. Elle repose sur les informations d'application utilisées localement par Lib Launcher. La continuité de PocketNT doit être validée sur le téléphone réel : son bureau Windows doit se redimensionner correctement à la petite surface du FlexWindow.

**B. Recopier l'écran principal sur le FlexWindow — solution de repli**

Lib Launcher propose **Main screen mirroring**. Cette fonction affiche et relaie les interactions de l'écran principal vers le FlexWindow ; elle pourrait donc montrer le bureau PocketNT déjà lancé au lieu de tenter de le relancer dans une fenêtre externe.

- La recopie est une fonction Premium. Le développeur permet aussi de débloquer Premium temporairement en regardant une publicité intégrée.
- Elle est expérimentale et s'appuie sur un comportement système qui n'est pas une API publique ; une mise à jour One UI/Android peut la casser.
- Android demande une autorisation de capture d'écran à chaque démarrage de la recopie.
- Le contrôle tactile relayé nécessite également le service d'accessibilité de Lib Launcher.
- La recopie ne doit pas être considérée comme une fonction validée ou garantie.

### Réglages à éviter

**Ne pas sélectionner Lib Launcher lui-même dans Good Lock → MultiStar → I ♡ Galaxy Foldable → Launcher Widget, et ne pas ajouter son widget Good Lock Launcher à l'écran externe.** La FAQ officielle de Lib Launcher indique que cette combinaison peut empêcher les applications de s'ouvrir sur le FlexWindow ou comprimer son écran d'accueil.

La FAQ précise également que, sur un Z Flip6 avec One UI 9, les applications s'adaptent déjà à la zone des caméras : il n'est pas nécessaire de les inscrire à MultiStar pour ce motif.

### Limites système à connaître

- Lib Launcher ne remplace pas le FlexWindow Samsung ni son écran verrouillé.
- Samsung garde le contrôle de l'action Accueil par défaut. Lib propose une barre de navigation expérimentale qui peut ramener à son propre accueil ; elle nécessite son service d'accessibilité.
- La fonction de recopie utilise MediaProjection et l'accessibilité ; elle ne doit pas être confondue avec un second écran Android indépendant.
- Les widgets peuvent ne pas tous s'afficher correctement sur le petit écran.
- XanaOS doit rester redimensionnable et autoriser toutes les orientations, sans supposer qu'il contrôle le matériel du FlexWindow.

### Parcours de test recommandé pour XanaOS

1. Installer une version de XanaOS avec la même signature que la version déjà présente.
2. Vérifier que XanaOS fonctionne comme accueil principal lorsque le téléphone est ouvert.
3. Installer Lib Launcher et lui accorder uniquement les accès nécessaires à la fonction testée.
4. Ajouter XanaOS à l'accueil de Lib Launcher.
5. Lancer XanaOS sur l'écran intérieur, replier le téléphone et essayer **Continue XanaOS**.
6. Vérifier le retour au bureau, l'orientation, le clavier, les boutons, la taille du bureau Windows et la consommation.
7. Si la reprise directe ne fonctionne pas, tester séparément **Main screen mirroring** en acceptant explicitement la capture d'écran.
8. Déplier le téléphone et vérifier que le bureau revient correctement sur l'écran intérieur.

Références :
- [Lib Launcher — site officiel et fonctions](https://libratech-lab.com/en/liblauncher/)
- [Lib Launcher — FAQ officielle](https://libratech-lab.com/en/liblauncher/help/)
- [Lib Launcher — historique des versions](https://libratech-lab.com/en/liblauncher/updates/)
- [Lib Launcher — Google Play](https://play.google.com/store/apps/details?id=com.libratech.liblauncher)

## Pourquoi l'application est redimensionnable

Les activités `MainActivity` et `AndroidAppsActivity` doivent rester redimensionnables et utiliser une orientation libre. C'est nécessaire pour que Samsung puisse leur fournir l'espace disponible sur l'écran externe et pour que le catalogue Android se réorganise avec la largeur. L'application ne doit jamais coder en dur un identifiant d'écran ou tenter de prendre le contrôle du FlexWindow.

## Vérifications physiques indispensables

1. Installer un APK XanaOS signé.
2. Choisir XanaOS dans **Paramètres → Applications → Choisir les applications par défaut → Application d'accueil**.
3. Appuyer sur Accueil, verrouiller/déverrouiller, redémarrer puis revenir à l'accueil intérieur.
4. Ouvrir le catalogue **Applications Android**, rechercher une application, la lancer puis revenir au bureau.
5. Configurer MultiStar avec XanaOS, replier le téléphone et démarrer XanaOS depuis le widget de couverture.
6. Vérifier la lisibilité, les dimensions, le clavier, les boutons, les fenêtres et la zone de caméra du FlexWindow.
7. Déplier le téléphone pendant que XanaOS fonctionne et vérifier si l'activité reprend correctement sur l'écran intérieur.
8. Vérifier séparément mémoire, température, Vulkan et taille des pages mémoire.

## Compatibilité du moteur

Le démarrage du moteur doit vérifier :
- architecture ARM64 ;
- taille des pages mémoire prise en charge par la version PocketNT ;
- disponibilité du pilote Vulkan attendu ;
- espace libre suffisant pour Windows et les fichiers temporaires.

Si le moteur amont refuse de démarrer sur une propriété du SM-F741B, XanaOS ne doit pas masquer ce diagnostic ni prétendre que le matériel est compatible.

## Références Samsung et Android

- Samsung France — [Utiliser l'écran externe de la gamme Z Flip](https://www.samsung.com/fr/support/mobile-devices/comment-utiliser-lecran-externe-de-la-gamme-z-flip/)
- Samsung — [FlexWindow du Galaxy Z Flip6](https://www.samsung.com/us/support/answer/ANS10003463/)
- Samsung Developer — [App continuity](https://developer.samsung.com/galaxy-z/app-continuity.html)
- Android Open Source Project — [Pratiques recommandées pour plusieurs écrans](https://source.android.com/docs/core/display/multi_display/recommended-practices)
