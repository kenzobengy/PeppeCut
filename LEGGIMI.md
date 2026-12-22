# PeppeCut

App Android di montaggio video rapido, per telefono e tablet. Ideazione: Giuseppe Madonia.

- **Installare:** pagina Releases, file `PeppeCut_Vxx.apk`.
- **Nuova versione:** in `app/build.gradle` alzare `versionCode` e `versionName`, aggiornare `NOTE.md`, caricare su `main`. GitHub compila e pubblica da solo.
- **Prove:** ogni modifica sul ramo `lavoro` viene compilata e provata su emulatore (Android 11 e 14).

Struttura in `app/src/main/java/it/peppecut`: `model` progetto e regolazioni, `audio` mixer, effetti e analisi, `video` decodifica, composizione, stabilizzatore ed esportazione, `ui` schermate.
