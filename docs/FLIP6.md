# Intégration Galaxy Z Flip6

## Écran intérieur

L’activité principale de PocketNT est déclarée comme activité HOME et reste aussi accessible depuis le tiroir d’applications. Android peut alors la proposer comme application d’accueil par défaut.

Le verrouillage paysage de l’application amont est retiré et remplacé par fullSensor. Cela permet à Android et à One UI de fournir la taille et l’orientation effectives de la fenêtre lors des rotations et des changements d’état du pliable. Le moteur de rendu doit toujours être testé en portrait sur l’écran intérieur 22:9.

## Écran de couverture FlexWindow

L’écran extérieur du Z Flip6 est géré par One UI et possède son propre comportement d’accueil. Déclarer CATEGORY_HOME ne donne pas à une application tierce le droit de remplacer les composants système Samsung de cet écran.

XanaOS doit donc :
- rester utilisable sur l’écran intérieur comme launcher principal ;
- ne pas supposer que l’activité HOME sera sélectionnée sur FlexWindow ;
- rester redimensionnable lorsque Samsung autorise l’ouverture de l’application sur l’écran externe ;
- documenter les réglages Samsung/Good Lock nécessaires lorsqu’ils sont disponibles, sans dépendre d’une API privée ;
- préserver One UI comme solution de secours.

La prise en charge effective de FlexWindow doit être validée sur un SM-F741B avec la version One UI installée. Une capture ou une compilation CI ne peut pas prouver cette compatibilité matérielle.

## Vérifications physiques indispensables

1. Installer l’APK XanaOS signé.
2. Choisir XanaOS dans Paramètres → Applications → Applications par défaut → Application d’accueil.
3. Appuyer sur Accueil, verrouiller/déverrouiller, redémarrer puis revenir à l’accueil.
4. Ouvrir et fermer le téléphone pendant que le bureau Windows est actif.
5. Vérifier la rotation portrait/paysage, la barre des tâches, le clavier, les fenêtres et la zone de charnière.
6. Vérifier la consommation mémoire, la température, le rendu Vulkan et la taille des pages mémoire.
7. Tester séparément l’ouverture de XanaOS sur FlexWindow. Ne pas considérer le test de l’écran intérieur comme une validation de l’écran externe.

## Compatibilité du moteur

Le démarrage du moteur doit vérifier :
- architecture ARM64 ;
- taille des pages mémoire prise en charge par la version PocketNT ;
- disponibilité du pilote Vulkan attendu ;
- espace libre suffisant pour Windows et les fichiers temporaires.

Si le moteur amont refuse de démarrer sur une propriété du SM-F741B, XanaOS ne doit pas masquer ce diagnostic ni prétendre que le matériel est compatible.
