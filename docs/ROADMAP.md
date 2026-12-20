# Roadmap: "il Pixel Launcher come dovrebbe essere"

Obiettivo: a prima vista You Launcher deve sembrare il Pixel Launcher (Android 16, Material 3 Expressive). In più deve avere quello che la community chiede da anni a Google e che Google non ha ancora dato.

Ultimo aggiornamento: 2026-12-20

## Cosa chiede la community (ricerca di dicembre 2026)

Fonti principali: Android Authority (sondaggi e articoli 2025-2026), 9to5Google, Android Police/Yahoo Tech, Lawnchair.

- Sondaggio di Android Authority (oltre 1.000 voti) sulle funzioni più volute: At a Glance più potente 28%, poter togliere o spostare At a Glance e la barra di ricerca 25%, pacchetti di icone 17%, pile di widget 11%, più griglie 8%, rinominare o nascondere le app 8%.
- Le cinque mancanze principali secondo Android Authority (2026): pacchetti di icone, pile di widget, griglie più grandi, cartelle grandi, doppio tocco per spegnere lo schermo.
- Altre richieste: barra di ricerca nascondibile o non presente su ogni pagina, ricerca più profonda (impostazioni, scorciatoie delle app), backup del layout separato, gesti configurabili, cassetto delle app organizzato, griglia separata per il cassetto.
- Cosa ha fatto Google nel 2025-2026: forme delle icone e griglia ("App shape & layout"), At a Glance nascondibile (QPR3), etichette nascondibili, icone a tema rinominate "Minimal", icone generate con l'IA. La ricerca della barra in basso è passata all'app Google (dicembre 2025), e molti l'hanno vista come un passo indietro.

## Cosa You Launcher ha già (eredità di Dot Launcher)

| Richiesta della community | You Launcher |
|---|---|
| Pacchetti di icone | ✅ |
| Pile di widget | ✅ |
| Rinominare e nascondere app (con blocco) | ✅ |
| At a Glance nascondibile | ✅ (Riepilogo è un widget normale) |
| Gesti configurabili, doppio tocco per spegnere | ✅ (con il servizio di accessibilità) |
| Backup e condivisione del layout | ✅ |
| Cassetto organizzato | ✅ (sezioni) |
| Ricerca profonda (impostazioni, contatti, calcoli) | ✅ |
| Griglia | ✅ 3-6 colonne, fino a 9 righe, cassetto separato |
| Cartelle grandi | ✅ (2×2, le app si aprono dalla home) |
| Barra di ricerca in basso, nascondibile | ✅ (dalla Fase 1) |
| At a Glance più potente | ✅ data e meteo, poi musica, evento, sveglia o ricarica (Fase 1) |

## Stato (20 dicembre 2026)
- Fase 1 fatta: At a Glance senza scheda, barra di ricerca in basso, cassetto come un Pixel, valori predefiniti, menu della home vicino al dito, pulsanti rapidi nel menu delle app (le scorciatoie erano già in cima), tempi e curve di Material 3.
- Fase 2 fatta: griglia da 3 a 6 colonne e fino a 9 righe, colonne del cassetto separate, forme delle icone di Android 16 con anteprima. Erano già presenti: cartelle grandi, widget di sistema raggruppati per app con anteprime, dock personalizzabile.
- Fase 3 fatta: 16 sfondi generati nuovi in stile Pixel (forme morbide, colline, onde, gradienti); DotTile → WidgetTile, DotApp → YouApp, stili del tema "You". Restano con il vecchio nome, apposta, DotNotifications e DotAccessibility (rinominarli toglierebbe i permessi già concessi) e il file delle preferenze "dot" (si perderebbero le impostazioni).
- Da fare sempre: prove sui telefoni (Pixel, Samsung, Xiaomi…).

## Piano

### Fase 1 — Aspetto Pixel (prima impressione)
1. **At a Glance in stile Pixel**: senza scheda, testo sullo sfondo in alto a sinistra della prima pagina, data toccabile, meteo con simbolo, riga contestuale. Si può nascondere.
2. **Barra di ricerca in basso** sotto il dock, a pillola, con logo, microfono (ricerca vocale) e Lens se c'è. Apre la ricerca universale. Opzioni: su tutte le pagine, solo sulla prima, nascosta, in alto.
3. **Valori predefiniti come il Pixel**: griglia 4×5 con etichette, dock da 5, icone a tema "Minimal" spente (icone a colori), cassetto in ordine alfabetico.
4. **Cassetto in stile Pixel** (predefinito, le sezioni restano come scelta): ricerca in alto, riga di 5 app suggerite, elenco alfabetico, fondo sfocato e traslucido.
5. **Menu a pressione prolungata come il Pixel**: sulla home "Sfondo e stile", "Widget", "Impostazioni della home"; sulle app le scorciatoie in alto e "Info app", "Widget", "Metti in pausa".
6. **Cartelle come il Pixel**: anteprima 2×2 nella forma dell'icona e cartella aperta come scheda arrotondata con il nome in alto.
7. **Animazioni**: apertura e chiusura delle app dall'icona e cassetto che segue il dito con le curve di Material 3 Expressive.

### Fase 2 — Quello che Google non dà
2. **Griglie libere**: righe e colonne a scelta (3-7), con griglia separata per il cassetto.
3. **Forme delle icone di Android 16**: cerchio, quadrato, arco, biscotto a 4 e a 7 lati, trifoglio.
4. **At a Glance potente**: sveglia, timer, musica, ricarica, promemoria, contapassi (tutti con dati locali).
5. **Scelta dei widget raggruppata per app**, come sul Pixel, con anteprime.
6. **Dock personalizzabile**: numero di icone, sfondo, più righe.

### Fase 3 — Rifinitura
- Rinominare le classi storiche (DotTile → WidgetTile e simili).
- Sfondi generati in stile Pixel (forme morbide, colori vivi) al posto dei motivi a puntini.
- Test sui telefoni: Pixel, Samsung, Honor e Xiaomi.

### Limiti noti (non risolvibili da un launcher di terze parti senza root)
- Le app recenti (QuickSwitch) restano quelle del sistema.
- Il feed di Google Discover a sinistra non si può integrare: al suo posto c'è la pagina con IA, notizie RSS, calendario e note.
