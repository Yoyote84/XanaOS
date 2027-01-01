# Fenêtres Android intégrées au bureau PocketNT

## État de réalisation

La première tranche d'intégration est maintenant dans la branche XanaOS :

- un helper Windows ARM64 normal crée une fenêtre Win32 de premier niveau par application Android ;
- PocketNT gère cette fenêtre avec son gestionnaire Win32 habituel : cadre, barre de titre, déplacement, redimensionnement, ordre Z, barre des tâches et Alt+Tab ;
- XanaOS tente de créer un écran virtuel Android par application et lance l'activité explicitement sur cet écran lorsque Android l'autorise ;
- en mode Automatique, le moteur vérifie qu'un contenu visible est réellement rendu ; en cas de refus ou d'écran vide/protégé, il ouvre l'application sur l'écran principal et ferme le HWND provisoire ;
- le résultat est mémorisé par version de paquet, avec trois choix utilisateur par application : Automatique, Toujours essayer en fenêtre, Toujours en plein écran ;
- les images des fenêtres valides sont capturées par `ImageReader`, converties en BGRA et partagées avec le helper Win32 par un fichier mappé ;
- les clics, glissements, appuis longs et défilements peuvent être transmis via un service d'accessibilité que l'utilisateur doit activer volontairement.

Ce n'est plus une simple activité Android placée au-dessus du bureau. La fenêtre visible est une **vraie fenêtre Win32 PocketNT**, dont le contenu est alimenté par l'application Android. Cependant, cette première version reste un prototype de compatibilité : la disponibilité des écrans secondaires varie selon les versions d'Android et les constructeurs. Le fonctionnement sur le SM-F741B réel n'a pas encore été validé.

## Pourquoi aucun patch de win32k n'est requis pour cette première version

PocketNT possède déjà un gestionnaire Win32 complet :
- `kernel/src/win32k/window.hpp` définit les fenêtres et leurs surfaces ;
- `kernel/src/win32k/host.cpp` compose les fenêtres dans l'ordre Z ;
- `shell/*.cpp` gère les fenêtres de bureau, la barre des tâches et la sélection des fenêtres ;
- `Link.java` transmet la commande `r<TAB>programme<TAB>arguments` au host de la session.

XanaOS lance donc un programme Windows ARM64 dédié, `XanaOSAndroid.exe`, au lieu d'inventer une pseudo-fenêtre dans une surcouche Android. Le helper crée un `HWND` normal. Cela lui donne automatiquement le comportement de fenêtre PocketNT (barre de titre, déplacement, redimensionnement, ordre Z, entrée dans le shell et Alt+Tab), sans PID Windows factice attribué à l'application Android.

Depuis le catalogue, la commande Win32 est maintenant mise en attente : `AndroidAppsActivity` ne l'envoie plus directement à une `MainActivity` encore en pause. Au retour au bureau, le pont ne la transmet que lorsque `MainActivity` est de nouveau au premier plan ; il réessaie brièvement si la session PocketNT n'est pas encore prête, puis affiche une erreur claire au lieu de perdre silencieusement le lancement. Le lancement de l'activité Android sur l'écran secondaire est ensuite exécuté depuis cette instance `MainActivity` visible et sur le thread principal Android. Le service de surveillance des demandes reste sur son thread de travail, mais il transmet le contexte de l'activité au fournisseur avant le lancement. Si le bureau n'est plus actif, le lancement échoue avec un état explicite au lieu d'essayer en arrière-plan.

Le helper Windows s'occupe du chrome et du rendu client. Android reste responsable de l'exécution réelle de l'application, de ses données, de ses autorisations et de son cycle de vie.

## Flux de fonctionnement

```text
Catalogue Android XanaOS
       |
       | package + activité + nom
       v
Link.java -> commande Windows r<TAB>...
       |
       v
Windows ARM64 / XanaOSAndroid.exe
       |
       +--> crée un HWND normal dans PocketNT
       |
       +--> écrit une demande dans C:\ProgramData\XanaOS\windows
                                  |
                                  v
                         AndroidWindowService
                                  |
                                  v
                      AndroidVirtualDisplayProvider
                                  |
                         VirtualDisplay Android
                                  |
                      activité Android ciblée
                                  |
                         ImageReader RGBA
                                  |
                        AndroidWindowFrameStore
                                  |
                    fichier d'image partagé BGRA
                                  |
                                  v
                      XanaOSAndroid.exe / GDI
                                  |
                                  v
                    vraie fenêtre Win32 PocketNT
```

