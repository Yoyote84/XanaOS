# Construire et publier XanaOS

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
git clone --depth 1 --branch v0.5.0 https://github.com/everettjf/PocketNT.git /tmp/PocketNT
python3 scripts/apply-pocketnt-patches.py /tmp/PocketNT
python3 scripts/verify-patched-source.py /tmp/PocketNT
POCKETNT_APP_ID=com.xanaos.launcher bash /tmp/PocketNT/scripts/build_apk.sh
~~~

Le résultat amont se trouve dans /tmp/PocketNT/build-apk/PocketNT.apk. Le script du dépôt le copie et le nomme XanaOS-X.Y.Z.apk.

## Créer la clé de publication

La clé est créée une fois. Ne jamais la committer dans Git.

~~~bash
keytool -genkeypair -v \
  -keystore xanaos-release.jks \
  -alias xanaos \
  -keyalg RSA -keysize 3072 -validity 10000
base64 -w0 xanaos-release.jks
~~~

Enregistrer les valeurs suivantes dans Settings → Secrets and variables → Actions du dépôt :

- XANAOS_SIGNING_KEYSTORE_BASE64 : sortie base64 du fichier keystore ;
- XANAOS_SIGNING_KEY_ALIAS : xanaos ;
- XANAOS_SIGNING_KEY_PASSWORD : mot de passe du keystore et de la clé.

Conserver une copie sécurisée du fichier xanaos-release.jks et du mot de passe. Sans cette clé, une version publiée précédemment ne pourra pas être mise à jour par-dessus la nouvelle APK.

## Publication

Après fusion d’une mise à jour et si les trois secrets sont disponibles, le workflow :
1. construit XanaOS depuis le tag PocketNT épinglé ;
2. applique les adaptations XanaOS ;
3. signe l’APK avec la clé persistante ;
4. vérifie le package com.xanaos.launcher et le filtre HOME ;
5. publie XanaOS-X.Y.Z.apk dans une release vX.Y.Z.

Sans les secrets, le workflow fabrique seulement un artefact CI de test avec une clé temporaire et ne crée aucune release.

## Mises à jour en application

Le contrôle intégré vérifie les releases de Yoyote84/XanaOS. Comme le dépôt est actuellement privé, les appareils ne pourront pas consulter ces releases anonymement : il faudra soit rendre le flux de releases public, soit publier un manifeste APK public (par exemple sur un hébergement HTTPS/CDN) et rediriger le contrôle vers ce flux. Ne jamais embarquer de jeton GitHub privé dans l’APK. L’installation reste confirmée par Android. Une application ordinaire ne peut pas installer silencieusement une nouvelle APK sans privilèges système ou mécanisme administré par l’entreprise.
