# XanaOS — environnement Windows PocketNT pour Galaxy Z Flip6

XanaOS fait du bureau Windows fourni par PocketNT l'interface d'accueil principale du Samsung Galaxy Z Flip6 (SM-F741B). Tu déverrouilles le téléphone et retrouves directement le bureau Windows, sans devoir ouvrir PocketNT manuellement.

Ce dépôt est désormais consacré à ce seul projet :
- application Android basée sur le code amont de PocketNT ;
- bureau Windows déclaré comme activité HOME d’Android ;
- interface autorisée en portrait et paysage pour le téléphone pliable ;
- package Android indépendant : com.xanaos.launcher ;
- identité visuelle et nom d’application propres à XanaOS ;
- gestion des applications Android depuis le menu PocketNT : recherche, favoris, paramètres, désinstallation et raccourcis vers le bureau Windows ;
- fenêtres Android dans le bureau PocketNT en mode hybride : fenêtre Win32 si l'application rend correctement son contenu, sinon ouverture plein écran Android ; réglage Automatique / Fenêtre / Plein écran mémorisé par application ;
- diagnostic en direct des manettes Bluetooth/USB et filtre PocketNT plus tolérant ;
- moteur amont PocketNT épinglé sur la version stable v0.6.2 ;
- profils d'affichage intérieur et FlexWindow indépendants sur le Galaxy Z Flip6 ;
- reprise de XanaOS sur le FlexWindow documentée avec Lib Launcher ;
- vérification quotidienne des nouvelles versions de PocketNT et des SDK Android stables ;
- mises à jour XanaOS intégrées : téléchargement de l’APK, contrôle SHA-256 et confirmation Android ;
- APK officielles et sommes SHA-256 conservées dans les Releases publiques pour les installations de secours ;
- compilation, vérification et publication de l’APK XanaOS après validation.

## Ce que XanaOS est — et n’est pas

XanaOS est une application Android qui démarre le bureau Windows de PocketNT comme écran d’accueil principal. Ce n’est pas une ROM, un firmware Samsung, un remplacement d’Android/One UI ou une modification du bootloader. Le téléphone conserve Android, One UI, Knox et les mises à jour OTA Samsung.

Sur l’écran intérieur, le bureau Windows devient l’accueil lorsque XanaOS est choisi comme application d’accueil par défaut. L’écran externe FlexWindow reste géré par Samsung. [Lib Launcher](https://play.google.com/store/apps/details?id=com.libratech.liblauncher) peut proposer de reprendre XanaOS après fermeture du téléphone ; son mode de recopie du grand écran est expérimental et dépend d'un comportement système non public. Voir [docs/FLIP6.md](docs/FLIP6.md) et [l'analyse technique](docs/LIB-LAUNCHER-TECHNICAL-REVIEW.md).

## Applications Android

Depuis le menu PocketNT, **Applications Android** ouvre un catalogue à trois onglets : **Windows**, **Android** et **Favoris**. Un appui lance le helper `XanaOSAndroid.exe`, qui crée une vraie fenêtre Win32 dans le bureau PocketNT. L'application elle-même reste une activité Android sur un écran virtuel dédié ; ses images sont transmises à la fenêtre Windows. Les fenêtres utilisent donc le gestionnaire Win32 de PocketNT pour le déplacement, le redimensionnement, l'ordre Z, la barre des tâches et Alt+Tab. Les paramètres, favoris et désinstallations restent gérés par Android. Voir [docs/ANDROID-APPS.md](docs/ANDROID-APPS.md).

**Limites actuelles des fenêtres Android :** Android/One UI peut refuser l'exécution d'une application sur un écran virtuel non privilégié. Le tactile nécessite l'activation manuelle du service Contrôle tactile XanaOS dans Accessibilité. Le clavier, le presse-papiers, l'audio par application et les icônes Android natives dans la barre des tâches ne sont pas encore raccordés ; le rendu actuel copie les images via CPU. Aucune validation matérielle sur le Galaxy Z Flip6 n'est encore disponible. Voir [l'architecture des fenêtres intégrées](docs/ANDROID-WINDOWS-ARCHITECTURE.md).

