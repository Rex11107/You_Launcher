# You Launcher

Launcher Android in stile **Material You**: i colori di tutta la home arrivano dal tuo sfondo e cambiano con lui.

*English below.*

You Launcher nasce da [Dot Launcher](https://github.com/Rex11107/dot-launcher): stesse funzioni di fondo, aspetto rifatto da capo. Niente puntini, niente caratteri a matrice: schede arrotondate, icone a tema e i colori dinamici di Material 3.

## Funzioni

- **Colori dinamici**: su Android 12 e successivi la palette è quella del sistema, presa dallo sfondo. Su Android 8-11 la calcola l'app dal colore principale dello sfondo. In alternativa puoi scegliere un colore di partenza. Tema chiaro, scuro o automatico.
- **Icone a tema**: il simbolo delle app nei colori dello sfondo, come le icone a tema di Android 13, in quattro forme. Ci sono anche icone a colori, pacchetti di icone e icone personalizzate.
- **Oltre 30 widget**: schede Material 3 con angoli da 28dp e i ruoli di colore di Material 3 (superficie, contenitore primario, primario). Tra questi ci sono orologi, Riepilogo (data, meteo e prossimo evento), meteo (Open-Meteo, senza account), calendario, batteria, musica, contapassi, bussola, fasi lunari, note, contatori, tempo di utilizzo e focus. Si possono impilare e scorrere in verticale. Le icone dei widget sono [Material Symbols](https://fonts.google.com/icons).
- **Widget di sistema** delle app installate, ridimensionabili.
- **Cassetto a sezioni**: le app sono divise per tipo. Le sezioni si possono rinominare e ci sono contenitori e cartelle sulla home. L'ordine può essere libero, alfabetico o per app più usate. Ci sono anche l'uso a una mano e la sezione Lavoro per il profilo di lavoro.
- **Ricerca universale**: app, anche quelle nascoste se lo scegli, e scorciatoie. Poi impostazioni del telefono, contatti ed eventi. Calcolatrice e convertitore di unità. Sveglie e timer nell'app Orologio ("sveglia 7:30", "timer 10 min"). Motori web rispettosi della privacy (DuckDuckGo predefinito).
- **Pagina a sinistra**: chat con un'IA (Claude, ChatGPT, Gemini, OpenRouter o un servizio compatibile), notizie da feed RSS, calendario, attività con scadenza e promemoria ("pane domani alle 18") e note.
- **Impostazioni** come quelle di Android: categorie con ricerca, interruttori e pulsanti di Material 3, trascinamento laterale per tornare indietro.
- **Sfondi**: tinte unite, sfondi generati, due finestre con un gatto che seguono l'ora vera (campagna e città), quattro paesaggi che si muovono e cambiano luce con l'ora (Mare, Foglie, Nastri, Radura), undici sfondi animati disegnati dalla scheda grafica (buco nero, aurora, nebulosa, gradiente, vette, città, curve di livello, mare, pianeta, seta, neve) e le tue foto, da sistemare sullo schermo.
- **Gesti configurabili**, pallini di notifica personalizzabili e anteprima delle notifiche.
- **Benessere digitale**: tempo di utilizzo, limiti giornalieri, pausa prima di aprire, modalità focus.
- **Privacy**: app nascoste e app bloccate con impronta, volto o PIN. Le chiavi API restano solo sul telefono, cifrate con una chiave del Keystore di Android, ed escluse dai backup. Scegli tu se note, attività e app nascoste entrano nel backup Google. Nessun server nostro, nessuna statistica.
- Italiano e inglese, configurazione guidata, una copia automatica della home al giorno (le ultime sette, sul telefono), backup della configurazione su file, condivisione del layout, registro locale degli errori.

Rispetto a Dot Launcher mancano Dot Sveglia, la barra del volume, l'anello della fotocamera, l'orologio in carica e gli sfondi a puntini. Sveglie e timer passano all'app Orologio del telefono.

## Permessi

Ogni permesso serve a una funzione precisa e quasi tutti si chiedono solo quando la usi.

- **Internet**: meteo, notizie RSS, assistente IA (solo se lo configuri), controllo degli aggiornamenti.
- **Posizione approssimativa**: il meteo della tua zona.
- **Calendario e contatti**: widget Calendario e Riepilogo, ricerca di eventi e contatti.
- **Attività fisica**: contapassi.
- **Accesso ai dati di utilizzo** e **accesso alle notifiche** (da concedere a mano): benessere digitale, pallini e anteprima delle notifiche.
- **Foto, video e audio** (solo se attivi "File nella ricerca"): trovare i file per nome nella ricerca.
- **Stato della rete**: gli avvisi dell'isola quando Wi-Fi e VPN cambiano.
- **Modifica delle impostazioni di sistema** (da concedere a mano, facoltativo): solo la luminosità, dal pannello dell'isola.
- **Notifiche sensibili**: da Android 15 serve per riconoscere i codici di verifica e proporre "Copia codice". Lo dà Android al launcher predefinito; i codici restano sul telefono.
- **Notifiche e sveglie precise**: solo per i promemoria delle attività, anche dopo un riavvio.
- **Dispositivi vicini** (facoltativo): serve solo a scegliere il dispositivo Bluetooth già associato con cui Android permette di togliere il riquadro delle notifiche che mostra già l'isola. You Launcher non cerca né collega dispositivi.
- **Impostazioni protette** (facoltativo, si concede una volta con il debug wireless o da un computer): spegne il riquadro di Android per le notifiche mentre le mostra l'isola.
- **Profili nascosti**: lo Spazio privato di Android 15, che si apre dal lucchetto nel cassetto. Le sue app non entrano in ricerca, sezioni o copie.
- **Impronta o PIN**: app nascoste e app bloccate.
- **Installazione e rimozione di app**: aggiornamenti dell'app e voce Disinstalla.
- **Servizio di accessibilità** (facoltativo): gesti per bloccare lo schermo, screenshot, app recenti, l'isola attorno alla fotocamera e il blocco rigido del benessere digitale. Non legge il contenuto dello schermo.

I dati lasciano il telefono solo in questi casi:

- le richieste al servizio meteo, ai feed che scegli, al servizio IA che configuri e a GitHub per controllare gli aggiornamenti;
- il **backup Google** di Android, se è attivo sul telefono: salva la configurazione nel tuo account Google. In Impostazioni → Sistema, "Note e app nascoste nel backup Google" ha due opzioni:
  - **Salva tutto** (predefinita): anche note, attività, app nascoste e bloccate, limiti e città. Si ritrovano se perdi o azzeri il telefono.
  - **Solo l'aspetto**: home, dock, colori e gesti. Il resto non va nel cloud e, senza il vecchio telefono, non si recupera.

Le chiavi API non entrano mai nel backup. Nel passaggio diretto da un telefono all'altro si copia tutto, tranne le chiavi.

## Installazione

1. Scarica l'ultima versione: https://github.com/Rex11107/You_Launcher/releases/latest/download/YouLauncher.apk
2. Installala (Android 8 o successivo) e scegli You Launcher come app Home quando la configurazione guidata lo propone.

You Launcher ha un nome di pacchetto suo (`it.rex.youlauncher`): si installa accanto a Dot Launcher, senza sostituirlo.

## Compilazione

Java Android senza librerie esterne (minSdk 26, targetSdk 35). Ogni push su un ramo compila un APK di prova con GitHub Actions e lo carica come artifact. Un tag `v1.0.N` avvia la release ufficiale: APK firmato e pubblicato sul tag. Vedi [CONTRIBUTING](CONTRIBUTING.md), [CHANGELOG](CHANGELOG.md) e [SECURITY](SECURITY.md).

## Licenza

You Launcher è software libero, distribuito con licenza [GNU GPL versione 3](LICENSE), come Dot Launcher da cui deriva.

Le icone sono [Material Symbols](https://github.com/google/material-design-icons) di Google, con licenza Apache 2.0 (vedi `app/src/main/assets/fonts/LICENSE-MaterialSymbols.txt`). Il carattere di partenza è quello di sistema del telefono; quelli da scegliere sono versioni ridotte e rinominate di Bebas Neue, Righteous, Playfair Display, Space Grotesk, Comfortaa, Caveat e Orbitron, con licenza OFL (vedi `app/src/main/assets/fonts/LICENSE-Fonts-OFL.txt`). Meteo: [Open-Meteo](https://open-meteo.com/), dati con licenza CC BY 4.0.

Sfondi generati, sfondi animati (shader), disegni e icona dell'app sono originali di questo progetto e hanno la stessa licenza GPL-3.0. L'app non contiene foto, loghi, suoni o sfondi di altri: le icone delle app vengono dal telefono e le notizie dai feed che scegli.

You Launcher è un progetto indipendente, non collegato a Google né ad altre aziende. Android, Pixel e Material You sono marchi di Google LLC; gli altri nomi citati appartengono ai rispettivi proprietari e servono solo a descrivere la compatibilità.

---

## English

Material You launcher for Android: the whole home screen takes its colors from your wallpaper (system dynamic colors on Android 12+, computed from the wallpaper on Android 8-11). It's a full restyle of [Dot Launcher](https://github.com/Rex11107/dot-launcher), with themed icons, Material 3 widget cards, Material Symbols icons, Material 3 switches, buttons and sheets. It keeps the sectioned app drawer, universal search, the left page with AI chat, RSS news, calendar, tasks and notes, configurable gestures, digital wellbeing, hidden and locked apps, and no servers or analytics. Italian and English.

Download: https://github.com/Rex11107/You_Launcher/releases/latest/download/YouLauncher.apk · License: GPL-3.0 · Icons: Material Symbols (Apache 2.0).
