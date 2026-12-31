# Intégration Galaxy Z Flip6

## Écran intérieur : bureau XanaOS principal

L’activité principale de PocketNT est déclarée comme activité HOME et reste aussi accessible depuis le tiroir d’applications. Après avoir choisi XanaOS comme application d’accueil par défaut, le bouton Accueil ramène au bureau Windows sur l’écran intérieur.

L’activité est redimensionnable et utilise `fullSensor` au lieu du verrouillage paysage de PocketNT. Android et One UI peuvent ainsi lui transmettre les dimensions et l’orientation disponibles. Le moteur Windows doit néanmoins être testé en portrait sur l’écran intérieur 22:9.

## Écran externe : FlexWindow avec Lib Launcher

Le compagnon recommandé pour le FlexWindow du Galaxy Z Flip6 est **[Lib Launcher - Z Flip](https://play.google.com/store/apps/details?id=com.libratech.liblauncher)** de Libra tech. Il fournit un accueil de couverture, un tiroir d'applications, des applications récentes, des widgets et des commandes flottantes. Il ne remplace pas l'accueil système Samsung.

### Reprendre XanaOS depuis l'écran intérieur

Lib Launcher propose **Continue apps after closing**. Depuis la version 1.3.0, il peut afficher sur le FlexWindow une suggestion de l'application utilisée sur l'écran intérieur avant fermeture. La suggestion est disponible pendant les cinq minutes qui suivent la fermeture. La toucher lance l'application sur l'écran externe. Des règles par application permettent ensuite de toujours continuer une application automatiquement.

Procédure :
1. Installer Lib Launcher depuis Google Play.
2. Ouvrir ses paramètres et autoriser **Usage access** (accès aux données d'utilisation).
3. Dans **When the cover screen turns on**, activer **Continue apps after closing**.
4. Dans **Per-app settings**, choisir XanaOS et régler le comportement de reprise (suggestion ou lancement automatique si cette option est proposée).
5. Téléphone ouvert, lancer XanaOS et attendre que le bureau PocketNT soit visible.
6. Fermer le téléphone et réveiller le FlexWindow dans les cinq minutes.
7. Toucher **Continue XanaOS** si la suggestion apparaît. Vérifier que le bureau PocketNT s'affiche et que ses contrôles restent utilisables.

Cette fonction se base sur l'application récemment utilisée et la relance sur le FlexWindow. Ce n'est pas une garantie que l'instance Activity exacte et chaque fenêtre Windows soient transférées sans changement : le test réel reste obligatoire.

### Conserver une application déjà ouverte sur le FlexWindow

Ne pas confondre cette reprise avec **Keep open app**. Ajoutée en version 1.3.8, cette option garde l'application déjà ouverte sur le FlexWindow lorsque l'écran de couverture s'éteint puis se rallume, pendant 30 secondes, 1 minute, 5 minutes ou toujours. Elle ne sert pas à déplacer XanaOS de l'écran intérieur vers l'extérieur.

### Recopier l'écran intérieur : Main screen mirroring

Lib Launcher propose également **Main screen mirroring**, une recopie du grand écran vers le FlexWindow avec relais des interactions tactiles.

- La fonction est Premium et expérimentale.
- La capture utilise MediaProjection ; Android demande l'autorisation de partage d'écran à chaque démarrage.
- L'accessibilité est requise pour relayer les interactions tactiles.
- Le développeur précise que le mécanisme de recopie repose sur un comportement système qui n'est pas une API publique et qui peut cesser de fonctionner après une mise à jour Android/One UI.
- La recopie se termine lorsque le téléphone est déplié.

Cette recopie peut être testée comme solution expérimentale pour visualiser le bureau PocketNT, mais elle ne doit pas devenir le mode principal de XanaOS tant que le relais tactile et la stabilité sur le SM-F741B ne sont pas validés.

### Réglages à éviter

Ne pas sélectionner **Lib Launcher lui-même** dans Good Lock → MultiStar → I ♡ Galaxy Foldable → Launcher Widget, et retirer le widget Good Lock Launcher de l'écran de couverture s'il est présent. La FAQ officielle indique que cette association peut empêcher certaines applications de s'ouvrir ou comprimer l'accueil Lib Launcher.

La FAQ précise que sur un Z Flip6 sous One UI 9, les applications évitent déjà la zone des caméras ; il n'est pas nécessaire de les ajouter à MultiStar pour ce motif.

### Limites système à connaître

- Lib Launcher ne remplace pas le FlexWindow Samsung ni son écran verrouillé.
- Samsung garde le contrôle de l'action Accueil par défaut.
- Les accès Usage Access, affichage par-dessus les autres applications, notifications et accessibilité ont des objectifs distincts. N'accorder que ceux nécessaires à la fonction utilisée.
- Les widgets Android peuvent ne pas tous être adaptés à la petite surface.
- XanaOS doit rester redimensionnable et autoriser toutes les orientations, sans supposer qu'il contrôle le matériel du FlexWindow.

### Parcours de test recommandé

1. Installer une version de XanaOS signée avec la même clé que l'installation existante.
2. Vérifier que XanaOS est l'accueil principal lorsque le téléphone est ouvert.
3. Installer Lib Launcher et accorder Usage access.
4. Ajouter XanaOS à la règle **Continue apps after closing**.
5. Lancer XanaOS sur l'écran intérieur, fermer le téléphone et essayer la suggestion dans les cinq minutes.
6. Vérifier orientation, dimensions, clavier, commandes PocketNT, fenêtres Windows et consommation.
7. Tester séparément **Keep open app** pour une application lancée sur le FlexWindow.
8. En dernier recours seulement, tester **Main screen mirroring** en acceptant explicitement la capture d'écran.

Voir aussi [l'analyse technique de Lib Launcher](LIB-LAUNCHER-TECHNICAL-REVIEW.md).

Références :
- [Lib Launcher — site officiel et fonctions](https://libratech-lab.com/en/liblauncher/)
- [Lib Launcher — FAQ officielle](https://libratech-lab.com/en/liblauncher/help/)
- [Lib Launcher — historique des versions](https://libratech-lab.com/en/liblauncher/updates/)
- [Lib Launcher — Google Play](https://play.google.com/store/apps/details?id=com.libratech.liblauncher)

## Profils indépendants des deux écrans

XanaOS détecte le panneau actif sur le SM-F741B et conserve deux groupes de préférences distincts. La résolution, l'échelle Windows, le format du bureau, le zoom, l'étirement, le lissage, l'ajustement du clavier et les marges de sécurité du FlexWindow ne remplacent pas ceux de l'écran intérieur.

En repliant le téléphone, le profil FlexWindow est appliqué. En le dépliant, le profil intérieur est rétabli. La session PocketNT reste la même tant que son processus reste actif. La résolution Windows peut s'adapter temporairement au FlexWindow, puis revenir à celle de l'écran intérieur. Windows peut ajuster certaines fenêtres lors de ce changement de résolution.

Ce sont deux profils de la même session, pas deux bureaux indépendants actifs simultanément. Voir [Profils d'affichage intérieur et FlexWindow](DUAL-SCREEN.md).

## Pourquoi l'application est redimensionnable

Les activités `MainActivity` et `AndroidAppsActivity` doivent rester redimensionnables et utiliser une orientation libre. C'est nécessaire pour que Samsung puisse leur fournir l'espace disponible sur l'écran externe et pour que le catalogue Android se réorganise avec la largeur. L'application ne doit jamais coder en dur un identifiant d'écran ou tenter de prendre le contrôle du FlexWindow.

## Vérifications physiques indispensables

1. Installer un APK XanaOS signé.
2. Choisir XanaOS dans **Paramètres → Applications → Choisir les applications par défaut → Application d'accueil**.
3. Appuyer sur Accueil, verrouiller/déverrouiller, redémarrer puis revenir à l'accueil intérieur.
4. Ouvrir le catalogue **Applications Android**, rechercher une application, la lancer puis revenir au bureau.
5. Configurer Lib Launcher pour reprendre XanaOS, replier le téléphone et démarrer XanaOS depuis le FlexWindow.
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
