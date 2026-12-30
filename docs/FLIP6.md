# Intégration Galaxy Z Flip6

## Écran intérieur : bureau XanaOS principal

L’activité principale de PocketNT est déclarée comme activité HOME et reste aussi accessible depuis le tiroir d’applications. Après avoir choisi XanaOS comme application d’accueil par défaut, le bouton Accueil ramène au bureau Windows sur l’écran intérieur.

L’activité est redimensionnable et utilise `fullSensor` au lieu du verrouillage paysage de PocketNT. Android et One UI peuvent ainsi lui transmettre les dimensions et l’orientation disponibles. Le moteur Windows doit néanmoins être testé en portrait sur l’écran intérieur 22:9.

## Écran externe : FlexWindow

**Oui, XanaOS peut être lancé sur l’écran externe comme une application plein écran.** La méthode recommandée pour le Z Flip6 est le widget de lancement de Good Lock / MultiStar. Il ne faut toutefois pas confondre cela avec le remplacement de l’accueil système FlexWindow : Samsung garde la main sur l’écran de couverture, ses widgets, son écran verrouillé et son accueil.

### Méthode recommandée : Good Lock + MultiStar

1. Ouvrir le Galaxy Store et installer **Good Lock**.
2. Dans Good Lock, ouvrir **Life up**, puis installer et ouvrir **MultiStar**.
3. Aller dans **I ♡ Galaxy Foldable** → **Launcher Widget**.
4. Dans la liste, sélectionner **XanaOS** puis activer le widget de lancement.
5. Ouvrir **Paramètres → Écran externe → Widgets**.
6. Ajouter le widget **MultiStar / Good Lock Launcher**.
7. Replier le téléphone, afficher le FlexWindow, faire défiler les widgets jusqu'au lanceur et toucher **XanaOS**.

Les intitulés peuvent légèrement varier suivant la version de One UI et de Good Lock. Si XanaOS n'apparaît pas dans MultiStar, vérifier que l'APK est installée et que l'activité principale reste déclarée avec les catégories Android `MAIN` et `LAUNCHER`.

### Autre méthode : Laboratoires Samsung

Ouvrir **Paramètres → Fonctionnalités avancées → Labs → Applications autorisées sur l'écran externe** et activer les applications proposées. Cette liste est définie par Samsung et ne présente pas nécessairement toutes les applications installées : ne pas considérer l'absence de XanaOS dans cette liste comme une erreur du manifeste.

### Ce que cette intégration permet — et ne permet pas

- MultiStar sert de point d'entrée pour démarrer XanaOS sur le FlexWindow.
- Une fois démarré, PocketNT dessine son bureau Windows dans l'activité redimensionnable de XanaOS.
- Les applications Android du catalogue s'ouvrent comme activités Android natives au-dessus de PocketNT.
- Le bouton Accueil du FlexWindow peut ramener à l'accueil Samsung : XanaOS ne remplace pas l'accueil système externe.
- Samsung/One UI décide quelles applications peuvent être lancées sur le FlexWindow. XanaOS ne peut pas forcer l'autorisation ni sélectionner un écran externe avec une API privée.
- Le passage écran fermé ↔ écran ouvert peut redimensionner ou recréer l'activité. La continuité exacte, la lisibilité du bureau Windows, les commandes tactiles et le rendu GPU doivent être testés sur le SM-F741B réel.

La compatibilité de l'écran externe n'est donc pas déclarée validée par une simple compilation. Le test doit être effectué sur le téléphone avec sa version réelle de One UI.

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
