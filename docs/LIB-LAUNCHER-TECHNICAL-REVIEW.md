# Analyse technique de Lib Launcher pour XanaOS

**Date de vérification : 31 décembre 2026**

## Conclusion sur le code source

Je n'ai pas trouvé de dépôt public contenant le code source Android de **Lib Launcher - Z Flip** (`com.libratech.liblauncher`). Le site officiel renvoie vers Google Play, sa FAQ et ses spécifications de widgets, mais pas vers un dépôt de développement. La page officielle porte la mention © 2026 Libra tech, All rights reserved ; aucune licence open source du programme Android n'est publiée dans les ressources consultées.

Cela ne signifie pas qu'aucun code ne soit accessible au développeur ou qu'il ne puisse le partager sur demande. Cela signifie qu'on ne peut pas traiter l'application installée comme un projet libre à forker. XanaOS doit reprendre les idées et réimplémenter les fonctions à partir des API Android documentées, ou obtenir une autorisation/licence de Libra tech.

Contact public du développeur : libratech.lab@gmail.com.

## Ce que Lib Launcher fait exactement

### 1. « Continue apps after closing » — reprise d'une application du grand écran

Depuis Lib Launcher 1.3.0, l'application utilisée sur l'écran intérieur peut être proposée sur le FlexWindow après fermeture du téléphone. Dans les cinq minutes qui suivent la fermeture, une entrée « Continue [application] » peut apparaître. L'utilisateur la touche pour ouvrir l'application sur l'écran de couverture. Une règle par application peut ensuite déclencher l'ouverture automatiquement.

Ce n'est pas la même chose que garder une activité de couverture ouverte à travers une extinction/réactivation de l'écran. Il s'agit d'identifier l'application récemment utilisée puis de la relancer sur l'écran externe.

Sur One UI 9, les notes de version précisent que la liste des applications récentes et la continuité peuvent utiliser les données locales de Usage Access, même sans le service d'accessibilité.

### 2. « Keep open app » — conserver une application déjà ouverte sur le FlexWindow

Ajoutée en 1.3.8, cette option maintient l'application qui était déjà ouverte sur l'écran externe lorsque cet écran s'éteint puis se rallume, dans une fenêtre de 30 secondes, 1 minute, 5 minutes ou toujours. Elle est distincte de la reprise d'une application venue de l'écran intérieur.

### 3. « Main screen mirroring » — recopie du grand écran

Lib Launcher peut recopier l'affichage principal sur le FlexWindow et relayer les interactions tactiles. La fonction est expérimentale, Premium, et la session se termine lorsque le téléphone est déplié.

Le développeur déclare explicitement que le mécanisme de recopie dépend d'un comportement du système qui n'est pas une API publique et qui pourrait cesser de fonctionner après une mise à jour Android/One UI. L'image de recopie utilise MediaProjection ; l'autorisation Android de partage d'écran est demandée à chaque démarrage. L'accessibilité est requise pour le relais tactile.

**Conséquence pour XanaOS :** on peut étudier une capture MediaProjection indépendante, mais on ne doit pas promettre un contrôle tactile du grand écran depuis le FlexWindow en s'appuyant uniquement sur les API publiques. Le mécanisme complet de Lib n'est pas reproductible de façon fiable sans documentation ou coopération de Samsung/du développeur.

## Mécanismes Android documentés que XanaOS peut implémenter

| Fonction recherchée | API / mécanisme Android | Faisabilité |
| --- | --- | --- |
| Détecter l'application utilisée en dernier | `UsageStatsManager`, `UsageEvents.Event.ACTIVITY_RESUMED`, permission spéciale `PACKAGE_USAGE_STATS` | Oui, avec consentement de l'utilisateur |
| Proposer de reprendre une application sur le FlexWindow | Stocker le package et l'activité récemment utilisés, proposer un lancement Android ciblé | Oui, si One UI autorise l'application sur l'écran de couverture |
| Dessiner un menu flottant au-dessus d'une application | `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` et `SYSTEM_ALERT_WINDOW` | Oui, soumis à autorisation et aux restrictions système |
| Gestes Retour / Accueil et interaction assistée | `AccessibilityService`, notamment `dispatchGesture()` | Partiellement ; accès sensible, comportement dépendant du contexte |
| Lire les notifications et créer une capsule | `NotificationListenerService` et accès aux notifications | Oui, avec autorisation explicite |
| Capturer le grand écran | `MediaProjection` et `VirtualDisplay` | Oui, avec confirmation de capture à chaque session |
| Envoyer depuis le FlexWindow des touches au grand écran à travers la recopie | Comportement système privé utilisé par Lib Launcher selon son développeur | Non garanti avec les seules API publiques |

