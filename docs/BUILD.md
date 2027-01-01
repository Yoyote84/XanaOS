# Construire, signer et publier XanaOS

## Dépendances du build

Le pipeline reprend le processus de compilation Android documenté par le projet amont :
- Ubuntu GitHub Actions ;
- Java 21 ;
- Android SDK avec la plateforme compile_sdk de upstream/versions.json ;
- Android NDK 29.0.14206865 ;
- build-tools Android 36.0.0 ;
- Ninja ;
- Zig 0.17.0.

Le script amont scripts/build_apk.sh compile le noyau utilisateur, les bibliothèques natives, les ressources Android et le DEX.

## Construire localement

Préparer d’abord la source PocketNT correspondant exactement à upstream/versions.json, puis installer les dépendances ci-dessus.

~~~bash
git clone --depth 1 --branch v0.6.2 https://github.com/everettjf/PocketNT.git /tmp/PocketNT
python3 scripts/apply-pocketnt-patches.py /tmp/PocketNT
python3 scripts/verify-patched-source.py /tmp/PocketNT
POCKETNT_APP_ID=com.xanaos.launcher bash /tmp/PocketNT/scripts/build_apk.sh
~~~

Le résultat amont se trouve dans /tmp/PocketNT/build-apk/PocketNT.apk. Le script du dépôt le copie et le nomme XanaOS-X.Y.Z.apk, puis crée SHA256SUMS.txt.

## Créer la clé de publication

La clé est créée une fois. Ne jamais la committer dans Git.

~~~bash
keytool -genkeypair -v \
  -keystore xanaos-release.jks \
  -alias xanaos \
  -keyalg RSA -keysize 3072 -validity 10000
base64 -w0 xanaos-release.jks
~~~

Enregistrer les valeurs suivantes dans Settings → Secrets and variables → Actions du dépôt public :

- XANAOS_SIGNING_KEYSTORE_BASE64 : sortie base64 du fichier keystore ;
- XANAOS_SIGNING_KEY_ALIAS : xanaos ;
- XANAOS_SIGNING_KEY_PASSWORD : mot de passe du keystore et de la clé.

Conserver une copie sécurisée du fichier xanaos-release.jks et du mot de passe. Sans cette clé, une version publiée précédemment ne pourra pas être mise à jour par-dessus la nouvelle APK. Une nouvelle clé ne remplace jamais l’ancienne.
La CI n'expose ces secrets qu'aux builds de publication sur `main`. Les pull requests et les builds de branches utilisent une clé temporaire isolée et ne reçoivent jamais la clé de publication.

## Publication et APK de secours

Après fusion d’une mise à jour sur main et si les trois secrets sont disponibles, le workflow :
1. construit XanaOS depuis le tag PocketNT épinglé ;
2. applique les adaptations XanaOS ;
3. signe l’APK avec la clé persistante ;
4. vérifie le package com.xanaos.launcher, le filtre HOME et les composants d’installation ;
5. vérifie SHA256SUMS.txt ;
6. publie XanaOS-X.Y.Z.apk et SHA256SUMS.txt dans la release vX.Y.Z.

Les Releases GitHub sont publiques et constituent le point de récupération indépendant de l’application installée. Une personne peut télécharger la dernière APK pour une nouvelle installation ou une réinstallation après désinstallation. Les fichiers conservés dans le cache Android ne sont pas une sauvegarde permanente.

Sans les secrets de signature, la CI fabrique seulement un artefact de test avec une clé temporaire et ne crée aucune release officielle. Une APK de test temporairement signée ne doit pas servir de base à une chaîne de mises à jour durable.

## Mise à jour depuis XanaOS

L’application interroge l’API publique GitHub `repos/Yoyote84/XanaOS/releases/latest`. Elle ne considère que la dernière release stable publiée, avec un tag `vX.Y.Z`, le fichier `XanaOS-X.Y.Z.apk` et `SHA256SUMS.txt`.

Lorsqu’une version plus récente existe :
1. XanaOS affiche la version et les notes de publication ;
2. le téléchargement est effectué dans le cache privé de l’application avec progression et annulation ;
3. le SHA-256 du fichier est contrôlé, puis l’APK est inspectée pour vérifier le paquet `com.xanaos.launcher` et le numéro de version ;
4. XanaOS transmet le fichier à une session Android `PackageInstaller` ;
5. Android présente sa confirmation d’installation et vérifie lui-même la signature de l’application.

La première utilisation peut demander d’activer « Autoriser depuis cette source » dans les paramètres Android. Il faut ensuite revenir dans XanaOS et relancer la mise à jour. Pour des raisons de sécurité Android, XanaOS ne tente pas une installation silencieuse.

Le téléchargement en cache sert au processus en cours et peut être supprimé par Android. L’APK de secours est conservée dans chaque Release GitHub publique : elle n’est pas stockée uniquement dans les données de XanaOS. Aucun jeton privé GitHub n’est intégré à l’application.

## Compatibilité des mises à jour

Toutes les APK officielles doivent conserver :
- le même identifiant : `com.xanaos.launcher` ;
- une version Android supérieure à la précédente ;
- exactement le même certificat de signature.

Android refusera le remplacement si la clé de signature diffère. L’installateur système demeure l’autorité finale pour valider la signature et demander la confirmation.
