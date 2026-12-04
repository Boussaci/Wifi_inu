# Wifi_inu

Application Android qui analyse ta connexion wifi :

- **Réseaux wifi disponibles** : liste par bande (5 GHz, 2,4 GHz) avec la force du signal.
- **Test de vitesse** : débit de téléchargement sur plusieurs serveurs, et comparaison entre bandes.
- **Test jeux, vidéo et streaming** : latence, gigue, perte de paquets et débit nécessaire.
- **Type de réseau** : norme Wi-Fi (4, 5, 6) et type de connexion mobile (2G, 3G, 4G, 5G).
- **Appareils connectés** : IP, MAC et type estimé de chaque appareil du réseau.

## Autorisations

- **Localisation** : Android l'exige pour lire les réseaux wifi. Aucune position n'est enregistrée.
- **Téléphone** : sert uniquement à lire le type de connexion mobile (2G, 4G, 5G).
- **Internet et wifi** : pour les tests et la lecture de l'état du réseau.

## Limites connues

- Sur Android 10 et plus, la liste des appareils connectés est souvent vide.
- Le type d'un appareil est une estimation.
- Les comparaisons entre bandes ne sont pas sauvegardées à la fermeture de l'application.

## Installer l'application

### Depuis GitHub Actions
1. Ouvre l'onglet **Actions** du dépôt.
2. Choisis le dernier lancement de « Build APK ».
3. Télécharge l'artefact `wifi-inu-debug`, puis installe l'APK sur ton téléphone.

### Depuis Android Studio
1. Ouvre le dossier du projet.
2. Lance la compilation avec **Build > Build APK(s)**.
