"""mPLUME, document « Guide » (FR | EN)."""
from socle_pdf import *

d = Doc("guide", ("Guide de l'utilisateur", "User guide"), "cover-guide.jpg")
d.cover(("Écrire ses lettres au stylet, fabriquer sa police sur la tablette, l'envoyer à mFONTS et garder sa signature.",
         "Write your letters with a stylus, build your font on the tablet, send it to mFONTS and keep your signature."))
d.toc()

# 1
d.opener("1", ("Prise en main", "Getting started"),
         ("mPLUME transforme votre écriture en police. La police se remplit à mesure que vous écrivez, en une ou plusieurs fois.",
          "mPLUME turns your handwriting into a font. The font fills in as you write, in one sitting or several."),
         "write.jpg", ("Démarrer", "Start"))

d.add(title(("Installation", "Installation"), ("Ce qu'il faut", "What you need")) +
      table((["Il vous faut", "Détail"], ["You need", "Detail"]),
            [(["Une tablette", "Android 10 ou plus récent. L'appli est faite d'abord pour la Huion Note E (e-paper, Android 15)."], ["A tablet", "Android 10 or later. The app was made first for the Huion Note E (e-paper, Android 15)."]),
             (["Un stylet", "Seul le stylet écrit. Les doigts et la paume sont ignorés."], ["A stylus", "Only the stylus writes. Fingers and palm are ignored."]),
             (["Du temps", "Environ 25 minutes. L'appli reprend où vous vous étiez arrêté."], ["Some time", "About 25 minutes. The app picks up where you left off."]),
             (["Un Mac", "Facultatif, pour envoyer l'écriture à mFONTS."], ["A Mac", "Optional, to send your writing to mFONTS."]),
             (["Langues", "Français, anglais, espagnol, italien"], ["Languages", "French, English, Spanish, Italian"])]) +
      steps([("Sur la page « Releases » du dépôt GitHub, prenez le fichier <code>.apk</code> de la dernière version.", "On the “Releases” page of the GitHub repository, take the <code>.apk</code> file of the latest version."),
             ("Ouvrez-le sur la tablette et autorisez l'installation quand Android le demande.", "Open it on the tablet and allow the installation when Android asks."),
             ("Lancez mPLUME, puis touchez <b>Commencer · votre stylo</b>.", "Start mPLUME, then tap <b>Start · your pen</b>.")]),
      ("Démarrer", "Start"))

d.add(title(("Accueil", "Home"), ("La planche et les chapitres", "The board and the chapters")) +
      shot_side("accueil", "<p>La planche montre les caractères du chapitre en cours. Touchez une case vide pour l'écrire, une case remplie pour la revoir.</p><p>Sous la planche, les sept étapes : votre stylo, minuscules, majuscules, chiffres, accents, ponctuation et symboles, texte de liaison. Vous pouvez les faire dans n'importe quel ordre.</p><p>Le bouton du bas reprend au bon endroit. <b>⋯</b> ouvre les réglages.</p>",
                "<p>The board shows the characters of the current chapter. Tap an empty box to write it, a filled box to check it.</p><p>Below the board, the seven steps: your pen, lowercase, capitals, digits, accents, punctuation and symbols, joining text. You can do them in any order.</p><p>The bottom button takes you to the right place. <b>⋯</b> opens the settings.</p>", width="62mm") +
      note(("Les captures de ce guide sont en français, avec une écriture d'essai simulée.", "The screenshots in this guide are in French, with simulated test handwriting.")),
      ("Démarrer", "Start"))

d.add(title(("Stylo", "Pen"), ("Présenter son stylo", "Show your pen")) +
      shot_side("stylo", "<p>Trois gestes : une ligne, un cercle, votre prénom. L'appli en tire l'épaisseur du trait, la pression moyenne, l'inclinaison du stylet et la hauteur de vos minuscules.</p><p>Elle indique si le stylet donne la pression et l'inclinaison. <b>Recommencer</b> efface l'essai, <b>C'est bon</b> l'enregistre.</p>",
                "<p>Three gestures: a line, a circle, your first name. From them the app measures line width, average pressure, stylus tilt and the height of your lowercase letters.</p><p>It says whether the stylus reports pressure and tilt. <b>Start over</b> clears the attempt, <b>Looks good</b> saves it.</p>", width="62mm"),
      ("Démarrer", "Start"))

