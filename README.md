# Akordio

Δωρεάν εφαρμογή Android που δείχνει τις συγχορδίες κάθε τραγουδιού, συγχρονισμένες με τον ρυθμό, ενώ το βίντεο παίζει.

*A free Android app that shows the chords of a song in sync with the beat while the video plays.*

## Τι κάνει

- Αναζήτηση τραγουδιού ή επικόλληση link (ή «Κοινοποίηση» από την εφαρμογή βίντεο).
- Ανάλυση **μέσα στο κινητό**: ρυθμός (BPM), συγχορδίες ανά χτύπο, τονικότητα. Δεν χρησιμοποιεί server.
- Δύο τρόποι αναγνώρισης συγχορδιών: «Νέα (AI)» με το μοντέλο ChordMini (τρέχει στο κινητό με ONNX Runtime) ή «Κλασική» χωρίς AI.
- Ο ήχος διαβάζεται μόνο στη μνήμη για την ανάλυση. Δεν αποθηκεύεται αρχείο ήχου· κρατιούνται μόνο οι συγχορδίες (λίγα KB).
- Οθόνη «Παίξε μαζί» με προβολή Ταινία ή Πλέγμα, διαγράμματα κιθάρας με δάχτυλα και τάστα, αλλαγή τόνου, capo, ταχύτητα, επανάληψη A–B.
- Αρχική σε ενότητες: «Συνέχισε», οι λίστες σου σαν πλακίδια και όλα τα τραγούδια, με τον τόνο, τις πρώτες συγχορδίες και τη δυσκολία του καθενός.
- Ταξινόμηση με τον κύκλο των πεμπτών, φίλτρο «Εύκολα», σύρσιμο για απόκρυψη ή διαγραφή με «Αναίρεση», κράτημα για επιλογές.
- Λίστες που παίζουν τα τραγούδια με τη σειρά, με αλλαγή σειράς και ανακάτεμα.
- Κούρδισμα: κουρδιστήρι (κιθάρα, Drop D, μπουζούκι, ουκουλέλε κ.ά.), συγχορδίες από το μικρόφωνο με AI, μετρονόμος έως 9/8.
- Το βίντεο παίζει στον επίσημο ενσωματωμένο player, με τις διαφημίσεις του.

## Εγκατάσταση

Κατέβασε το τελευταίο `Akordio-vX.Y.Z.apk` από τα [Releases](../../releases) και άνοιξέ το στο κινητό (Android 8.0 ή νεότερο).

## Σημείωση

Το Akordio δεν έχει καμία σχέση με το YouTube ή τη Google. Είναι ανεξάρτητο έργο ανοιχτού κώδικα, χωρίς διαφημίσεις και χωρίς πληρωμές.

*Akordio is not affiliated with, endorsed by, or connected to YouTube or Google.*

## Άδεια

GPL-3.0 — δες το αρχείο [LICENSE](LICENSE).
Χρησιμοποιεί το [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), το [android-youtube-player](https://github.com/PierfrancescoSoffritti/android-youtube-player) (Apache-2.0), το μοντέλο [ChordMini](https://github.com/ptnghia-j/ChordMini) ChordNet 2E1D (MIT, μετατροπή σε ONNX χωρίς αλλαγή στα βάρη) και το [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT). Οι άδειές τους είναι στο [THIRD_PARTY_NOTICES.txt](app/src/main/assets/THIRD_PARTY_NOTICES.txt).

© 2026 Babis-Marios Papadopoulos (bmousis) · bmpapad81@gmail.com
