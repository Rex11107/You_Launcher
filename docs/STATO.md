# Stato del progetto

> Memoria del progetto. Si legge all'inizio di ogni lavoro e si aggiorna alla fine. Frasi brevi. Niente segreti.

Ultimo aggiornamento: 2026-12-20

## A cosa serve
Launcher Android in stile Material You, scritto in Java senza librerie esterne. Deriva da Dot Launcher (Rex11107/dot-launcher, 2.0.114).

## Stato attuale
- Prima versione: restyling completo in Material You. Ancora da provare su un telefono vero.
- Funzioni tenute: widget integrati, widget di sistema, cassetto a sezioni, ricerca universale, pagina sinistra con IA, benessere digitale, app nascoste e bloccate, sfondi.
- Funzioni tolte: Dot Sveglia, barra del volume, anello della fotocamera, orologio in carica, sfondi e testo a puntini, stili Classico e Moderno.
- Test JUnit: SearchToolsTest, NewsFeedTest.

## Come si lavora
- Avvio in sviluppo: `./gradlew assembleDebug`
- Verifica veloce: `./gradlew testDebugUnitTest`
- Build di release: `./gradlew assembleRelease` (serve la chiave di firma)
- Pubblicare: `version.txt` a `1.0.N` + sezione nel CHANGELOG, poi push su `main` (oppure release da GitHub). Claude può pubblicare da solo: l'utente l'ha chiesto il 20/12/2026.

## Smistamento delle app nelle sezioni
- `AppClassifier`: regole in ordine (profilo di lavoro, pacchetti conosciuti, ruoli di sistema, parole intere con punteggio, categoria Play) e il motivo di ogni scelta.
- `Sections`: le scelte dell'utente ("secRules": pacchetto → sezione) vincono su tutto; `reorganize()` rimette in ordine il resto.

## Dove sta lo stile
- `Palette`: toni Material You (sistema su Android 12+, calcolati prima).
- `Theme`: ruoli di colore di Material 3 con i nomi storici dei campi (tile, tileAlt, accent…).
- `Symbols`: abbina ogni vecchio disegno a puntini (gli array String[]) a un simbolo Material; il carattere ridotto è `assets/fonts/MaterialSymbols.ttf`.
- `Fonts`: carattere di sistema (Google Sans se c'è).

## Decisioni prese
| Data | Decisione | Perché |
|---|---|---|
| 2026-12-20 | Nuovo pacchetto `it.rex.youlauncher` | si installa accanto a Dot Launcher |
| 2026-12-20 | Icone da Material Symbols ridotto ai simboli usati | stile Material senza librerie, ~74 kB |
| 2026-12-20 | DotNotifications, DotAccessibility e le preferenze "dot" mantengono il nome | rinominarli toglierebbe permessi e impostazioni già salvati |
| 2026-12-20 | Sveglie e timer all'app Orologio | Dot Sveglia tolta |

## Problemi aperti
- Il primo passaggio non è stato compilato con l'SDK Android: verificare la build su GitHub Actions.
- Da provare sul telefono: contrasto dei colori, dimensioni dei simboli nei widget, schermate meno usate.

## Prossimi passi
1. Verificare build e test su GitHub Actions e correggere gli errori.
2. Provare l'APK di prova sul telefono, schermata per schermata.
3. Fasi 1-3 della roadmap concluse: decidere con l'utente i prossimi passi.

## Registro delle sessioni
- 2026-12-20: creato You Launcher da Dot Launcher; restyling Material You (tema, icone, caratteri, widget, impostazioni, fogli, icona dell'app).
- 2026-12-20: tolto il codice per Honor/MagicOS; Fase 1 (At a Glance, barra di ricerca, cassetto Pixel, menu della home); release da version.txt; pubblicata 1.0.3.
- 2026-12-20: 1.0.4 sfondo fermo e cassetto a sezioni Material 3; 1.0.5 Fase 2 (griglia, forme Android 16, pulsanti rapidi); 1.0.6 Fase 3 (sfondi in stile Pixel, nomi interni).
