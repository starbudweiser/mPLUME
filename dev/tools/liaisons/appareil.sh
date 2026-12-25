#!/bin/sh
# Essai du moteur Kotlin sur la tablette, hors de l'appli (aucune donnée de l'appli n'est lue ni écrite).
# ./appareil.sh <entrée.mplume|.ttf|.otf> <préfixe local de sortie> [force]
# Fichiers de travail réécrits à chaque essai dans /data/local/tmp/mplume-essai ; rien n'est effacé.
here="$(cd "$(dirname "$0")" && pwd)"; D=/data/local/tmp/mplume-essai; ext="${1##*.}"; n="$(date +%H%M%S)"
adb shell mkdir -p $D/$n && adb push -q "$here/../../../app/build/outputs/apk/debug/app-debug.apk" $D/a.apk >/dev/null && adb push -q "$1" $D/in.$ext >/dev/null
adb shell "cd $D && CLASSPATH=$D/a.apk app_process $D fr.stephan.mplume.EssaiLiaison $D/in.$ext $D/$n/out $3"
for f in $(adb shell ls $D/$n | tr -d '\r'); do adb pull -q $D/$n/$f "$2${f#out}" >/dev/null; done
