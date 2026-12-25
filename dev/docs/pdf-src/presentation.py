"""mPLUME, document « Présentation » (FR | EN)."""
from socle_pdf import *

d = Doc("presentation", ("Présentation", "Overview"), "cover-presentation.jpg")
d.cover(("Votre écriture devient une police, directement sur la tablette, au stylet.",
         "Your handwriting becomes a font, right on the tablet, with a stylus."))
d.toc()

d.opener("1", ("Ce que fait l'appli", "What the app does"),
         ("Chaque caractère trois fois, huit lignes de texte, et la police est prête.",
          "Each character three times, eight lines of text, and the font is ready."),
         "write.jpg", ("Présentation", "Overview"))

d.add(title(("Présentation", "Overview"), ("Quatre points forts", "Four strong points")) +
      cards([("Une saisie guidée", "Stylo, minuscules, majuscules, chiffres, accents, symboles : 150 caractères, repris là où vous en étiez.", "Guided writing", "Pen, lowercase, capitals, digits, accents, symbols: 150 characters, resumed where you left off."),
             ("Trois tracés qui alternent", "Le texte garde les petites variations d'une vraie écriture.", "Three samples in turn", "Text keeps the small variations of real handwriting."),
             ("Des lettres liées", "Les liaisons sont tirées de vos propres traits d'attaque et de sortie.", "Joined letters", "Joins are drawn from your own entry and exit strokes."),
             ("Sur la tablette", "TTF, OTF ou WOFF fabriqués sans Mac ni Internet.", "On the tablet", "TTF, OTF or WOFF built with no Mac and no internet.")]) +
      '<div style="height:5mm"></div>' +
      shot_side("saisie", "<p>La saisie en « Cahier » : un caractère, trois cases, et une phrase qui se dessine avec vos lettres.</p>",
                "<p>Writing in “Notebook” view: one character, three boxes, and a sentence drawn with your letters.</p>", width="40mm"),
      ("Présentation", "Overview"))

d.add(title(("Accueil", "Home"), ("La police se remplit", "The font fills in")) +
      shot_side("accueil", "<p>La planche montre ce qui est écrit et ce qui reste, chapitre par chapitre.</p><p>Comptez environ 25 minutes, en plusieurs fois si vous voulez.</p><p>Les captures sont en français, avec une écriture d'essai simulée.</p>",
                "<p>The board shows what is written and what is left, chapter by chapter.</p><p>Allow about 25 minutes, in several sittings if you like.</p><p>The screenshots are in French, with simulated test handwriting.</p>", width="62mm"),
      ("Présentation", "Overview"))

d.opener("2", ("Ce que vous obtenez", "What you get"),
         ("Une police, un fichier pour mFONTS et, si vous voulez, votre signature.",
          "A font, a file for mFONTS and, if you like, your signature."),
         "join.jpg", ("Résultat", "Result"), right=True)

d.add(title(("Résultat", "Result"), ("Trois sorties", "Three outputs")) +
      cards([("Une police", "TTF, OTF ou WOFF, taille des lettres harmonisée et liaisons au choix.", "A font", "TTF, OTF or WOFF, with optional evened letter sizes and joins."),
             ("Pour mFONTS", "Vos tracés vectoriels, envoyés au Mac par le Wi-Fi local ou le Bluetooth, chiffrés.", "For mFONTS", "Your vector strokes, sent to the Mac over local Wi-Fi or Bluetooth, encrypted."),
             ("Une signature", "PNG, PDF ou police TTF, en trois versions.", "A signature", "PNG, PDF or TTF font, in three versions."),
             ("Chez vous", "Pas de compte. Vos saisies restent sur la tablette tant que vous ne les envoyez pas.", "Yours", "No account. Your writing stays on the tablet until you send it.")]) +
      '<div style="height:5mm"></div>' +
      shot_side("fin", "<p>À la fin de chaque chapitre, une phrase écrite avec vos lettres et les caractères à revoir.</p>",
                "<p>At the end of each chapter, a sentence written with your letters and the characters to check.</p>", width="40mm"),
      ("Résultat", "Result"))

d.add(title(("Présentation", "Overview"), ("Pour qui", "Who it is for")) +
      text("Pour écrire une carte, légender un dessin ou signer un document avec sa propre écriture, sans dessiner chaque lettre dans un logiciel de typographie. Il faut une tablette Android 10 ou plus récente avec un stylet. mPLUME est pensée pour l'e-paper : rien ne bouge à l'écran, le contraste est fort et les réglages se font avec des boutons.",
           "For writing a card, captioning a drawing or signing a document in your own hand, without drawing each letter in type design software. You need an Android tablet (10 or later) with a stylus. mPLUME is designed for e-paper: nothing moves on screen, contrast is strong and settings use buttons.", tags=True) +
      identity("mPLUME fait partie du DESKTOP MAC TOOLKIT. Libre et gratuit, licence MIT. Français, anglais, espagnol, italien.",
               "mPLUME is part of the DESKTOP MAC TOOLKIT. Free and open source, MIT license. English, French, Spanish, Italian."),
      ("Présentation", "Overview"))
