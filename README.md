# Wifi_inu

Application Android qui analyse ta connexion wifi.

## Fonctions

- **Réseaux wifi disponibles** : liste par bande (6 GHz, 5 GHz, 2,4 GHz), avec le canal, la force du signal et le nombre de réseaux sur le même canal. Filtres par bande.
- **Signal en direct** : graphique du signal mis à jour chaque seconde.
- **Test de vitesse** : débit de téléchargement, avec choix automatique du serveur le plus proche, et comparaison entre les bandes.
- **Test jeux, vidéo et streaming** : latence, gigue, perte de paquets et débit nécessaire pour la vidéo.
- **Type de réseau** : norme Wi-Fi (4, 5, 6), canal, largeur de canal et type de connexion mobile (2G, 3G, 4G, 5G).
- **Appareils connectés** : IP, nom et type estimé de chaque appareil du réseau.
- **Historique** : les 30 derniers tests, sauvegardés sur le téléphone.
- **Thèmes** : doré, coloré et hacker. Le bouton « Changer de thème » fait passer de l'un à l'autre.

## Autorisations

- **Localisation** : Android l'exige pour lire les réseaux wifi. Aucune position n'est enregistrée ni envoyée.
- **Téléphone** : sert uniquement à lire le type de connexion mobile (2G, 4G, 5G).
- **Internet et wifi** : pour les tests et la lecture de l'état du réseau.

## Limites connues

- Sur Android 10 et plus, les adresses MAC des appareils ne sont plus lisibles. La liste des appareils est obtenue par un scan du réseau.
- Le type d'un appareil est une estimation.
- Le test de vitesse dépend des serveurs publics listés dans `SpeedTestServers.kt`.

## Compiler

Le projet se compile automatiquement sur GitHub Actions à chaque envoi sur `main` :

1. Ouvre l'onglet **Actions** du dépôt.
2. Choisis le dernier lancement de « Build APK ».
3. Télécharge l'un des deux artefacts :
   - `wifi-inu-debug` : version de test.
   - `wifi-inu-release` : version de publication.

Le workflow lance aussi les tests unitaires (`WifiMathTest`, `DeviceGuesserTest`).

### Signer la version de publication

Sans clé, la version « release » est signée avec la clé de test : elle s'installe, mais ne peut pas être publiée sur le Play Store.

Pour utiliser ta propre clé, crée un fichier `.jks` (avec Android Studio : Build > Generate Signed Bundle / APK), puis ajoute 4 secrets dans le dépôt (Settings > Secrets and variables > Actions) :

- `KEYSTORE_BASE64` : le fichier `.jks` converti en texte base64 (`base64 -w0 release.jks`).
- `KEYSTORE_PASSWORD` : le mot de passe du fichier `.jks`.
- `KEY_ALIAS` : le nom de la clé.
- `KEY_PASSWORD` : le mot de passe de la clé.

Garde ce fichier `.jks` et ses mots de passe en lieu sûr : sans eux, tu ne pourras plus mettre à jour l'application sur le Play Store.

## Licence

Cette application est protégée par une licence personnelle. Tous droits réservés à Boussaci. Voir le fichier [LICENSE](LICENSE). Toute copie, modification ou distribution est interdite sans autorisation écrite de l'auteur.

## Installer l'application

Télécharge l'APK et installe-le sur ton téléphone. Android demandera d'autoriser l'installation depuis une source inconnue.
