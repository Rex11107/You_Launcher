# Contribuire

Grazie per l'interesse. You Launcher è un progetto personale in Java Android **senza librerie esterne**: meglio non aggiungerne.

## Compilare

```
./gradlew assembleDebug      # APK di prova in app/build/outputs/apk/debug
./gradlew testDebugUnitTest  # test sulla logica pura
```

Servono JDK 17 e l'Android SDK 35. Il progetto usa minSdk 26 e targetSdk 35.

## Proporre una modifica

1. Apri una issue per un'idea grande, oppure una pull request direttamente per una correzione piccola.
2. Lavora su un ramo a parte, non su `main`.
3. Ogni push su un ramo produce un **APK di prova** come artifact della build su GitHub Actions. L'APK di prova si installa come app separata **You Launcher prova** (applicationId `it.rex.youlauncher.prova`), accanto all'app ufficiale. Il riepilogo di Lint è nel sommario della build; su rami diversi da `main` girano anche PMD, CPD e SpotBugs.
4. Su `main` si unisce solo dopo la prova sul telefono. La versione ufficiale si pubblica creando un tag `v*`.

## Stile

- Testi visibili all'utente con `T.t("Italiano")` e la traduzione inglese in `T.java`.
- Niente codice morto: se un pezzo non serve più, si toglie.
- Preferire funzioni brevi; la logica senza Android va in classi testabili (vedi `SearchTools` e `SearchToolsTest`).

## Pubblicare un rilascio

Due modi, con `N` sempre maggiore dell'ultimo numero pubblicato:

1. **Da `version.txt`** (quello che usa Claude): scrivi `1.0.N` in `version.txt`, aggiungi la sezione `## 1.0.N` al CHANGELOG e carica su `main`. La build crea tag e release da sola, con le note prese dal CHANGELOG. Con una seconda riga `test` la release è una prova ("pre-release"): gli aggiornamenti automatici non la propongono.
2. **Da GitHub**: **Releases → Draft a new release**, tag `v1.0.N` su `main`. Le note si scrivono a mano.

In tutti e due i casi GitHub Actions compila l'APK firmato e lo allega alla release.

Le release ufficiali richiedono i segreti `KEYSTORE_B64` e `KEYSTORE_PASSWORD` (e `KEY_ALIAS` se l'alias della chiave non è `you`). Le build di prova dei rami usano una chiave temporanea.
