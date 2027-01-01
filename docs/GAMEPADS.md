# Manettes Bluetooth et USB

PocketNT transforme les événements de la manette Android en entrées de contrôleur Xbox/XInput destinées aux applications Windows. Les événements transitent par l'hôte Android et le protocole de session PocketNT.

## Diagnostic dans XanaOS

Ouvrir **Applications Android → Diagnostic manettes**, ou l'entrée de diagnostic dans le menu PocketNT. La page affiche les périphériques physiques Android, les identifiants fabricant/produit, les sources, les axes et l'admissibilité selon le filtre PocketNT. Connecter ou déconnecter la manette met à jour la liste.

Quand la page a le focus, appuyer sur un bouton affiche son code Android ; déplacer les sticks, gâchettes ou la croix affiche les valeurs d'axes ; le bouton de test déclenche une vibration si le périphérique expose un moteur.

## Filtre d'identification

La version amont précédente exigeait à la fois `SOURCE_GAMEPAD`, `SOURCE_JOYSTICK` et la déclaration explicite de `KEYCODE_BUTTON_A`. Certains contrôleurs Bluetooth exposent d'autres boutons ou des axes analogiques sans déclarer ce bouton A. XanaOS accepte désormais un périphérique physique s'il annonce une source GAMEPAD ou JOYSTICK et au moins un bouton de jeu connu, ou un axe X de joystick.

Les événements du contrôleur sont transmis à Windows lorsque la session PocketNT est active, que le panneau de rendu est visible et que le menu de commandes n'est pas ouvert. Fermer le menu avant de tester un jeu Windows.

## Limites du test

La page vérifie la détection et les événements Android ; elle ne prouve pas qu'un jeu donné utilise XInput comme attendu. Le mappage peut varier selon le mode de la manette (XInput, DInput, clavier) et son firmware. Un essai avec une vraie manette Bluetooth sur le Galaxy Z Flip6 reste nécessaire pour confirmer le comportement matériel et les vibrations.