# 2
d.opener("2", ("Écrire ses caractères", "Writing your characters"),
         ("Chaque caractère s'écrit trois fois. Les trois tracés alternent ensuite dans le texte, qui n'a pas l'air tamponné.",
          "Each character is written three times. The three samples then take turns in text, so it does not look stamped."),
         "cover-presentation.jpg", ("Saisie", "Writing"), right=True)

d.add(title(("Cahier", "Notebook"), ("Trois cases côte à côte", "Three boxes side by side")) +
      shot_side("saisie", "<p>Écrivez dans la première case, levez le stylet une seconde : la suivante s'ouvre seule.</p><p>En haut, une phrase se dessine avec les lettres déjà écrites. Sous la zone d'écriture, la hauteur, la pente et la pression mesurées.</p><p><b>Effacer</b> retire le dernier trait, <b>Passer</b> laisse le caractère pour plus tard, <b>Suivant</b> avance.</p>",
                "<p>Write in the first box, lift the stylus for a second and the next one opens.</p><p>At the top, a sentence is drawn with the letters you have written. Under the writing area, the measured height, slant and pressure.</p><p><b>Erase</b> removes the last stroke, <b>Skip</b> leaves the character for later, <b>Next</b> moves on.</p>", width="62mm"),
      ("Saisie", "Writing"))

d.add(title(("Planche", "Board"), ("Une grande case", "One large box")) +
      text("Le bouton <b>Planche</b>, en haut de l'écran de saisie, change de présentation. Toute la planche du chapitre reste visible et vous écrivez dans une seule grande case, tracé 1, 2 puis 3. Touchez une case de la planche pour y revenir. <b>Cahier</b> ramène aux trois cases.",
           "The <b>Board</b> button at the top of the writing screen changes the layout. The whole board of the chapter stays visible and you write in a single large box, sample 1, 2 then 3. Tap a box on the board to go back to it. <b>Notebook</b> returns to the three boxes.", tags=True) +
      table((["Chapitre", "Caractères"], ["Chapter", "Characters"]),
            [(["Minuscules", "30 : l'alphabet, plus un second e, a, s et t"], ["Lowercase", "30: the alphabet, plus a second e, a, s and t"]),
             (["Majuscules", "30 : l'alphabet, À, É, Ç, Œ"], ["Capitals", "30: the alphabet, À, É, Ç, Œ"]),
             (["Chiffres", "10"], ["Digits", "10"]),
             (["Accents", "30 lettres accentuées et caractères comme œ, æ, ß, ø"], ["Accents", "30 accented letters and characters such as œ, æ, ß, ø"]),
             (["Ponctuation, symboles", "50, dont les accents seuls, @, €, ©"], ["Punctuation, symbols", "50, including the accents on their own, @, €, ©"])]),
      ("Saisie", "Writing"))

d.add(title(("Fin de chapitre", "End of chapter"), ("Est-ce que ça vous ressemble ?", "Does it look like you?")) +
      shot_side("fin", "<p>Une phrase est écrite avec vos lettres. Choisissez <b>Tracés alternés</b> ou <b>Toujours le premier</b> pour comparer.</p><p>L'appli compte les caractères et les tracés, donne la pente moyenne et signale les lettres à revoir : trop hautes, trop basses, trop grandes ou trop petites.</p>",
                "<p>A sentence is written with your letters. Choose <b>Alternate samples</b> or <b>Always the first</b> to compare.</p><p>The app counts characters and samples, gives the average slant and flags letters to check: too high, too low, too big or too small.</p>", width="62mm"),
      ("Saisie", "Writing"))