L'accès aux statistiques d'utilisation et l'accès aux notifications sont des autorisations spéciales distinctes. Elles ne doivent pas être activées en silence : XanaOS doit expliquer leur utilité et fonctionner avec les fonctions optionnelles désactivées.

## Les idées que nous pouvons reprendre pour XanaOS

### À reprendre en priorité

1. **Reprise intelligente de XanaOS** : détecter que `com.xanaos.launcher` était l'application de premier plan avant fermeture, puis proposer son ouverture sur le FlexWindow. Prévoir un délai et un réglage par application, sans lancer automatiquement toutes les applications.
2. **Continuité du bureau** : conserver le moteur PocketNT actif dans son service, mais recalculer la taille du rendu quand Android/One UI change la fenêtre entre l'écran intérieur et le FlexWindow.
3. **Navigation compacte** : concevoir des commandes de retour au bureau, clavier, souris et menu qui restent accessibles sur le petit écran, sans recouvrir les zones de commandes Android.
4. **État persistant** : enregistrer l'état de reprise et les préférences localement, sans transférer l'historique d'applications sur un serveur.

### À ne pas recopier comme du code

- Le code interne de Lib Launcher n'a pas été trouvé sous licence libre.
- La méthode privée de recopie et de transfert des touches n'est pas une fondation stable pour XanaOS.
- Les permissions d'accessibilité, de superposition et de notifications ne doivent être demandées que pour une fonction réelle, documentée et contrôlable par l'utilisateur.

## Widgets personnalisés : une ressource publique distincte du code de l'application

Libra tech publie une spécification détaillée **AI Custom Widget Specification v3** et des exemples HTML à copier pour son propre moteur de widgets. La spécification décrit un WebView sandboxé et le pont propriétaire `window.LibWidget` (état, batterie, ouverture d'applications, requêtes réseau, vibrations, notifications, etc.).

C'est un contrat d'extension pour les widgets qui s'exécutent **dans Lib Launcher** ; ce n'est pas le code source de Lib Launcher. Le pont `window.LibWidget` n'existe pas dans XanaOS. Il ne faut donc pas copier un widget en supposant qu'il fonctionnera hors de Lib Launcher. Les exemples publiés peuvent servir de référence fonctionnelle et graphique ; leurs droits de réutilisation dans une autre application doivent être vérifiés.

Ce système de widgets Web n'est pas nécessaire pour le bureau Windows de XanaOS et ne doit pas remplacer l'interface native PocketNT.

## Plan d'intégration recommandé pour XanaOS

1. **Garder Lib Launcher comme compagnon FlexWindow** plutôt que tenter de le forker sans code ni licence.
2. **Rendre MainActivity PocketNT robuste au redimensionnement** : aucune taille fixe ; recalcul du bureau et du DPI quand l'écran change ; vérifier fermeture/ouverture du téléphone.
3. **Tester la reprise Lib Launcher réelle** : autoriser Usage Access, activer Continue apps after closing pour XanaOS, fermer le téléphone puis sélectionner la suggestion de reprise dans les cinq minutes. Tester ensuite la règle automatique pour XanaOS uniquement.
4. **Tester séparément Keep open app** pour une application déjà lancée sur le FlexWindow. Ne pas confondre ce test avec la continuité venant de l'écran intérieur.
5. **Évaluer MediaProjection uniquement comme expérience séparée**, avec confirmation à chaque session. Ne pas en faire le mode principal tant que le relais tactile n'est pas validé et que sa dépendance à des API privées n'est pas résolue.

## Sources techniques

- [Lib Launcher — page officielle](https://libratech-lab.com/en/liblauncher/)
- [Lib Launcher — FAQ](https://libratech-lab.com/en/liblauncher/help/)
- [Lib Launcher — historique des versions](https://libratech-lab.com/en/liblauncher/updates/)
- [Lib Launcher — spécification AI Custom Widget v3](https://libratech-lab.com/apps/liblauncher/widgets/ai-spec.md)
- [Android — UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [Android — UsageEvents.Event](https://developer.android.com/reference/android/app/usage/UsageEvents.Event)
- [Android — TYPE_APPLICATION_OVERLAY](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#TYPE_APPLICATION_OVERLAY)
- [Android — AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
- [Android — NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
- [Android — MediaProjection](https://developer.android.com/reference/android/media/projection/MediaProjection)
- [Android — Media projection guide](https://developer.android.com/media/grow/media-projection)
- [Samsung — App continuity](https://developer.samsung.com/galaxy-z/app-continuity.html)
