# mPLUME : guide de l'utilisateur

Version 1.2.1. mPLUME transforme votre écriture au stylet en police, directement sur une tablette Android.

## Ce qu'il faut

- Une tablette Android 10 ou plus récente. L'appli est faite d'abord pour la Huion Note E (e-paper, Android 15).
- Un stylet. Seul le stylet écrit : les doigts et la paume sont ignorés.
- Environ 25 minutes, en une ou plusieurs fois.
- Un Mac avec mFONTS, seulement si vous voulez lui envoyer l'écriture.

## Installer

1. Sur la page « Releases » de github.com/starbudweiser/mPLUME, prenez le fichier `.apk` de la dernière version.
2. Ouvrez-le sur la tablette et autorisez l'installation quand Android le demande.
3. Lancez mPLUME, puis touchez « Commencer · votre stylo ».

## Accueil

La planche montre les caractères du chapitre en cours. Une case vide ouvre la saisie, une case remplie ouvre la révision. En dessous, les sept étapes, dans l'ordre que vous voulez : votre stylo, minuscules, majuscules, chiffres, accents, ponctuation et symboles, texte de liaison. Le bouton du bas reprend au bon endroit et « ⋯ » ouvre les réglages.

## Votre stylo

Tracez une ligne, un cercle, puis votre prénom. L'appli mesure l'épaisseur du trait, la pression, l'inclinaison et la hauteur de vos minuscules.

## Écrire les caractères

Chaque caractère s'écrit trois fois ; les trois tracés alternent ensuite dans le texte.

| Chapitre | Caractères |
| --- | --- |
| Minuscules | 30 : l'alphabet, plus un second e, a, s et t |
| Majuscules | 30 : l'alphabet, À, É, Ç, Œ |
| Chiffres | 10 |
| Accents | 30 |
| Ponctuation, symboles | 50, dont les accents seuls |

Deux présentations, au choix en haut de l'écran :

- « Cahier » : trois cases côte à côte. Levez le stylet une seconde et la case suivante s'ouvre. Une phrase se dessine avec les lettres écrites.
- « Planche » : toute la planche visible et une seule grande case.

« Effacer » retire le dernier trait, « Passer » laisse le caractère pour plus tard.

En fin de chapitre, une phrase est écrite avec vos lettres, et l'appli signale celles qui sont trop hautes, trop basses, trop grandes ou trop petites.

## Revoir une lettre

Choisissez un tracé, affiché en encre ou en contour calculé. Réglez la ligne de base (pas de 0,1 mm), la taille (50 à 200 %) et l'approche (0 à 5 mm). « Refaire » rouvre la saisie, « Supprimer » retire le tracé, « Garder » enregistre.

## Texte de liaison

Sept phrases à recopier et une libre. L'appli en apprend les paires de lettres (jusqu'à 60), l'espace entre les mots et la pente. « Effacer le mot » retire le dernier mot.

## Fabriquer la police

Ouvrez « ⋯ › Envoyer à mFONTS », nommez la police, puis réglez la carte « Fabriquer la police ici » :

- format TTF, OTF ou WOFF ;
- taille des lettres : « Harmonisée » ou « Telle qu'écrite » ;
- liaisons : « Liées » ou « Séparées » (une écriture détachée reste telle quelle).

« Créer la police » écrit le fichier dans Documents/mPLUME et affiche un aperçu. « Partager » le passe à une autre appli. Les lettres accentuées manquantes sont composées avec la lettre et l'accent écrit seul. Le crénage reste du ressort de mFONTS.

« Lier une police existante… » accepte une police TTF ou OTF faite avec mPLUME ou mFONTS et crée un nouveau fichier. L'original est conservé.

Dans Documents/mPLUME, un fichier de même nom est remplacé. Donnez des noms différents à votre police et à votre signature.

## Envoyer au Mac

Jumelage, une seule fois :

1. Sur le Mac, ouvrez mFONTS à l'étape « Importer » de l'atelier.
2. Sur la tablette, touchez « Jumeler avec le Mac ».
3. Tapez le code à 4 chiffres affiché par mFONTS, puis « Valider ».
4. Acceptez le jumelage sur le Mac.

Ensuite, « Envoyer au Mac » suffit. La tablette essaie le Wi-Fi local, puis le Bluetooth (Android demande l'autorisation). L'envoi est chiffré et ne passe pas par Internet. « Oublier ce Mac » annule le jumelage.

Sans liaison avec le Mac, « Enregistrer le fichier » ou « Partager… » produit un `.mplume` à importer dans mFONTS.

## Ma signature

En bas de l'accueil. Trois versions (signature, paraphe, variante), trois épaisseurs, trois couleurs.

- PNG : image sans fond, 2000 px de large.
- PDF : tracé vectoriel cadré sur l'encre.
- TTF : tapez a pour la signature, b pour le paraphe, c pour la variante.

« Recommencer » vide la version ; « Rétablir » la ramène tant que rien n'a été écrit. La signature n'est jamais mise dans un fichier `.mplume` enregistré ou partagé ; elle accompagne seulement l'envoi direct au Mac.

## Réglages et données

Langue (français, anglais, espagnol, italien), thème clair sable ou sombre, écran de saisie. « Repartir de zéro » efface lettres, texte, stylo, signature et noms après confirmation.

Vos saisies restent dans le stockage privé de l'appli, sans compte. Désinstaller l'appli les efface : envoyez-les au Mac ou enregistrez le fichier `.mplume` avant.

## Licence et soutien

Licence MIT, sans garantie. Soutien facultatif : github.com/sponsors/starbudweiser.
