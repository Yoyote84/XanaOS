# Fenêtres Android intégrées au bureau PocketNT — architecture

État : étude d'architecture, aucun rendu Android intégré n'est encore implémenté.

## Objectif produit

Une application Android doit apparaître comme une fenêtre du bureau Windows PocketNT :
- cadre, barre de titre, déplacement, redimensionnement, réduction, maximisation et fermeture gérés par le bureau ;
- entrée dans la liste des fenêtres et le sélecteur Alt+Tab de PocketNT ;
- icône et nom Android affichés dans la barre des tâches ;
- clics, clavier, souris, tactile, presse-papiers et audio transmis à l'application Android ;
- catalogue Android permettant lancement, paramètres et désinstallation via les écrans système Android.

Il ne faut pas présenter une simple activité Android lancée au-dessus de PocketNT comme une fenêtre intégrée. Le comportement actuel reste le mode de compatibilité jusqu'à validation du compositeur.

## Constat sur les deux moteurs

### PocketNT

La version épinglée est PocketNT v0.5.5, commit `c104e49b8be613028c0214b36e50373b571dcffe`.

- `kernel/src/win32k/window.hpp` définit les fenêtres Win32 et leurs surfaces.
- `kernel/src/win32k/host.cpp` compose les surfaces dans le framebuffer de la session.
- `kernel/src/win32k/view.cpp` gère les vues séparées de certaines fenêtres Windows.
- `app/src/com/pocketnt/app/Link.java` reçoit le framebuffer partagé, les rectangles modifiés, les événements de fenêtres et transmet les entrées au processus hôte.
- `app/src/com/pocketnt/app/PanelView.java` affiche le framebuffer et convertit les gestes en coordonnées Windows.
- `app/src/com/pocketnt/app/PanelActivity.java` héberge le panneau Android.

La composition Windows est donc le point d'intégration à préserver. Le catalogue Android existant (`AndroidAppsActivity`, `AndroidAppBridge`) ne fait aujourd'hui que lancer une activité Android séparée.

### Dextop

Dextop est le meilleur modèle technique à étudier, pas un composant à copier aveuglément :
- `TaskBridge.kt` observe les tâches Android et pilote leur focus, leurs bounds, leur mode de fenêtre et leur déplacement entre écrans à travers un runtime privilégié.
- `CompositedWindowShell.kt` décrit explicitement son modèle : une fenêtre Android par application, une VirtualDisplay privée par tâche, la sortie rendue dans une TextureView, et l'injection des entrées dans l'écran virtuel.
- son runtime privilégié embarqué utilise des services système Android et des appels réfléchis dont les signatures varient selon les versions.

Références : https://github.com/NarYuki/Dextop

Dextop réalise déjà la partie Android (tâches, écrans virtuels, surfaces et entrées). Il ne fournit pas directement une fenêtre Win32 dans le compositeur PocketNT : cette jonction reste à développer.

### DSA

Desktop Subsystem for Android est une référence de comportement (fenêtres par application, icônes, barre des tâches, Alt+Tab, installateur et notifications), mais son architecture actuelle exécute Android dans une VM sur Windows 11. Ce n'est pas le bon moteur à embarquer dans XanaOS, où Android est déjà le système hôte.

Référence : https://github.com/thisisthepy/desktop-subsystem-for-android

## Architecture cible

```text
PocketNT / Windows shell
  Start · taskbar · Alt+Tab · Explorer · fenêtres Win32
                     |
             Win32 window manager
                     |
       fenêtre synthétique Android (HWND)
                     |
        surface Android hébergée / frame stream
                     |
             XanaOS AndroidWindowService
               |                 |
       Dextop TaskBridge    VirtualDisplay
       / privilèges         + Surface output
               |                 |
          ActivityTaskManager / Android app task
                     |
              vraie application Android
```

La fenêtre Android synthétique est un objet de fenêtre géré par win32k, pas un faux exécutable Windows. Le HWND sert à l'ordre Z, aux bounds, au focus et à l'intégration shell ; le contenu provient de la surface de l'application Android.

### Canal image

Deux implémentations doivent être comparées par un prototype :

