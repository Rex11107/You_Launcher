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
| 2026-12-20 | I nomi delle classi storiche (DotTile, DotNotifications, preferenze "dot") restano | meno rischi nel primo passaggio |
| 2026-12-20 | Sveglie e timer all'app Orologio | Dot Sveglia tolta |

## Problemi aperti
- Il primo passaggio non è stato compilato con l'SDK Android: verificare la build su GitHub Actions.
- Da provare sul telefono: contrasto dei colori, dimensioni dei simboli nei widget, schermate meno usate.
- Gli sfondi generati (WallpaperGen) hanno ancora motivi a puntini e accenti rossi.

## Prossimi passi
1. Verificare build e test su GitHub Actions e correggere gli errori.
2. Provare l'APK di prova sul telefono, schermata per schermata.
3. Rinominare le classi storiche (DotTile → WidgetTile, ecc.).

## Registro delle sessioni
- 2026-12-20: creato You Launcher da Dot Launcher; restyling Material You (tema, icone, caratteri, widget, impostazioni, fogli, icona dell'app).
- 2026-12-20: tolto il codice per Honor/MagicOS; Fase 1 (At a Glance, barra di ricerca, cassetto Pixel, menu della home); release da version.txt; pubblicata 1.0.3.