d.add(title(("Revoir", "Check"), ("Corriger une lettre", "Fix a letter")) +
      shot_side("revoir", "<p>Touchez l'un des trois tracés, affiché en encre ou en contour calculé.</p><ul><li>Ligne de base : par pas de 0,1 mm.</li><li>Taille : par pas de 5 %, de 50 à 200 %.</li><li>Approche (blanc autour de la lettre) : de 0 à 5 mm.</li></ul><p><b>Refaire</b> rouvre la saisie, <b>Supprimer</b> retire le tracé, <b>Garder</b> enregistre les réglages.</p>",
                "<p>Tap one of the three samples, shown as ink or as the computed outline.</p><ul><li>Baseline: in 0.1 mm steps.</li><li>Size: in 5% steps, from 50 to 200%.</li><li>Side bearing (space around the letter): from 0 to 5 mm.</li></ul><p><b>Redo</b> reopens the writing screen, <b>Delete</b> removes the sample, <b>Keep</b> saves the settings.</p>", width="62mm"),
      ("Saisie", "Writing"))

# 3
d.opener("3", ("Les liaisons", "Joins"),
         ("Huit lignes à écrire apprennent comment vos lettres s'enchaînent et quel espace vous laissez entre les mots.",
          "Eight lines of writing teach the app how your letters connect and how much space you leave between words."),
         "join.jpg", ("Liaisons", "Joins"))

d.add(title(("Texte", "Text"), ("Sept phrases et une libre", "Seven sentences and a free one")) +
      shot_side("texte", "<p>Recopiez la phrase du haut sur les trois lignes. Les mots écrits passent en vert.</p><p>L'appli liste les paires de lettres apprises, jusqu'à 60, puis mesure l'espace entre les mots et la pente.</p><p><b>Effacer le mot</b> retire le dernier mot, <b>Phrase suivante</b> avance. La huitième ligne est une phrase de votre choix.</p>",
                "<p>Copy the sentence at the top onto the three lines. Written words turn green.</p><p>The app lists the letter pairs learned, up to 60, then measures the space between words and the slant.</p><p><b>Erase word</b> removes the last word, <b>Next sentence</b> moves on. The eighth line is a sentence of your own.</p>", width="62mm"),
      ("Liaisons", "Joins"))

# 4
d.opener("4", ("Fabriquer la police", "Building the font"),
         ("La tablette fabrique la police toute seule, sans Mac ni connexion.",
          "The tablet builds the font by itself, with no Mac and no connection."),
         "cover-guide.jpg", ("Police", "Font"), right=True)

d.add(title(("Police", "Font"), ("Fabriquer la police ici", "Make the font here")) +
      text("Ouvrez <b>⋯ › Envoyer à mFONTS</b>. Donnez un nom à la police, puis, dans la carte <b>Fabriquer la police ici</b> :",
           "Open <b>⋯ › Send to mFONTS</b>. Name the font, then, in the <b>Make the font here</b> card:", tags=True) +
      table((["Choix", "Effet"], ["Choice", "Effect"]),
            [(["TTF, OTF ou WOFF", "le format du fichier"], ["TTF, OTF or WOFF", "the file format"]),
             (["Taille des lettres", "<b>Harmonisée</b> ramène les lettres à des proportions régulières sans les déformer ; <b>Telle qu'écrite</b> n'y touche pas"], ["Letter size", "<b>Evened out</b> brings letters into proportion without distorting them; <b>As written</b> leaves them alone"]),
             (["Liaisons", "<b>Liées</b> relie les lettres d'un trait continu ; une écriture détachée reste telle quelle"], ["Joins", "<b>Joined</b> links letters with an unbroken stroke; unjoined writing stays as it is"]),
             (["Créer la police", "écrit le fichier dans Documents/mPLUME et affiche un aperçu"], ["Create the font", "writes the file to Documents/mPLUME and shows a preview"]),
             (["Partager", "passe le fichier à une autre appli"], ["Share", "hands the file to another app"])]) +
      note(("Les lettres accentuées que vous n'avez pas écrites sont composées avec la lettre et l'accent écrit seul. Le crénage reste du ressort de mFONTS.",
            "Accented letters you did not write are built from the letter and the accent written on its own. Kerning is left to mFONTS.")),
      ("Police", "Font"))