1. **Import de surface / GPU** (objectif) : fournir la surface de sortie Android au compositeur hôte et l'importer en texture Vulkan, sans readback CPU. C'est la voie à privilégier pour la latence et la batterie, mais elle exige une passerelle SurfaceControl/BufferQueue compatible avec le processus hôte et le pilote PocketNT.
2. **ImageReader / mémoire partagée** (prototype de validation) : lire les images de la VirtualDisplay, convertir/copier les buffers vers un framebuffer partagé, puis laisser le host les composer. Plus simple à diagnostiquer, mais coûteux en bande passante et en copies ; ne pas en faire la solution finale sans mesures.

Ne pas placer une TextureView opaque au-dessus de PanelView comme solution finale : elle serait toujours au-dessus des fenêtres Windows et ne respecterait pas l'ordre Z du bureau. Elle peut seulement servir à valider le lancement et l'affichage initial.

### Canal entrée

Le gestionnaire de fenêtres Windows conserve la géométrie et les interactions de fenêtre. Pour la zone cliente de la fenêtre Android :
- convertir coordonnées écran PocketNT → coordonnées client → coordonnées VirtualDisplay ;
- transmettre MotionEvent multi-touch, souris avec hover/boutons/molette, clavier et IME au task Android ;
- changer le focus Android quand le HWND devient la fenêtre de premier plan ;
- transférer les raccourcis globaux Windows au shell avant de les envoyer à l'application ;
- gérer capture souris, composition clavier, rotation et changement de DPI.

Le chemin d'injection Dextop est une référence, mais doit être isolé derrière une interface XanaOS. Les appels cachés et privilèges doivent être vérifiés sur Android 17 / One UI du SM-F741B ; ne pas supposer que les API de Dextop sont stables ou publiques.

## Modifications de code nécessaires

### Android / Java-Kotlin