### Ouverture des applications Android

Le catalogue utilise par défaut le mode **Automatique** : XanaOS tente une fenêtre Windows PocketNT, vérifie l'arrivée de contenu visible et bascule en plein écran Android si la tentative échoue. Le résultat est mémorisé par version de l'application. Un appui long sur une application permet de choisir Automatique, Toujours essayer en fenêtre ou Toujours en plein écran.

## Manettes Bluetooth et USB

XanaOS ajoute une page **Diagnostic manettes** qui affiche les périphériques d'entrée Android, leurs sources, leurs axes, les boutons reçus et la possibilité de tester le retour haptique. Le filtre PocketNT a été élargi : il ne dépend plus uniquement de la déclaration de `KEYCODE_BUTTON_A`, ce qui peut aider les manettes Bluetooth dont le profil Android diffère. L'entrée de la manette est ensuite transmise aux programmes Windows via la session PocketNT. Une validation avec une manette physique sur le Galaxy Z Flip6 reste nécessaire. Voir [docs/GAMEPADS.md](docs/GAMEPADS.md).

## Écran externe FlexWindow

Le compagnon recommandé pour le FlexWindow est **Lib Launcher - Z Flip**. Sa fonction « Continue apps after closing » peut proposer d'ouvrir XanaOS sur le FlexWindow après fermeture du téléphone (suggestion pendant cinq minutes, puis règles par application). « Keep open app » conserve une application déjà ouverte sur l'écran externe après extinction/réveil de celui-ci. Le mode « Main screen mirroring » est Premium, expérimental et repose sur un comportement système non public.

XanaOS conserve des profils d'affichage distincts pour l'écran intérieur et le FlexWindow : résolution Windows, échelle/DPI, format, zoom, lissage, étirement, ajustement clavier et marges. Passer sur le FlexWindow ne remplace donc pas les réglages enregistrés pour l'écran intérieur ; au dépliage, le profil intérieur est réappliqué. Il s'agit d'une seule session PocketNT qui change de surface et de profil, pas de deux bureaux indépendants actifs simultanément. La résolution Windows peut s'adapter temporairement au FlexWindow, et certaines fenêtres peuvent se réajuster au changement de résolution.

