# BrickBack

**Redonnez vie à votre SBrick.** Une application Android libre et gratuite pour contrôler les récepteurs Bluetooth SBrick, maintenant que l'application d'origine ne fonctionne plus.

*[English version](README.md)*

<img src="docs/screens/fr-train.png" width="220"> <img src="docs/screens/fr-outputs.png" width="220">

<img src="docs/screens/fr-car.png" width="440">

<img src="docs/screens/fr-edit.png" width="440">

## Pourquoi

L'application d'origine gardait ses profils sur un serveur et demandait un compte. L'entreprise a arrêté, le serveur ne répond plus, et les gens ont perdu les profils qu'ils avaient créés. Les SBrick, eux, fonctionnent encore très bien.

BrickBack garde tout sur votre téléphone. Pas de compte, pas de publicité, pas de suivi, et même pas la permission d'aller sur Internet : personne ne pourra la débrancher.

## Ce qu'elle fait

- **Des planches de commandes** faites de glissières, de manches et de boutons, à déplacer et à agrandir au doigt, directement dans l'app.
- **Des planches toutes prêtes** : train, auto ou camion, véhicule à chenilles, grue ou pelle, quatre glissières.
- **Trouver ce qui est branché où** : gardez une flèche enfoncée, regardez ce qui bouge, donnez un nom à la sortie. Ce nom s'affiche ensuite partout.
- **Plusieurs SBrick** dans un même modèle, et plusieurs sorties sur une même commande.
- **Pour chaque sortie** : inversion du sens et puissance maximale (pour que le train reste sur les rails).
- **Départ et arrêt en douceur** pour les glissières.
- **Des séquences** : lumières qui clignotent, manœuvre de grue, arrêt en gare, une fois ou en boucle.
- **Des sons** : train à vapeur, sifflet, départ, freins, cloche, klaxon, moteur, sirène, ou vos propres fichiers.
- **Les manettes de jeu** : manches, gâchettes et boutons.
- **La tension des piles** et la température de chaque SBrick.
- **Le partage d'un modèle** dans un petit fichier. Vos adresses Bluetooth n'y sont pas.
- **Un guide intégré** : touchez le point d'interrogation.
- **10 langues** : français, anglais, espagnol, allemand, néerlandais, italien, portugais, polonais, russe, chinois simplifié.

Un gros bouton STOP est toujours là. Tout s'arrête aussi quand on quitte l'app, quand une manette s'éteint ou quand la connexion est perdue.

## Installer

1. Téléchargez le fichier `.apk` depuis la page **Releases**, sur votre téléphone.
2. Ouvrez-le et autorisez l'installation quand Android le demande.
3. Ouvrez l'onglet **SBrick**, ajoutez le vôtre, essayez ses sorties, puis créez un modèle.

Il faut Android 6 ou plus récent avec Bluetooth 4.0, et un SBrick avec le micrologiciel 4.17 ou plus récent.

## Ce qu'elle ne fait pas (encore)

- **Mettre à jour le micrologiciel du SBrick.** Ces fichiers venaient des serveurs d'origine.
- **Récupérer les anciens profils.** Ils étaient aussi sur ces serveurs.
- **Lire les capteurs** du SBrick Plus. Ses quatre sorties devraient fonctionner comme celles d'un SBrick ordinaire.
- **Le SBrick Light**, qui est un autre produit.
- **iPhone et iPad.**

Dites-nous quel SBrick, quel micrologiciel et quel téléphone vous utilisez, que ça marche ou non : ouvrez une *issue*.

## D'autres projets

[BrickController 2](https://github.com/imurvai/brickcontroller2) est un excellent choix si vous jouez surtout à la manette, ou si vous avez aussi d'autres récepteurs.

## Compiler

Ouvrez le dossier dans Android Studio, ou lancez `./gradlew assembleDebug`. L'app n'utilise aucune bibliothèque. Voir [CONTRIBUTING.md](CONTRIBUTING.md) pour aider ou ajouter une langue, et [docs/PROTOCOL.md](docs/PROTOCOL.md) pour les commandes Bluetooth.

## Mentions

Projet indépendant, sans lien avec Vengit (SBrick) ni le groupe LEGO, et non approuvé par eux. SBrick et LEGO sont des marques de leurs propriétaires respectifs, nommées ici seulement pour dire avec quoi l'app fonctionne. Aucun code, image ni son ne vient de l'application d'origine.

[Licence MIT](LICENSE).
