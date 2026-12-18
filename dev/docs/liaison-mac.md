# Liaison mPLUME → mFONTS (Wi-Fi, puis Bluetooth)

La tablette envoie le fichier `.mplume` à mFONTS sans câble. Elle essaie d'abord le Wi-Fi local, puis le Bluetooth basse consommation si le Mac n'est pas trouvé sur le réseau. Rien ne passe par Internet.

## Transports

- Wi-Fi : mFONTS écoute en TCP sur le port 47931 et s'annonce en Bonjour `_mplume._tcp`.
- Bluetooth : mFONTS est périphérique BLE. Service `6d504c55-4d45-4c49-4e4b-000000000001`, caractéristique d'entrée (écriture sans réponse) `…0002`, de sortie (notification) `…0003`. La tablette écrit des morceaux de (MTU − 3) octets ; le Mac répond par notifications.
- Dans les deux cas, le flux transporte des trames : longueur sur 4 octets (gros-boutiste) puis le contenu. Une trame fait au plus 40 Mo (64 Ko avant authentification).

## Jumelage (une fois, code à 4 chiffres affiché par mFONTS)

Échange à engagement préalable (comme les codes de vérification de ZRTP) : un intermédiaire n'a qu'une chance sur 10 000 de passer, et ne peut pas chercher le code hors ligne.

1. T → M `{"op":"pair1","id":<tablette>,"device":<modèle>,"commit":hex(SHA-256(pubT ‖ nT))}`
2. M → T `{"op":"pair2","pub":b64(pubM),"nonce":b64(nM),"name":<nom du Mac>}`
3. T → M `{"op":"pair3","pub":b64(pubT),"nonce":b64(nT)}` ; le Mac vérifie l'engagement.
4. Les deux calculent le code = `uint32(SHA-256(pubT ‖ pubM ‖ nT ‖ nM)[0..4]) mod 10000`, sur 4 chiffres. mFONTS l'affiche ; M → T `{"op":"pair4"}`.
5. La personne tape le code sur la tablette. S'il est juste : T → M scellé `{"op":"pair5"}`.
6. Le Mac demande « Jumeler <appareil> ? » (Accepter / Refuser). Rien n'est enregistré sans « Accepter » ; sans réponse en 2 minutes, c'est un refus. Accepté : la clé va dans le Trousseau, M → T scellé `{"op":"ok","name":<Mac>}` ; refusé : `{"op":"error","reason":"refused"}`.

Un seul jumelage à la fois : un autre `pair1` reçoit `{"op":"error","reason":"busy"}`. Avant authentification, une trame fait au plus 64 Ko ; 4 connexions TCP au plus en même temps.

Clés P-256 (ECDH), au format DER `SubjectPublicKeyInfo` ; nonces de 16 octets. Clé de session = HKDF-SHA-256(secret ECDH, sel = nT ‖ nM, info = « mPLUME v1 »), 32 octets.

## Envoi

1. T → M `{"op":"hello","id":<tablette>}` (en clair : le Mac choisit la clé).
2. T → M scellé `{"op":"send","name":<nom de la police>,"size":<octets>}`
3. T → M scellé : le fichier `.mplume` compressé (DEFLATE brut, RFC 1951).
4. M → T scellé `{"op":"ok","file":<nom du fichier rangé>}` ou `{"op":"error","reason":…}`.

« Scellé » = AES-256-GCM, nonce de 12 octets en tête, étiquette de 16 octets en fin (format `combined` de CryptoKit).

mFONTS range le fichier dans `~/Library/Application Support/mFONTS/mPLUME/` et le passe à l'import de l'atelier.