1. Créer `AndroidWindowService` : cycle de vie, liste des fenêtres, focus, fermeture, redimensionnement, reprise après recréation d'activité.
2. Créer `AndroidTaskController` : interface abstraite pour lister/lancer/placer/fermer les tâches Android. Implémentation initiale via le runtime privilégié adapté de Dextop ; implémentation de repli qui lance une activité normalement.
3. Créer `AndroidVirtualDisplay` : une sortie par fenêtre Android, dimensions et DPI alignés sur le client Win32, destruction propre après fermeture.
4. Créer `AndroidSurfaceBridge` : transport des frames vers PocketNT (GPU d'abord, ImageReader pour POC).
5. Étendre `AndroidAppBridge` : commandes structurées (launch, resize, focus, minimize, restore, close, list) et identifiants de fenêtre, sans surveiller des fichiers batch comme canal permanent.
6. Ajouter les états et diagnostics : privilèges disponibles, mode de rendu actif, latence, pertes de frames, tâche Android et displayId.

### Natif PocketNT / win32k

1. Ajouter un type de fenêtre hôte Android avec identifiant opaque et métadonnées (package, component, label, icône).
2. Ajouter une surface cliente externe dont les buffers sont mis à jour sans bloquer le thread de composition.
3. Étendre le protocole local de `host.cpp` / `Link.java` pour créer, mettre à jour, déplacer, focaliser et détruire une fenêtre Android.
4. Composer cette surface dans le même ordre Z que les fenêtres Win32, en respectant clipping, transparence, invalidation et redimensionnement.
5. Exposer les événements d'entrée et les changements de focus vers le service Android.
6. Étendre le shell Windows (`pntshell.exe`) pour afficher les icônes Android dans la barre des tâches, le sélecteur de fenêtres et le menu contextuel.

Les structures Win32 existantes doivent rester compatibles. Ne pas attribuer un PID Windows fictif à une application Android ; l'identité Android reste un champ distinct.

## Découpage de réalisation

### Phase 0 — prototype de faisabilité (sans modifier le rendu Win32)

- intégrer/adapter le contrôleur de tâches de Dextop ;
- créer une VirtualDisplay pour une application Android ;
- prouver qu'une application choisie démarre sur cet écran et que sa surface est récupérable ;
- mesurer résolution, DPI, fréquence, latence, consommation et stabilité sur le Z Flip6 ;
- tester clavier, souris, tactile et fermeture ;
- vérifier le statut juridique et les licences des portions réutilisées.

Critère de passage : un flux vidéo stable et des entrées bidirectionnelles sur Android 17 / One UI du SM-F741B, sans root ni privilège non reproductible. Si le runtime privilégié est nécessaire, documenter son autorisation et sa procédure de récupération.

### Phase 1 — fenêtre synthétique PocketNT

- ajouter le protocole de fenêtre Android et le compositeur de surface ;
- faire apparaître une application Android dans le bureau comme une fenêtre de premier plan ;
- valider déplacement, resize, ordre Z et fermeture ;
- conserver le lancement natif séparé comme solution de repli.

### Phase 2 — intégration shell

- barre des tâches, Alt+Tab, icônes, menu contextuel, raccourcis ;
- paramètres et désinstallation via Android ;
- notifications et presse-papiers si les API et permissions le permettent.

### Phase 3 — durcissement

- multi-fenêtres, rotation, FlexWindow, veille/reprise, perte du service, mises à jour Android ;
- tests de charge, mémoire, batterie, sécurité et compatibilité des applications protégées ;
- documentation et tests automatisés.

## Code présent dans XanaOS après la première tranche

- `xanaos/app/src/com/pocketnt/app/AndroidWindowHost.java` définit le contrat du fournisseur privilégié et gère le cycle de vie des fenêtres (ouvrir, redimensionner, focaliser, transmettre clavier/souris, fermer). Il refuse de prétendre qu'une fenêtre intégrée existe si aucun fournisseur réel n'est disponible.
- `xanaos/app/src/com/pocketnt/app/AndroidWindowSurface.java` crée une sortie `ImageReader` RGBA_8888 limitée à deux images, récupère la dernière trame, copie les pixels avec leurs strides et libère immédiatement le buffer Android. C'est le chemin CPU de preuve de faisabilité, pas l'optimisation finale GPU.
- `scripts/apply-pocketnt-patches.py` copie ces deux fichiers dans la source PocketNT compilée.
- `scripts/test-project.py` et `scripts/verify-patched-source.py` contrôlent leur présence et les contrats de base.

**Ce code n'active pas encore les fenêtres dans le bureau** : aucun `Provider` concret n'est livré, l'application Android n'est pas encore lancée sur un écran virtuel par XanaOS et le flux d'images n'est pas encore raccordé au framebuffer du compositeur win32k. Le catalogue et le lancement Android actuels restent inchangés.

## Licence de Dextop

Dextop est publié sous GPL-3.0. La présente tranche n'en copie aucun fichier : elle reprend le découpage fonctionnel (contrôle de tâches, écran virtuel, surface et injection) sous forme de contrats XanaOS indépendants. Avant d'intégrer une portion du code Dextop, il faudra vérifier la compatibilité des licences de PocketNT et de XanaOS et respecter les obligations GPL-3.0 (notamment les notices et la fourniture du code source correspondant si un dérivé est distribué).

## Risques et limites à ne pas masquer

- Les API TaskOrganizer, ActivityTaskManager, SurfaceControl et injection d'événements utilisées par les environnements de bureau peuvent être cachées, restreintes ou changer entre versions Android.
- Certaines applications refusent les écrans virtuels, les fenêtres redimensionnables, les captures d'écran ou l'injection d'entrée (DRM, banques, jeux, FLAG_SECURE, politiques de sécurité).
- Une surface Android ne devient pas automatiquement une surface Win32 : le pont de rendu et de focus est le cœur du développement.
- Le rendu par copie CPU peut fonctionner en démonstration mais dégrader fortement fluidité, autonomie et chauffe.
- Android garde l'autorité sur permissions, installation, désinstallation et cycle de vie des applications.

## État actuel et compatibilité

Le catalogue existant de XanaOS continue de fonctionner comme aujourd'hui : ouverture d'applications Android natives au-dessus du bureau, paramètres, désinstallation système, favoris et raccourcis. Cette architecture ne change pas le comportement existant tant que la fenêtre intégrée n'a pas passé les tests matériels.

La première cible est le Galaxy Z Flip6 SM-F741B, Android 17 / One UI. Les autres appareils ne doivent pas être considérés compatibles sans validation.
