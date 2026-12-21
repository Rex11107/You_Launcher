# Ispirazioni: Void Launcher, iOS 26, One UI 8.5

Ricerca del 21 dicembre 2026. Per ogni sistema: stile, elementi e funzioni. In fondo, cosa possiamo prendere e come tradurlo in Material You.

## Void Launcher (AnonLab, Android)

**Stile**
- Interfaccia a "vetro liquido": strati traslucidi e smerigliati, attenzione a come la luce passa attraverso il vetro.
- Forme "Monarch": squircle con curvatura continua (G2), non angoli tondi semplici.
- Motore 3D per lo sfondo con parallasse; increspature sullo sfondo al tocco (shader AGSL).
- Movimento "organico", basato sulla fisica.

**Funzioni**
- Gesti e comandi vocali per cambiare pagina.
- Centro di controllo sovrapposto alle altre app (servizio di accessibilità).

**Limiti segnalati**: app pesante (oltre 100 MB), consumo di batteria, pochi pacchetti di widget, icone e sfondi.

## iOS 26 (Liquid Glass)

**Stile**
- Icone a strati di vetro, con profondità.
- Quattro modi per le icone: Predefinito, Scuro, Tinta (un colore scelto) e Trasparente (prende il colore dello sfondo).
- Widget trasparenti in modalità Trasparente.
- Dock e pulsante di ricerca trasparenti, fusi con lo sfondo.
- Cartelle smerigliate, tinte dal colore dello sfondo.
- Riflesso di luce su dock, cartelle e pulsante di ricerca che si sposta quando si inclina il telefono.
- Sfondo modificabile dalla home: colore, gradiente o foto, con opzione di sfocatura. Colora dock, cartelle e icone.

**Elementi e funzioni**
- App Library: app raccolte automaticamente in cartelle per categoria, con ricerca arrotondata.
- Smart Stack: pila di widget che cambia da sola il widget mostrato secondo il momento.
- Widget in tre misure; modalità modifica in cui le icone "tremano".
- Pulsante "Cerca" a pillola sopra il dock; puntini delle pagine.
- Icone grandi senza nomi.

## One UI 8 / 8.5 (Samsung) e Good Lock Home Up

**Stile**
- Icone a squircle, tre misure (piccole, medie, grandi).
- Nomi delle app e nomi dei widget attivabili separatamente.

**Elementi e funzioni**
- Pile di widget; Now Bar (attività in corso: musica, timer, notifiche dal vivo).
- Edge panel: pannello laterale con app, funzioni e contatti, apribile sopra qualsiasi app.
- Cassetto delle app a pagine orizzontali, anche in ordine alfabetico.
- Home Up: "DIY Home" (posizionamento libero, fuori griglia), misura del contenuto dei widget (dall'80%), sfocatura dietro le icone, cartelle grandi, nomi delle app modificabili, animazioni di apertura delle app personalizzabili, effetti di passaggio tra pagine.
- Pallini o numeri di notifica; blocco della disposizione della home.

## Cosa You Launcher ha già

| Elemento | Da dove | You Launcher |
|---|---|---|
| Icone a tema, tinte, trasparenti, a colori | iOS | ✅ (A tema, Tinte, Trasparenti, A colori, Invertite) |
| Squircle e altre forme | Void, One UI | ✅ 8 forme |
| Misura delle icone, nomi on/off | One UI, iOS | ✅ |
| Pile di widget | iOS, One UI | ✅ (non automatiche) |
| Cartelle grandi | One UI | ✅ |
| App raccolte per categoria | iOS App Library | ✅ cassetto a sezioni |
| Nomi delle app modificabili | One UI | ✅ |
| Animazioni di apertura e di pagina | One UI | ✅ |
| Gesti configurabili | Void | ✅ |
| Pallini e numeri di notifica | One UI | ✅ |
| Blocco della home | One UI | ✅ |
| Barra di ricerca | iOS | ✅ |
| Sfondi animati | Void | ✅ 4 sfondi dalla scheda grafica |

## Stato
- Blocco A fatto (1.0.8): vetro tonale, widget trasparenti, icone scure, angoli continui, nomi e misura dei widget.
- Blocco B fatto (1.0.8): pila intelligente, attività in corso in At a Glance, cassetto Libreria, cassetto A pagine, colori e gradienti dalla palette negli sfondi.
- Blocco C fatto (1.0.9), con attenzione ai consumi: luce che segue l'inclinazione (sensore di gravità a ~16 Hz con consegna a gruppi, solo con la home in vista, spento con il risparmio energetico, ridisegno solo se il riflesso si sposta), increspature sugli sfondi animati (attive 1,6 s dopo un tocco, nessun costo a riposo), animazioni a molla (interpolatore calcolato, nessun fotogramma in più).

## Cosa possiamo prendere, tradotto in Material You

Material You non usa il vetro trasparente "neutro" di iOS: usa superfici tonali con i colori presi dallo sfondo. Dove gli altri mettono vetro, noi mettiamo **vetro tonale**: lo sfondo sfocato (c'è già, classe Glass) velato con il colore del contenitore di Material 3.

### Blocco A — Aspetto (sforzo basso)
1. **Materiale delle superfici**: Tonale (oggi) o Vetro tonale, per dock, barra di ricerca, cartelle aperte e cassetto. Da iOS 26 e Void.
2. **Widget trasparenti**: un tono "Trasparente" accanto a Standard, Contrasto e Accento. Da iOS 26.
3. **Icone scure automatiche**: con il tema scuro le icone a colori si scuriscono, come il modo Scuro di iOS.
4. **Angoli continui (squircle G2)** per widget, schede e fogli, al posto degli angoli tondi. Da Void e One UI.
5. **Nomi dei widget** sotto i widget, attivabili a parte. Da One UI.
6. **Misura del contenuto dei widget** (80-120%). Da One UI Home Up.

### Blocco B — Funzioni (sforzo medio)
1. **Pila intelligente**: la pila mostra da sola il widget giusto (calendario al mattino, musica quando suona, batteria in carica). Da iOS Smart Stack.
2. **At a Glance con le attività in corso**: timer, navigazione, chiamata, consegne, prese dalle notifiche in corso (il permesso c'è già). È la Now Bar di One UI tradotta in At a Glance.
3. **Cassetto "Libreria"**: un terzo stile con le sezioni come cartelle 2×2 in griglia. Da iOS App Library.
4. **Cassetto a pagine orizzontali**, anche alfabetico. Da One UI.
5. **Sfondo dalla home**: colore o gradiente generato dalla palette, con sfocatura. Da iOS 26.

### Blocco C — Effetti (sforzo alto, da misurare sulla batteria)
1. **Luce che segue l'inclinazione** su dock, barra e cartelle (sensori già presenti). Da iOS 26.
2. **Increspature al tocco** sugli sfondi animati. Da Void.
3. **Animazioni a molla** come Material 3 Expressive (fisica vera, non solo curve).

### Da non fare (per ora)
- Centro di controllo sostitutivo (Void): doppione del sistema, richiede un overlay sempre attivo.
- Edge panel (One UI): stesso problema dell'overlay.
- Posizionamento libero fuori griglia (DIY Home): molto lavoro e rischio di disordine; da rivalutare dopo.