Voir [docs/DUAL-SCREEN.md](docs/DUAL-SCREEN.md), [docs/FLIP6.md](docs/FLIP6.md) et [l'analyse technique Lib Launcher](docs/LIB-LAUNCHER-TECHNICAL-REVIEW.md).

## Appareil cible

| Élément | Cible |
| --- | --- |
| Appareil | Samsung Galaxy Z Flip6 |
| Modèle principal | SM-F741B |
| Architecture | ARM64 / arm64-v8a |
| Base Android du téléphone | Android / One UI installé par Samsung |
| Version SDK de compilation suivie | Android stable le plus récent |
| Package XanaOS | com.xanaos.launcher |

La branche de mise à jour Samsung du SM-F741B a reçu Android 17 / One UI 9 dans la vague de décembre 2026. XanaOS suit les API Android stables indépendamment du calendrier OTA Samsung.

## Suivi des mises à jour

Le fichier upstream/versions.json est la source de vérité.

1. Chaque jour, GitHub Actions interroge la dernière release stable de everettjf/PocketNT.
2. Le même contrôle lit le dépôt officiel Android SDK et repère la dernière plateforme Android stable. Les versions Preview/Beta ne sont pas adoptées automatiquement.
3. En cas de changement, le workflow prépare une pull request : mise à jour du commit amont, de l’API de compilation et de la version XanaOS.
4. La CI construit l’application depuis le code amont épinglé, applique les modifications XanaOS, vérifie le manifeste HOME et compile l’APK.
5. Après fusion et avec la clé de signature configurée, une release vX.Y.Z est publiée dans ce dépôt.
6. L’application installée interroge l’API des releases publiques XanaOS. Lorsqu’une version stable plus récente est disponible, elle télécharge l’APK et SHA256SUMS.txt, vérifie le fichier, puis transmet l’installation à Android. Aucun jeton GitHub n’est intégré à l’APK.

La CI ne modifie pas automatiquement le target SDK lors de chaque nouvelle API. Elle met à jour le SDK de compilation et laisse le target SDK inchangé jusqu’à ce que les comportements Android aient été évalués. Cela évite d’activer des changements de permissions ou de comportement sans test.

## Compilation locale

Un hôte Linux x86-64 est recommandé pour compiler les composants natifs de PocketNT. Le téléphone ARM64 est la cible d’exécution, pas nécessairement la machine de compilation.

Prérequis de compilation : Java 21, Android SDK/NDK, Ninja et Zig.

~~~bash
git clone https://github.com/Yoyote84/XanaOS.git
cd XanaOS
git clone --depth 1 --branch v0.6.2 https://github.com/everettjf/PocketNT.git ../PocketNT
bash scripts/build-xanaos.sh ../PocketNT
~~~

Le workflow GitHub Actions automatise la préparation complète et renomme l’APK final en XanaOS-X.Y.Z.apk.

## Mises à jour et APK de secours

Depuis « More → Check for a new version », XanaOS vérifie la dernière Release stable du dépôt public. L’application peut aussi effectuer un contrôle quotidien. Elle télécharge la nouvelle APK dans son cache, vérifie son SHA-256, son identifiant et sa version, puis ouvre la confirmation native Android via PackageInstaller. La première utilisation peut demander d’autoriser XanaOS à installer des applications depuis cette source. Android garde toujours le contrôle de l’installation et de la validation de la signature.

Chaque Release publique conserve l’APK complète et SHA256SUMS.txt. Cette APK reste disponible même si XanaOS est désinstallé ou si ses données de cache sont supprimées. Les artefacts de test GitHub Actions ont une durée de conservation limitée et ne remplacent pas une Release officielle. Voir [docs/BUILD.md](docs/BUILD.md).

## Signature et mises à jour installables

Pour publier des APK qui peuvent mettre à jour une installation XanaOS existante, il faut conserver **la même clé de signature**.

Créer une clé privée une seule fois, la sauvegarder hors du dépôt et enregistrer ces secrets dans GitHub Actions :
- XANAOS_SIGNING_KEYSTORE_BASE64
- XANAOS_SIGNING_KEY_ALIAS
- XANAOS_SIGNING_KEY_PASSWORD

Sans ces secrets, la CI produit un APK de test signé avec une clé temporaire et ne publie pas de release officielle. Une clé différente ne peut pas mettre à jour une application déjà installée. Voir docs/BUILD.md.

## Limites à connaître

- PocketNT demande un téléphone ARM64, une version Android prise en charge, suffisamment d’espace libre et une licence Windows 11. Les besoins exacts sont ceux de la version amont épinglée.
- Le moteur vérifie les propriétés mémoire et graphiques du téléphone au démarrage. La compatibilité du GPU Adreno et de la taille des pages mémoire doit être confirmée sur le SM-F741B réel.
- Le launcher intérieur sera proposé par le sélecteur d’application d’accueil Android. L’écran externe Samsung est un cas distinct et n’est pas remplaçable par XanaOS.
- Les mises à jour d’Android/One UI restent distribuées et installées par Samsung dans Paramètres → Mise à jour logicielle. XanaOS surveille les API Android et s’y adapte ; il ne remplace pas l’OTA Samsung.

## Licence et attribution

XanaOS est une version modifiée du projet PocketNT. Le code amont reste soumis à GPL-3.0 et aux conditions supplémentaires concernant le nom et l’icône. XanaOS utilise un nom, une icône et un identifiant Android différents. Les auteurs amont ne sont pas présentés comme auteurs, validateurs ou soutiens de XanaOS.

Voir LICENSE, ADDITIONAL-TERMS.md et UPSTREAM.md.