d.add(title(("Police existante", "Existing font"), ("La lier après coup", "Join it afterwards")) +
      text(["<b>Lier une police existante…</b> accepte une police TTF ou OTF faite avec mPLUME ou mFONTS. Le résultat est un nouveau fichier, avec « liée » ajouté au nom, dans le format choisi. L'original est conservé.",
            "Une police déjà liée ne se lie pas une seconde fois, et une écriture détachée est laissée telle quelle."],
           ["<b>Join an existing font…</b> accepts a TTF or OTF font made with mPLUME or mFONTS. The result is a new file, with “joined” added to the name, in the chosen format. The original is kept.",
            "A font that is already joined cannot be joined twice, and unjoined writing is left as it is."], tags=True) +
      note(("Dans Documents/mPLUME, un fichier de même nom est remplacé. Donnez des noms différents à votre police et à votre signature.",
            "In Documents/mPLUME, a file with the same name is replaced. Give your font and your signature different names.")),
      ("Police", "Font"))

# 5
d.opener("5", ("Envoyer à mFONTS", "Sending to mFONTS"),
         ("mFONTS, sur le Mac, reçoit les tracés tels quels et en tire une police plus complète, avec les liaisons et le crénage.",
          "mFONTS, on the Mac, receives the strokes as they are and builds a fuller font from them, with joins and kerning."),
         "send.jpg", ("Mac", "Mac"))

d.add(title(("Jumelage", "Pairing"), ("Une seule fois", "Only once")) +
      steps([("Sur le Mac, ouvrez mFONTS à l'étape « Importer » de l'atelier.", "On the Mac, open mFONTS at the workshop's Import step."),
             ("Sur la tablette, <b>⋯ › Envoyer à mFONTS</b>, puis <b>Jumeler avec le Mac</b>.", "On the tablet, <b>⋯ › Send to mFONTS</b>, then <b>Pair with the Mac</b>."),
             ("Tapez le code à 4 chiffres affiché par mFONTS, puis <b>Valider</b>.", "Type the 4-digit code shown by mFONTS, then <b>Confirm</b>."),
             ("Acceptez le jumelage sur le Mac.", "Accept the pairing on the Mac.")]) +
      text("Ensuite, <b>Envoyer au Mac</b> suffit. La tablette essaie le Wi-Fi local, puis le Bluetooth si le Mac n'est pas sur le réseau ; Android demande alors l'autorisation. L'envoi est chiffré et ne passe pas par Internet. <b>Oublier ce Mac</b> annule le jumelage.",
           "After that, <b>Send to the Mac</b> is enough. The tablet tries the local Wi-Fi, then Bluetooth if the Mac is not on the network; Android then asks for permission. The transfer is encrypted and does not go through the internet. <b>Forget this Mac</b> removes the pairing.", tags=True),
      ("Mac", "Mac"))

d.add(title(("Fichier", "File"), ("Sans liaison avec le Mac", "Without a link to the Mac")) +
      text(["<b>Enregistrer le fichier</b> écrit un <code>.mplume</code> dans Documents/mPLUME ; <b>Partager…</b> le confie à une autre appli. Importez-le ensuite dans mFONTS.",
            "Le fichier contient vos tracés vectoriels, avec la pression, le temps et l'inclinaison. La signature n'y figure pas : elle ne part que par l'envoi direct au Mac."],
           ["<b>Save the file</b> writes a <code>.mplume</code> file to Documents/mPLUME; <b>Share…</b> hands it to another app. Then import it into mFONTS.",
            "The file holds your vector strokes, with pressure, timing and tilt. Your signature is not in it: it only travels with a direct send to the Mac."], tags=True),
      ("Mac", "Mac"))

# 6
d.opener("6", ("Signature et réglages", "Signature and settings"),
         ("Une signature à poser sur vos documents, et les quelques réglages de l'appli.",
          "A signature to put on your documents, and the app's few settings."),
         "write.jpg", ("Signature", "Signature"), right=True)

