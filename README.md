# XanaOS — launcher Windows pour Galaxy Z Flip6

XanaOS transforme le bureau Windows du moteur PocketNT en **écran d’accueil Android principal** pour le Samsung Galaxy Z Flip6 (SM-F741B).

Ce dépôt est désormais consacré à ce seul projet :
- application Android basée sur le code amont de PocketNT ;
- bureau Windows déclaré comme activité HOME d’Android ;
- interface autorisée en portrait et paysage pour le téléphone pliable ;
- package Android indépendant : com.xanaos.launcher ;
- identité visuelle et nom d’application propres à XanaOS ;
- catalogue des applications Android lançables, accessible depuis le menu PocketNT ;
- vérification quotidienne des nouvelles versions de PocketNT et des SDK Android stables ;
- compilation et publication de l’APK XanaOS après validation.

## Ce que XanaOS est — et n’est pas

XanaOS est une **application launcher Android**. Ce n’est pas une ROM, un firmware Samsung, un remplacement de One UI ou une modification du bootloader. Le téléphone conserve Android, One UI, Knox et les mises à jour OTA Samsung.

Le bureau Windows devient l’accueil sur l’écran intérieur lorsque XanaOS est choisi comme application d’accueil par défaut. La disponibilité d’un launcher tiers sur l’écran de couverture FlexWindow dépend de l’implémentation Samsung : Android ne permet pas à une application ordinaire de remplacer à elle seule toute l’interface système de l’écran externe. Cette partie doit être vérifiée sur le téléphone réel.

## Applications Android

Depuis le menu de commandes du bureau PocketNT, l'entrée **Applications Android** ouvre un catalogue des applications installées et lançables sur le téléphone. La recherche filtre les noms et les identifiants de paquet. Un appui lance l'application Android native ; elle apparaît au-dessus du bureau PocketNT et n'est pas transformée en programme Windows. Le bouton de retour au bureau revient à XanaOS. Le manifeste ne demande pas `QUERY_ALL_PACKAGES` : il ne rend visibles que les activités déclarées comme lanceurs Android. Voir [docs/ANDROID-APPS.md](docs/ANDROID-APPS.md).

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
6. L’application installée vérifie les releases XanaOS et ouvre l’installateur Android pour une mise à jour signée. **Le dépôt étant actuellement privé, ce contrôle embarqué ne pourra fonctionner qu’après publication d’un flux public de mises à jour ou ouverture publique des releases. Aucun jeton privé ne doit être intégré à l’APK.**

La CI ne modifie pas automatiquement le target SDK lors de chaque nouvelle API. Elle met à jour le SDK de compilation et laisse le target SDK inchangé jusqu’à ce que les comportements Android aient été évalués. Cela évite d’activer des changements de permissions ou de comportement sans test.

## Compilation locale

Un hôte Linux x86-64 est recommandé pour compiler les composants natifs de PocketNT. Le téléphone ARM64 est la cible d’exécution, pas nécessairement la machine de compilation.

Prérequis de compilation : Java 21, Android SDK/NDK, Ninja et Zig.

~~~bash
git clone https://github.com/Yoyote84/XanaOS.git
cd XanaOS
git clone --depth 1 --branch v0.5.0 https://github.com/everettjf/PocketNT.git ../PocketNT
python3 scripts/apply-pocketnt-patches.py ../PocketNT
python3 scripts/verify-patched-source.py ../PocketNT
POCKETNT_APP_ID=com.xanaos.launcher bash ../PocketNT/scripts/build_apk.sh
~~~

Le workflow GitHub Actions automatise la préparation complète et renomme l’APK final en XanaOS-X.Y.Z.apk.

## Signature et mises à jour installables

Pour publier des APK qui peuvent mettre à jour une installation XanaOS existante, il faut conserver **la même clé de signature**.

Créer une clé privée une seule fois, la sauvegarder hors du dépôt et enregistrer ces secrets dans GitHub Actions :
- XANAOS_SIGNING_KEYSTORE_BASE64
- XANAOS_SIGNING_KEY_ALIAS
- XANAOS_SIGNING_KEY_PASSWORD

Sans ces secrets, la CI produit un APK de test signé avec une clé temporaire et ne publie pas de release. Une clé différente ne peut pas mettre à jour une application déjà installée. Voir docs/BUILD.md.

## Limites à connaître

- PocketNT demande un téléphone ARM64, une version Android prise en charge, suffisamment d’espace libre et une licence Windows 11. Les besoins exacts sont ceux de la version amont épinglée.
- Le moteur vérifie les propriétés mémoire et graphiques du téléphone au démarrage. La compatibilité du GPU Adreno et de la taille des pages mémoire doit être confirmée sur le SM-F741B réel.
- Le launcher intérieur sera proposé par le sélecteur d’application d’accueil Android. L’écran externe Samsung est un cas distinct et n’est pas promis comme remplaçable.
- Les mises à jour d’Android/One UI restent distribuées et installées par Samsung dans Paramètres → Mise à jour logicielle. XanaOS surveille les API Android et s’y adapte ; il ne remplace pas l’OTA Samsung.

## Licence et attribution

XanaOS est une version modifiée du projet PocketNT. Le code amont reste soumis à GPL-3.0 et aux conditions supplémentaires concernant le nom et l’icône. XanaOS utilise un nom, une icône et un identifiant Android différents. Les auteurs amont ne sont pas présentés comme auteurs, validateurs ou soutiens de XanaOS.

Voir LICENSE, ADDITIONAL-TERMS.md et UPSTREAM.md.
