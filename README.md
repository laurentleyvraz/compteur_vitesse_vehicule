# Compteur de vitesse en voiture

Application Android minimaliste, 100 % hors ligne et compatible **Android Auto**, conçue comme un compteur de bord automobile.

## Fonctionnalités
- **Vitesse numérique géante** (`km/h`), lisible en plein soleil (mode Clair, Sombre OLED et Auto).
- **Compteur kilométrique précis à 10 mètres près** (`0,00 km`), avec filtrage de la dérive GPS à l'arrêt et des points aberrants.
- **Altitude en mètres** utilisant prioritairement le **baromètre** matériel (recalé par GPS), ou l'altitude GPS lissée en repli.
- **Suivi GPS écran éteint** (service au premier plan avec notification) et **optimisation batterie 9 heures** (cadence adaptative à l'arrêt).
- **Reprise sans perte** après fermeture de l'app ou redémarrage du téléphone grâce à une ligne unique persistée dans Room (mode WAL).
- **Compatibilité Android Auto (Option A)** : affichage compteur géant directement sur l'écran du véhicule (jour/nuit automatique) + boutons Démarrer/Pause et RAZ.
- **Confidentialité totale** : zéro permission Internet, zéro carte, zéro historique, zéro sauvegarde cloud, zéro publicité, zéro compte.

## Guide complet GitHub Actions & Installation
Consulte le guide pas à pas détaillé dans [`docs/GUIDE_GITHUB_ET_INSTALLATION.md`](docs/GUIDE_GITHUB_ET_INSTALLATION.md).
