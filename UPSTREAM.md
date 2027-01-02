# Dépendances amont et règles de synchronisation

## Moteur Windows

- Dépôt : https://github.com/everettjf/PocketNT
- Version stable épinglée : v0.6.5
- Commit : e030b4b3ea4328b6d4c7272efcda9c33606b5336
- Licence : GPL-3.0 avec conditions supplémentaires pour le nom et l’icône.

Le dépôt XanaOS ne réutilise pas l’identifiant d’application ni l’identité visuelle de l’application amont. Le pipeline récupère la source amont à partir du tag épinglé, puis applique les adaptations versionnées dans scripts/apply-pocketnt-patches.py.

## Android

La compilation surveille les plateformes Android stables publiées dans le dépôt officiel des outils SDK Google. Les versions Preview/Beta sont ignorées pour la mise à jour automatique. La version v0.6.5 est actuellement la version stable retenue ; les adaptations XanaOS (HOME, catalogue Android, fenêtres Android, diagnostic des manettes et profils d'écran), les familles de pilotes vidéo/caméra/capture et le helper XanaOS sont contrôlés lors de l'empaquetage des assets et de la mise à jour des rootfs Windows existants.

- compile_sdk : dernière plateforme stable disponible.
- target_sdk : version explicitement validée dans upstream/versions.json.
- min_sdk : niveau minimal conservé depuis l’application amont.

Une nouvelle API stable ouvre une pull request et déclenche une compilation. Le target SDK n’est pas automatiquement augmenté : il doit être validé après examen des changements de comportement.

## Système Samsung

Le système Android/One UI installé sur le SM-F741B reste indépendant. Les OTA, correctifs de sécurité, firmware modem, bootloader et composants Knox sont gérés par Samsung. XanaOS ne télécharge ni ne flashe ces composants.
