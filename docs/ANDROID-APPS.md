# Catalogue des applications Android

Le bureau PocketNT de XanaOS donne accès à un catalogue Android dédié depuis son menu de commandes.

## Fonctionnement

- Le catalogue interroge uniquement les activités exposées par Android avec les filtres `MAIN` et `LAUNCHER`.
- La déclaration `<queries>` du manifeste limite la visibilité aux applications réellement lançables. Aucun accès global `QUERY_ALL_PACKAGES` n'est demandé.
- Les applications conservent leur exécution Android native. Elles s'ouvrent au-dessus du bureau PocketNT ; elles ne sont pas transformées en exécutables Windows ni intégrées dans une fenêtre Windows.
- Le retour arrière revient au catalogue, puis le bouton « Retour au bureau XanaOS » revient au bureau PocketNT.
- La liste est relue lorsque le catalogue revient au premier plan, afin de prendre en compte les applications nouvellement installées ou supprimées.

## Accès

Ouvrir le menu de commandes de PocketNT puis toucher « Applications Android ». Le catalogue s'adapte aux changements d'orientation du Galaxy Z Flip6.