Le helper crée les fichiers `.req`, `.events` et `.frame` dans le disque C: virtuel. Le processus Android XanaOS les surveille, lit le choix de mode, crée l'écran virtuel si nécessaire et attend un contenu visible. Une absence de contenu après huit secondes déclenche le repli plein écran en mode Automatique. Le fichier d'image garde une taille fixe (1920×1600 maximum) et utilise un numéro de séquence pour éviter d'afficher une trame pendant son écriture.

## Fichiers ajoutés

### Android

- `AndroidWindowHost.java` : contrat de fenêtres et cycle de vie (ouverture, redimensionnement, focus, fermeture, événements).
- `AndroidVirtualDisplayProvider.java` : création d'un écran virtuel public avec les API Android, lancement de l'activité avec `ActivityOptions.setLaunchDisplayId()`, redimensionnement et destruction.
- `AndroidWindowSurface.java` : capture RGBA par `ImageReader` avec deux buffers maximum.
- `AndroidWindowFrameStore.java` : conversion RGBA → BGRA et publication des images dans le fichier partagé.
- `AndroidWindowService.java` : lecture des demandes et événements Windows, lancement des activités, export des icônes Android en fichiers ICO, relayage des images et gestion des gestes.
- `XanaOSInputAccessibilityService.java` : routage tactile facultatif vers l'écran virtuel.

### Windows / PocketNT

- `xanaos/windows/XanaOSAndroidWindow.cpp` : helper Win32 ARM64. Il crée la vraie fenêtre, lit le fichier d'image partagé et relaie les événements souris/clavier vers XanaOS.
- `scripts/build-xanaos.sh` compile ce helper avec Zig avant la compilation APK.
- `scripts/apply-pocketnt-patches.py` copie le helper comme asset APK, l'installe dans `C:\Windows\System32\XanaOSAndroid.exe`, ajoute le service d'accessibilité et copie les classes Android.

## Autorisations et limites réelles

### Écran virtuel

XanaOS utilise les API publiques `DisplayManager.createVirtualDisplay()` et `ActivityOptions.setLaunchDisplayId()`. Il crée l'écran avec `VIRTUAL_DISPLAY_FLAG_PUBLIC | VIRTUAL_DISPLAY_FLAG_PRESENTATION | VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY`, puis vérifie `ActivityManager.isActivityStartAllowedOnDisplay()` avant de tenter le lancement. `PUBLIC` rend l'écran accessible aux applications tierces ; `OWN_CONTENT_ONLY` désactive le miroir automatique du contenu de l'écran physique. Dans l'implémentation AOSP actuelle, la vérification des droits de capture vidéo est conditionnée au maintien du flag `AUTO_MIRROR`, retiré ici par `OWN_CONTENT_ONLY`. XanaOS ne demande donc pas de permission de capture d'écran et ne capture pas le bureau Android complet. Références : [DisplayManager](https://developer.android.com/reference/android/hardware/display/DisplayManager), [ActivityManager.isActivityStartAllowedOnDisplay](https://developer.android.com/reference/android/app/ActivityManager#isActivityStartAllowedOnDisplay(android.content.Context,int,android.content.Intent)) et [DisplayManagerService AOSP](https://android.googlesource.com/platform/frameworks/base/+/master/services/core/java/com/android/server/display/DisplayManagerService.java).

Cela ne garantit pas que tous les firmwares autoriseront le démarrage de toute application sur ce type d'écran. En mode Automatique, un refus de lancement ou l'absence de contenu visible déclenche une ouverture Android normale en plein écran. En mode forcé fenêtre, le helper Windows conserve un message explicite. Les résultats Auto sont mémorisés avec la version de l'application et retestés après une mise à jour.

