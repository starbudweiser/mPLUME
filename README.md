# mPLUME

## About

mPLUME is an Android app that turns your handwriting into a font. You write each character three times with the stylus, then copy eight sentences so the joins between letters can be learned. The app works on the tablet alone: it can build a TTF, OTF or WOFF font right away, with the three samples taking turns in the text and the letters joined the way you write them. It can also export your strokes as a `.mplume` file for mFONTS on the Mac, which builds a fuller font with kerning. It can also keep your signature and save it as a PNG, a PDF or a TTF font.

Made first for the Huion Note E (e-paper, Android 15): no animation, strong contrast, buttons instead of sliders. Only the stylus writes; fingers and palm are ignored. Part of the DESKTOP MAC TOOLKIT family, alongside mFONTS.

## Ce que fait l'appli

- Saisie guidée : votre stylo (ligne, cercle, prénom), minuscules, majuscules, chiffres, accents, ponctuation et symboles, puis 8 phrases de liaison. On reprend où on s'était arrêté, dans n'importe quel ordre.
- Deux écrans de saisie : « Cahier » (un caractère, trois tracés côte à côte, la phrase témoin qui se dessine) et « Planche » (toute la planche visible, une grande case).
- Police fabriquée sur la tablette : TTF, OTF (CFF) ou WOFF, trois tracés par lettre qui alternent (fonction `calt`), majuscules accentuées composées avec les accents écrits seuls.
- Liaisons : les lettres s'enchaînent d'un trait continu, tiré de vos propres traits d'attaque et de sortie (moteur décrit dans `dev/docs/liaisons.md`). Une police déjà faite avec mPLUME ou mFONTS peut aussi être liée ; l'original est conservé.
- Fichier `.mplume` pour mFONTS : tracés vectoriels avec pression, temps et inclinaison (format décrit dans `dev/docs/format-mplume.md`).
- Envoi au Mac : jumelage avec mFONTS par un code à 4 chiffres, puis envoi chiffré par le Wi-Fi local, ou par Bluetooth si le Mac n'est pas sur le réseau (voir `dev/docs/liaison-mac.md`).
- Rien ne passe par Internet : les autorisations réseau et Bluetooth servent seulement à trouver mFONTS et à lui envoyer l'écriture.

## Compiler

```
./build.sh            # APK dans dev/work/apk/
./build.sh install    # puis installation par adb
```

Essais de bout en bout sur la tablette branchée : `dev/tools/essai/essai_mplume.py`, validation d'un export : `dev/tools/essai/valider_mplume.py`, contrôle d'une police sur le Mac : `dev/tools/essai/verifier_police.swift`.

## Support / Soutenir

If mPLUME is useful to you, you can support the project: https://github.com/sponsors/starbudweiser

Licence MIT. © 2026 Starbudweiser.
