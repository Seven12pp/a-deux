# À deux : widget de dessin partagé

- `docs/` : la toile (web app de l'iPhone, aussi utilisée dans l'appli Samsung)
- `android/` : l'appli Samsung et son widget
- `.github/workflows/apk.yml` : GitHub fabrique l'APK à chaque modification

## Installation

1. Crée un dépôt GitHub **public** nommé `a-deux`, branche `main`, et envoies-y tout le contenu de ce dossier, y compris `.github`.
2. **Settings > Pages** : source « Deploy from a branch », branche `main`, dossier `/docs`. L'adresse de la web app s'affiche ensuite.
3. **Actions** : attends la fin de « APK ». Le fichier `a-deux.apk` est dans **Releases**.

**Samsung A55** : ouvre `a-deux.apk`, autorise l'installation, crée un code, puis ajoute le widget. Dans Réglages > Applications > À deux > Batterie, choisis « Non restreint », sinon Samsung peut couper la mise à jour.

**iPhone 15** : ouvre l'adresse de la web app dans Safari, puis Partager > Sur l'écran d'accueil. Lance-la depuis son icône et entre le code.

**Widget iPhone** : installe Scriptable, ouvre `/iphone.html` de la web app dans Safari et suis les étapes. Le script est `docs/widget-iphone.js`.

L'APK se refabrique quand `android/` change, ou à la main dans **Actions > APK > Run workflow**.

## À savoir

- Le dessin est chiffré sur le téléphone avec votre code. N'écris jamais ce code dans le dépôt.
- Le relais est le serveur de test public et gratuit `broker.emqx.io`, sans garantie de disponibilité. Chaque téléphone garde sa copie du dessin. Pour en changer : `WS` dans `docs/index.html`, `HOST` et `PORT` dans `SyncService.java`.
- La clé de signature `perso.keystore` est dans le dépôt pour que les mises à jour s'installent par-dessus. N'installe que les APK de ton propre dépôt.