Dextop est une référence d'architecture pour les variantes utilisant un runtime shell privilégié. Cette version ne copie pas son code GPL-3.0 et n'emploie pas de service privilégié externe. Un tel mode ne sera envisagé que s'il est nécessaire après les essais sur le Galaxy Z Flip6 ; il devra être explicite, révocable et documenté avec ses obligations de licence.

### Tactile

Le tactile passe par le service d'accessibilité **Contrôle tactile XanaOS**. L'utilisateur doit l'activer manuellement dans Paramètres Android → Accessibilité. Le service demande le droit d'envoyer des gestes, mais `canRetrieveWindowContent=false` : il ne lit pas le contenu des écrans.

Le prototype transmet les clics, glissements, appuis longs et défilements sous forme de gestes tactiles sur l'ID d'écran Android ciblé. Le multitouch, le stylet, le hover précis et la capture de souris ne sont pas encore implémentés.

### Clavier, presse-papiers, audio et icônes

- **Clavier / IME :** les événements Windows sont détectés, mais ils ne sont pas encore injectés dans l'application Android. Le helper affiche explicitement cette limite. Il faut un canal d'entrée privilégié ou une solution IME intégrée.
- **Presse-papiers :** pas encore synchronisé entre Windows et Android.
- **Audio :** l'application Android conserve son routage audio Android ; elle n'est pas encore intégrée au mélangeur audio PocketNT par application.
- **Icône :** XanaOS exporte l'icône de l'activité Android en ICO contenant un PNG ; le helper Win32 la charge avec `LoadImageW` et la fournit à la fenêtre via `WM_SETICON`. Le nom de l'application est utilisé comme titre.

### Rendu et performances

La première version fait une copie CPU RGBA→BGRA dans un fichier mappé. C'est volontairement simple à vérifier, mais il y a des copies et une occupation mémoire significatives. Une intégration GPU SurfaceControl/Vulkan serait nécessaire pour viser une fluidité et une autonomie proches d'une fenêtre native. Il faut mesurer la fréquence réelle, la latence, la chaleur et l'autonomie sur le téléphone avant d'augmenter la limite de fenêtres.

## Utilisation dans XanaOS

1. Ouvrir PocketNT → Applications Android.
2. Appuyer sur une application : XanaOS applique son mode d'ouverture (Automatique par défaut).
3. Si l'application rend du contenu sur l'écran virtuel, la fenêtre Win32 apparaît dans PocketNT ; sinon, le mode Automatique ouvre l'application en plein écran sur le téléphone.
4. Modifier le mode d'une application par appui long → **Mode d'ouverture**.
5. Pour le tactile d'une fenêtre, activer le service XanaOS dans les paramètres Accessibilité.
6. Fermer une fenêtre intégrée par sa commande Windows habituelle.

Un appui long dans le catalogue conserve les actions de gestion : paramètres Android, désinstallation confirmée par Android, favori et raccourci de bureau. Les raccourcis nouvellement créés exécutent le même helper Windows.

## Validation restante avant de déclarer la fonction stable

- compiler le helper Windows ARM64 et l'APK dans GitHub Actions ;
- installer l'APK sur le SM-F741B et vérifier que One UI autorise la création d'un écran virtuel public ;
- lancer une application Android ordinaire puis vérifier que ses images arrivent dans le HWND ;
- vérifier déplacement, redimensionnement, z-order, barre des tâches, Alt+Tab et fermeture ;
- activer volontairement le service d'accessibilité puis tester clic, glissement, appui long et scroll ;
- tester 2 à 4 fenêtres, stabilité du fichier partagé, consommation RAM, latence, température et batterie.

La compilation CI prouve que le code compile et que les composants sont empaquetés ; elle ne remplace pas ces tests matériels.

## Références techniques

- [PocketNT](https://github.com/everettjf/PocketNT)
- [Dextop](https://github.com/NarYuki/Dextop) — référence d'architecture des tâches et écrans virtuels, code GPL-3.0 non copié dans cette tranche.
- [Android ActivityOptions](https://developer.android.com/reference/android/app/ActivityOptions)
- [Android DisplayManager](https://developer.android.com/reference/android/hardware/display/DisplayManager)
- [Android GestureDescription](https://developer.android.com/reference/android/accessibilityservice/GestureDescription)
