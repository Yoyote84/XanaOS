# Profils d'affichage intérieur et FlexWindow

## Objectif

XanaOS doit rester le même environnement Windows PocketNT lorsque le Galaxy Z Flip6 passe de l'écran intérieur au FlexWindow, sans réutiliser les réglages d'affichage d'un écran pour l'autre.

Le téléphone ne montre normalement qu'un de ses deux panneaux à la fois. Il ne s'agit donc pas de deux bureaux Windows indépendants affichés simultanément : c'est **une seule session PocketNT persistante**, présentée successivement dans deux fenêtres Android dont les dimensions diffèrent.

## Comportement prévu

- **Écran intérieur** : conserve son propre profil de résolution Windows, échelle/DPI, format du bureau, zoom et déplacement tactile (panoramique), lissage, étirement, ajustement clavier et marges de sécurité.
- **FlexWindow** : dispose d'un profil distinct avec sa propre résolution, échelle/DPI, format, zoom, panoramique et réglages tactiles.
- **Fermeture du téléphone** : lorsque One UI et Lib Launcher relancent XanaOS sur le FlexWindow, le code détecte le profil de couverture à partir des dimensions de la fenêtre et applique les réglages cover.
- **Réouverture** : le profil main est réappliqué. Les réglages enregistrés pour l'écran intérieur n'ont pas été remplacés par ceux du FlexWindow.
- **Session Windows** : PocketNT conserve la même session et les mêmes applications ouvertes tant que le processus de session reste actif.

## Détection du panneau

Le SM-F741B est identifié par son modèle Android. Sur cet appareil seulement, XanaOS distingue le FlexWindow presque carré de l'écran intérieur, beaucoup plus allongé, en utilisant les dimensions publiques de la fenêtre Android (WindowMetrics sur Android 11 et ultérieur, interrogées par réflexion pour ne pas introduire de références DEX API 30), avec les métriques de ressources comme solution de repli sur Android 10 ou en cas d'indisponibilité.

Aucune API Samsung privée, permission spéciale ou service d'accessibilité n'est nécessaire pour séparer les préférences. Les autres appareils conservent les clés de préférences historiques.

La détection par proportions doit être vérifiée sur le SM-F741B réel, notamment après rotation et lors du retour entre les deux écrans.

## Migration des préférences

Les anciennes préférences PocketNT sont conservées comme valeurs de secours :
1. le profil propre à l'écran (main portrait, cover portrait, etc.) est prioritaire ;
2. les anciennes préférences portrait/paysage sont reprises si le profil n'existe pas ;
3. les anciens réglages globaux restent la dernière valeur de secours.

À partir du moment où l'utilisateur modifie un réglage depuis l'écran intérieur ou le FlexWindow, celui-ci est sauvegardé dans le profil correspondant. Le zoom et le déplacement de la vue sont sauvegardés séparément à chaque changement de profil et lorsque la vue est détachée/détruite par Android. Une recréation de l'activité pendant un changement de panneau ne doit donc pas réinitialiser le cadrage. Les deux ensembles ne s'écrasent plus.

## Limites

- Le FlexWindow et l'écran intérieur du Flip6 ne sont pas deux moniteurs indépendants actifs simultanément. Android/One UI choisit la surface active ; Lib Launcher sert à reprendre l'activité sur le panneau de couverture.
- La résolution Windows peut changer temporairement lors du passage d'un profil à l'autre. Le profil de l'écran intérieur est conservé et réappliqué au retour. Windows peut toutefois adapter temporairement la taille ou la position de certaines fenêtres lorsqu'il reçoit un changement de résolution.
- Cette fonctionnalité ne crée pas un second bureau Windows ni un bureau étendu. Le mode Main screen mirroring de Lib Launcher est une autre fonction, Premium et expérimentale.
- La continuité réelle de la session PocketNT dépend du maintien du processus Android et de la session native en vie. Une fermeture forcée du processus, un arrêt de Windows ou un nettoyage système peut interrompre cette session.

## Test sur l'appareil

1. Sur l'écran intérieur, ouvrir le menu PocketNT → Affichage et régler une résolution/échelle reconnaissable.
2. Sur le même écran, régler le zoom et le format du bureau, puis vérifier que les fenêtres sont visibles.
3. Fermer le téléphone et reprendre XanaOS depuis Lib Launcher sur le FlexWindow.
4. Modifier les réglages de résolution et de zoom du FlexWindow.
5. Déplier le téléphone : vérifier que les réglages intérieurs de l'étape 1 sont rétablis.
6. Replier puis déplier plusieurs fois et vérifier que les applications Windows restent ouvertes et que la session ne redémarre pas.
7. Répéter après redémarrage du téléphone pour confirmer que les profils persistent.

Cette vérification matérielle est nécessaire avant de déclarer la continuité stable.
