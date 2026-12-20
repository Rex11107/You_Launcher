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

1. Crea un tag `v1.0.N` su `main`, con `N` maggiore dell'ultimo numero pubblicato (`git tag v1.0.N && git push origin v1.0.N`, oppure **Releases → Draft a new release** su GitHub).
2. GitHub Actions compila l'APK firmato e crea la release sul tag. Le note della release si scrivono a mano.

Le release ufficiali richiedono i segreti `KEYSTORE_B64` e `KEYSTORE_PASSWORD` (e `KEY_ALIAS` se l'alias della chiave non è `you`). Le build di prova dei rami usano una chiave temporanea.
