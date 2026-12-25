# Format `.mplume` (version 1)

Contrat entre mPLUME (Android) et mFONTS (Mac). Un seul fichier JSON UTF-8, sans BOM.

```
{ "format": "mplume", "version": 1, "template": 1, "lang": "fr", "name": "Mon écriture",
  "device": { "model": "Huion Note E", "dpi": 320 },
  "pen": { "widthMM": 0.9, "pressureMean": 0.58, "xHeightMM": 6.1 },
  "glyphs": [ { "char": "a", "traces": [ { "strokes": [ [[x, y, t, p, tilt], ...], ... ] }, ... ] } ],
  "text": [ { "model": "Portez ce vieux…" ou null, "strokes": [ [[x, y, t, p, tilt], ...], ... ] } ],
  "metrics": { "baselineMM": 0, "xHeightMM": 6, "capHeightMM": 9, "descenderMM": 4 } }
```

Précisions de mPLUME :

- Unité : le mm du gabarit, pas le mm physique de l'écran. Les guides de saisie des caractères ont une hauteur d'x de 6 mm par définition (capitales 9, jambages 4, accents 3,5) ; ceux du texte de liaison, 4 mm (capitales 6,5, jambages 3), comme sur la feuille 2 du PDF. y vers le bas, 0 sur la ligne de base ; x = 0 au bord gauche de la zone d'écriture du tracé.
- Texte de liaison : trois lignes de guides à l'écran, mises bout à bout en x (chaque ligne fait 58,2 mm), si bien qu'une phrase forme une seule ligne continue de 175 mm, comme sur le PDF. Seules les phrases écrites sont exportées.
- `signature` (facultatif, ajouté seulement à l'envoi direct vers le Mac, jamais dans un fichier enregistré ou partagé) : `{ "weight": 1.0, "color": "#1D2B4F", "versions": [ {"strokes": […]} ou null, … ] }`, trois versions (signature, paraphe, variante). Ses traits sont en millimètres réels de l'écran, pas en mm du gabarit.
- `glyphs` suit l'ordre du gabarit. Les seconds e, a, s, t (cases « e · 2 »…) forment une seconde entrée avec le même `char` : un caractère peut donc apparaître deux fois, chaque entrée ayant jusqu'à 3 tracés.
- `pen.widthMM` : épaisseur affichée à la pression moyenne, en mm du gabarit. Épaisseur en un point = 0,66 × (0,4 + 1,1 p) mm (même loi que `inkWidth` de mHUION-E).
- Revoir une lettre (ligne de base, taille, approche) modifie le tracé lui-même : après « Garder », le bord gauche de l'encre est à « approche » mm de x = 0.
- Nombres : x, y à 3 décimales, t entier (ms depuis le début du trait), p à 3 décimales, tilt à 1 décimale.
