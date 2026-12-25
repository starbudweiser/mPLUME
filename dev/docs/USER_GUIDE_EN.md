# mPLUME: user guide

Version 1.2.1. mPLUME turns your stylus handwriting into a font, right on an Android tablet.

## What you need

- An Android tablet running Android 10 or later. The app was made first for the Huion Note E (e-paper, Android 15).
- A stylus. Only the stylus writes: fingers and palm are ignored.
- About 25 minutes, in one sitting or several.
- A Mac with mFONTS, only if you want to send it your writing.

## Install

1. On the Releases page of github.com/starbudweiser/mPLUME, take the `.apk` file of the latest version.
2. Open it on the tablet and allow the installation when Android asks.
3. Start mPLUME, then tap "Start · your pen".

## Home

The board shows the characters of the current chapter. An empty box opens the writing screen, a filled box opens the check screen. Below are the seven steps, in any order you like: your pen, lowercase, capitals, digits, accents, punctuation and symbols, joining text. The bottom button takes you to the right place and "⋯" opens the settings.

## Your pen

Draw a line, a circle, then your first name. The app measures line width, pressure, tilt and the height of your lowercase letters.

## Writing the characters

Each character is written three times; the three samples then take turns in text.

| Chapter | Characters |
| --- | --- |
| Lowercase | 30: the alphabet, plus a second e, a, s and t |
| Capitals | 30: the alphabet, À, É, Ç, Œ |
| Digits | 10 |
| Accents | 30 |
| Punctuation, symbols | 50, including the accents on their own |

There are two layouts, picked at the top of the screen:

- "Notebook": three boxes side by side. Lift the stylus for a second and the next box opens. A sentence is drawn with the letters written so far.
- "Board": the whole board in view and a single large box.

"Erase" removes the last stroke, "Skip" leaves the character for later.

At the end of a chapter, a sentence is written with your letters, and the app flags the ones that are too high, too low, too big or too small.

## Checking a letter

Choose a sample, shown as ink or as the computed outline. Adjust the baseline (0.1 mm steps), the size (50 to 200%) and the side bearing (0 to 5 mm). "Redo" reopens the writing screen, "Delete" removes the sample, "Keep" saves.

## Joining text

Seven sentences to copy and a free one. The app learns letter pairs from them (up to 60), the space between words and the slant. "Erase word" removes the last word.

## Making the font

Open "⋯ › Send to mFONTS", name the font, then set the "Make the font here" card:

- format: TTF, OTF or WOFF;
- letter size: "Evened out" or "As written";
- joins: "Joined" or "Separate" (unjoined writing stays as it is).

"Create the font" writes the file to Documents/mPLUME and shows a preview. "Share" hands it to another app. Missing accented letters are built from the letter and the accent written on its own. Kerning is left to mFONTS.

"Join an existing font…" accepts a TTF or OTF font made with mPLUME or mFONTS and creates a new file. The original is kept.

In Documents/mPLUME, a file with the same name is replaced. Give your font and your signature different names.

## Sending to the Mac

Pairing, only once:

1. On the Mac, open mFONTS at the workshop's Import step.
2. On the tablet, tap "Pair with the Mac".
3. Type the 4-digit code shown by mFONTS, then "Confirm".
4. Accept the pairing on the Mac.

After that, "Send to the Mac" is enough. The tablet tries the local Wi-Fi, then Bluetooth (Android asks for permission). The transfer is encrypted and does not go through the internet. "Forget this Mac" removes the pairing.

Without a link to the Mac, "Save the file" or "Share…" produces a `.mplume` file to import into mFONTS.

## My signature

At the bottom of the home screen. Three versions (signature, initials, variant), three thicknesses, three colours.

- PNG: image with no background, 2000 px wide.
- PDF: vector outline cropped to the ink.
- TTF: type a for the signature, b for the initials, c for the variant.

"Start again" empties the version; "Bring back" restores it until something new is written. The signature is never put in a saved or shared `.mplume` file; it only goes with a direct send to the Mac.

## Settings and data

Language (French, English, Spanish, Italian), light sand or dark theme, writing screen. "Start over" erases letters, text, pen setup, signature and names after confirmation.

Your writing stays in the app's private storage, with no account. Uninstalling the app erases it: send it to the Mac or save the `.mplume` file first.

## License and support

MIT license, without warranty. Optional support: github.com/sponsors/starbudweiser.
