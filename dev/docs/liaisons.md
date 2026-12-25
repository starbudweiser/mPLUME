# Moteur de liaisons

Étape de correction appliquée **après** l'harmonisation : les liaisons se rejoignent à une hauteur commune à toute la police, qui n'a de sens qu'une fois les lettres à la même échelle ; l'épaisseur du trait, elle, ne change plus après cette étape. Le moteur ne lit que les contours des glyphes : il sert donc aussi à lier une police déjà faite, sans les tracés d'origine.

## Critères d'acceptation

Mesurés par `dev/tools/liaisons/mesures.py` sur une police liée, pour tous les couples de minuscules.

| # | Critère | Seuil |
|---|---|---|
| 1 | Écart entre la sortie d'une lettre et l'entrée de la suivante (axes des traits) | ≤ 2 unités (0,2 % du cadratin) |
| 2 | Encre d'un seul tenant (points et accents à part) | 100 % des couples |
| 3 | Cassure de tangente au raccord, quand la lettre suivante a un trait d'attaque | ≤ 5° |
| 4 | Épaisseur au raccord, d'un côté à l'autre | écart ≤ 10 % |
| 5 | Lettre non déformée : encre d'origine perdue hors des traits d'attaque et de sortie ; longueur du trait remplacé | ≤ 0,5 % ; ≤ 1,1 hauteur d'x |
| 6 | Encre des deux lettres superposée hors du raccord | ≤ 3 % de la plus petite, sur 95 % des couples |
| 7 | Largeur moyenne d'un texte par rapport à la police non liée | ± 15 % |
| 8 | Début et fin de mot, lettre seule : tracé de la personne, au point près | 100 % |
| 9 | Chiffres, ponctuation, majuscules sans trait de sortie : contours et chasses inchangés | 100 % |
| 10 | Écriture détachée : reconnue, police inchangée | aucune forme ajoutée |
| 11 | Police déjà faite (TTF, OTF) : mêmes seuils, fichier d'origine intact | 100 % |

## Fonctionnement

1. **Bouts de trait** : là où le contour fait demi-tour sur une largeur de plume. L'axe et l'épaisseur du trait sont suivis de chaque bout jusqu'à la lettre.
2. **Mesures communes** à la police : épaisseur, hauteur et pente du raccord bas (sorties de a, c, e, n…), hauteur du raccord haut (bras de o, v, w, b).
3. **Raccords** : chaque minuscule reçoit une sortie, basse ou haute, et deux attaques, l'une pour suivre une sortie basse, l'autre une haute. Le trait réel est coupé au raccord ou prolongé jusqu'à lui ; s'il manque (s, q, panse de a), il est créé. Une sortie qui part du bas d'un jambage, à plus d'une hauteur d'x du raccord, est laissée en place et le trait neuf part de la lettre.
4. **Formes** : pour chaque tracé, reliée des deux côtés, début de mot, fin de mot, lettre seule, plus les variantes après une sortie haute. La fonction `calt` choisit. Le caractère porte la forme reliée des deux côtés : dans une appli qui ignore `calt`, les lettres se touchent encore.
5. **Capitales** : liées à la minuscule suivante seulement si elles finissent par un vrai trait de sortie, bas et tourné vers la droite.
6. **Écriture détachée** : si moins de 60 % des minuscules ont un trait de sortie, ou moins de 40 % un trait d'attaque, la police reste telle quelle.

Une police liée porte la mention « liaisons » dans son numéro de version : elle ne se lie pas deux fois.

## Résultats du 25/12/2026

Deux écritures réelles (A et B), trois tracés par lettre, contours du moteur Kotlin.

| # | A | B |
|---|---|---|
| 1, 3, 4 | tous les couples dans les seuils | tous les couples dans les seuils |
| 2 | 0 couple coupé sur 6 400 | 0 (ç et ä, écrits en plusieurs morceaux, restent en plusieurs morceaux) |
| 5 | 0,00 % ; 1,06 | 0,00 % ; 0,89 |
| 6 | 99,9 % des couples | 99,8 % des couples |
| 7 | + 3 à + 8 % | − 1 à + 6 % |
| 8, 9 | identiques | identiques |

Critère 10 : une police scripte (54 % de sorties, 19 % d'attaques) est reconnue comme détachée et laissée telle quelle. Critère 11 : mêmes résultats à partir du TTF et de l'OTF.

mFONTS fait le même calcul en Swift (`Sources/Liaison.swift`, et `LiaisonFont.swift` pour une police déjà faite). Avec deux tracés par lettre, aucun couple n'est coupé sur 3 721 pour l'écriture A ; pour B, 4 sont signalés, tous avec le ä écrit en plusieurs morceaux. À partir des polices de mPLUME, les couples signalés sont exactement les mêmes qu'avec le moteur Kotlin.

Une police de mPLUME faite avant le 25/12/2026 peut contenir des lettres abîmées (un u rempli de noir, le bras d'un w décroché) : la liaison ne les répare pas, il faut refaire la police à partir des tracés.

## Outils (`dev/tools/liaisons`)

- `liaison.py` : prototype du moteur. `police.py`, `base.py` : lecture des polices et des `.mplume`. Il faut `fontTools`, `numpy`, `scipy` et `Pillow`.
- `fabrique.py <nom> <sortie.ttf>` : police non liée à partir d'un `.mplume` de mFONTS.
- `mesures.py`, `stabilite.py`, `style.py` : critères, sensibilité à l'épaisseur mesurée, cursive ou scripte.
- `alphabet.py`, `couples.py`, `essai.py` : planches à regarder.
- `appareil.sh` : moteur Kotlin sur la tablette, hors de l'appli. `mesures_police.py`, `avant_apres.sh` : contrôle de la vraie police avec HarfBuzz.

Les écritures d'essai appartiennent à des personnes réelles : elles restent dans `~/Library/Application Support/mFONTS/mPLUME` et `dev/work/`, jamais dans le dépôt.
