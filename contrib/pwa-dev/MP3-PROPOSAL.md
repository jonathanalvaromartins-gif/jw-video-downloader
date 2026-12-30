# Proposition mobile : MP3 audio uniquement

## Parcours validable maintenant (PWA indépendante)
- Import explicite d'un fichier audio/vidéo local dont le traitement est autorisé.
- Trois qualités MP3, lecture du résultat, sauvegarde sous un nom de fichier nettoyé.
- Conversion serveur privé avec FFmpeg/libmp3lame, aucune URL distante et aucune acquisition automatique de média.
- 25 Mio, 10 minutes, un job à la fois, fichiers temporaires supprimés, aucune modification du fichier source.
- Tests HTTP, contrôles MP3 FFprobe, décodage réel, fichiers invalides et sans audio, limite de taille/durée, qualité, origine/client, concurrence et régression PWA. Voir test_mp3_export.py.

## Noyau natif préparé
Le prototype C streaming commun se trouve dans ../mobile-mp3 : six encodages mono/stéréo à 96/128/192 kb/s vérifiés sur Mac avec libmp3lame. Vérification du flux, de la durée, du nombre de canaux et du décodage. Il n'est pas encore intégré aux applications.

## Version native iOS/Android — étape suivante
- Ajouter le réglage de sortie MP4, MP3, les deux (MP4 par défaut pour préserver les comportements).
- S'il existe une piste audio compatible et autorisée, privilégier la source audio plutôt que le téléchargement vidéo complet; sinon convertir le média local vérifié.
- Android : MediaExtractor/MediaCodec pour le décodage par blocs, bibliothèque MP3 native portable compilée séparément pour ARM64 et x86_64; sortie via SAF, ne pas utiliser le cache Whisper mono 16 kHz pour le MP3.
- iOS : AVAssetReader/AVAudioConverter pour le PCM, même encodeur portable, fichier exportable avec le sélecteur système. Bibliothèque à compiler séparément pour simulateur et appareil, vérifier licence et conditions de redistribution.
- Écriture dans un fichier temporaire, validation du flux audio, transfert atomique ou mécanisme vérifié existant, non-écrasement, empreinte du MP3 enregistrée distinctement de celle de la vidéo. Annulation et nettoyage.
- Procéder par tests synthétiques sur tous les formats/canaux, absence de piste, disque plein, annulation, conflit de nom, reprise, classement, lecture, export et régression des parcours existants. Puis émulateurs et appareils physiques (iPhone/Android).
- Pas de signature iOS native, pas de test x86_64 d'exécution ou de validation physique de ce nouveau parcours revendiqués avant preuves.

Il s'agit d'une contribution DEV séparée, à faire valider par le mainteneur; aucune fusion automatique.

## Résultats de validation DEV — 30 décembre 2026
- 43 tests Python PASS (dont requêtes HTTP réelles MP3 et régressions existantes), plus 1 test de navigateur Chromium en fenêtre mobile émulée : import, conversion, métadonnées audio et téléchargement réel, MP3 décodé ensuite; total 44/44 tests automatisés PWA.
- 6/6 sorties du noyau C sur Mac décodées et vérifiées, ainsi que contrôles d'arguments, flux vide, erreur de destination et état après finalisation.
- JavaScript : syntaxe app.js et sw.js vérifiée. Le premier essai navigateur a été corrigé pour inspecter les métadonnées du lecteur plutôt que de contourner la CSP qui bloque l'accès fetch au blob.
- Aucun test sur téléphone physique de cette nouvelle fonctionnalité, aucun déploiement, aucune signature iOS native, aucun exécutable mobile x86_64 validé.
