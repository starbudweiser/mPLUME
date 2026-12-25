#!/bin/sh
# ./avant_apres.sh <police libre> <police liée> <sortie.png> : la même page, composée par HarfBuzz (hb-view), avant puis après.
T='Le chat noir dort sous la table, près du feu.
Portez ce vieux whisky au juge blond qui fume.
Elles entrent tranquillement dans la maison.
Quatre oiseaux chantaient au-dessus des toits, à 18 h.'
hb-view --font-size=90 --margin=20 -o "$3.a.png" "$1" "$T" && hb-view --font-size=90 --margin=20 -o "$3.b.png" "$2" "$T"
python3 -c "
import sys; from PIL import Image
a, b = (Image.open(sys.argv[1] + e).convert('L') for e in ('.a.png', '.b.png')); w = max(a.width, b.width)
im = Image.new('L', (w, a.height + b.height + 20), 255); im.paste(a, (0, 0)); im.paste(0, (0, a.height + 8, w, a.height + 10)); im.paste(b, (0, a.height + 20)); im.save(sys.argv[1])" "$3"