d.add(title(("Signature", "Signature"), ("Trois versions", "Three versions")) +
      text("La carte <b>Ma signature</b>, en bas de l'accueil, propose trois versions : signature, paraphe et variante. Choisissez l'épaisseur (fin, normal, épais), la couleur (noir, bleu nuit, bleu) et un nom. La signature ne compte pas dans l'avancement de la police.",
           "The <b>My signature</b> card at the bottom of the home screen offers three versions: signature, initials and variant. Choose the thickness (thin, normal, thick), the colour (black, midnight, blue) and a name. The signature does not count towards the font's progress.", tags=True) +
      table((["Format", "Contenu"], ["Format", "Contents"]),
            [(["PNG", "image sans fond, 2000 px de large"], ["PNG", "image with no background, 2000 px wide"]),
             (["PDF", "tracé vectoriel, cadré sur l'encre"], ["PDF", "vector outline, cropped to the ink"]),
             (["TTF", "police : a pour la signature, b le paraphe, c la variante"], ["TTF", "font: a for the signature, b for the initials, c for the variant"])]) +
      bullets([("<b>Effacer le trait</b> retire le dernier trait ; <b>Recommencer</b> vide la version, et <b>Rétablir</b> la ramène tant que rien n'a été écrit.", "<b>Erase stroke</b> removes the last stroke; <b>Start again</b> empties the version, and <b>Bring back</b> restores it until something new is written."),
               ("<b>Enregistrer</b> écrit dans Documents/mPLUME, <b>Partager</b> confie le fichier à une autre appli.", "<b>Save</b> writes to Documents/mPLUME, <b>Share</b> hands the file to another app.")]),
      ("Signature", "Signature"))

d.add(title(("Réglages", "Settings"), ("Et la vie privée", "And privacy")) +
      table((["Réglage", "Choix"], ["Setting", "Choice"]),
            [(["Langue", "Français, English, Español, Italiano"], ["Language", "Français, English, Español, Italiano"]),
             (["Thème", "Clair sable ou sombre"], ["Theme", "Light sand or dark"]),
             (["Écran de saisie", "Cahier ou Planche"], ["Writing screen", "Notebook or Board"]),
             (["Repartir de zéro", "efface lettres, texte, stylo, signature et noms, après confirmation ; les réglages et le jumelage restent"], ["Start over", "erases letters, text, pen setup, signature and names, after confirmation; settings and pairing are kept"])]) +
      text(["Vos saisies restent dans le stockage privé de l'appli, sans compte. Elles ne quittent la tablette que si vous enregistrez, partagez ou envoyez un fichier.",
            "Désinstaller l'appli efface ces saisies. Envoyez-les au Mac ou enregistrez le fichier <code>.mplume</code> avant."],
           ["Your writing stays in the app's private storage, with no account. It only leaves the tablet when you save, share or send a file.",
            "Uninstalling the app erases it. Send it to the Mac or save the <code>.mplume</code> file first."], tags=True),
      ("Réglages", "Settings"))

d.chapter("7", ("Licence et soutien", "License and support"))
d.add(title(("Licence et soutien", "License and support"), ("Libre et gratuit", "Free and open source")) +
      identity("mPLUME fait partie du DESKTOP MAC TOOLKIT, aux côtés de mFONTS.", "mPLUME is part of the DESKTOP MAC TOOLKIT, alongside mFONTS.") +
      text("L'appli est publiée sous <b>licence MIT</b>, en l'état et sans garantie. Le code est sur <b>github.com/starbudweiser/mPLUME</b>.",
           "The app is published under the <b>MIT license</b>, as is and without warranty. The code is at <b>github.com/starbudweiser/mPLUME</b>.", tags=True) +
      note(("<b>♥ Soutenir le projet</b> : facultatif, aucune fonction bloquée. Lien en bas des réglages : github.com/sponsors/starbudweiser.",
            "<b>♥ Support the project</b>: optional, no feature locked. Link at the bottom of the settings: github.com/sponsors/starbudweiser.")) +
      stats([("150", ("caractères à écrire", "characters to write")), ("3", ("tracés par caractère", "samples per character")), ("4", ("langues", "languages")), ("1.2.1", ("version décrite ici", "version described here"))]),
      ("Licence", "License"))
