# Dépendances amont et règles de synchronisation

## Moteur Windows

- Dépôt : https://github.com/everettjf/PocketNT
- Version initiale épinglée : v0.5.0
- Commit : e275be1d36e4061b03d4d42ff2e310bbe7e10d11
- Licence : GPL-3.0 avec conditions supplémentaires pour le nom et l’icône.

Le dépôt XanaOS ne réutilise pas l’identifiant d’application ni l’identité visuelle de l’application amont. Le pipeline récupère la source amont à partir du tag épinglé, puis applique les adaptations versionnées dans scripts/apply-pocketnt-patches.py.

## Android

La compilation surveille les plateformes Android stables publiées dans le dépôt officiel des outils SDK Google. Les versions Preview/Beta sont ignorées pour la mise à jour automatique.

- compile_sdk : dernière plateforme stable disponible.
- target_sdk : version explicitement validée dans upstream/versions.json.
- min_sdk : niveau minimal conservé depuis l’application amont.

Une nouvelle API stable ouvre une pull request et déclenche une compilation. Le target SDK n’est pas automatiquement augmenté : il doit être validé après examen des changements de comportement.

## Système Samsung

Le système Android/One UI installé sur le SM-F741B reste indépendant. Les OTA, correctifs de sécurité, firmware modem, bootloader et composants Knox sont gérés par Samsung. XanaOS ne télécharge ni ne flashe ces composants.
