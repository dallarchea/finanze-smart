# Statistiche in due schede: "Questo ciclo" e "Ultimi mesi"

Data: 2026-12-05 · Dimensione: lavoro medio (una schermata riorganizzata, nessun dato nuovo da salvare)

## Perché

Quando apri le Statistiche vuoi sapere subito **come sta andando il ciclo in corso** e **quanto puoi ancora spendere prima di sforare**.
Oggi la schermata si apre con le medie degli ultimi 11 mesi, mescola periodi diversi senza dirlo ("spese in calo −30%" accanto a "questo ciclo sta correndo"),
ripete gli stessi numeri e occupa circa otto schermate.

"Sforare" si misura **sui soldi entrati nel ciclo** (decisione tua): entrate del ciclo − uscite del ciclo − uscite ancora attese prima dello stipendio.
È lo stesso calcolo della scheda "Fino allo stipendio" in Home (`UpcomingPlanner.forecast`), così i due numeri coincidono sempre.

## Obiettivi

- Aprendo Statistiche, in una schermata senza scorrere: entrati, spesi, in arrivo, disponibile fino allo stipendio, al giorno.
- Ogni numero dice a quale periodo si riferisce: o "questo ciclo" o "ultimi mesi", mai mescolati nella stessa scheda.
- Niente numeri che sembrano contraddirsi o che si ripetono.

## Non obiettivi

- Nessuna analisi nuova: si riorganizza e si chiarisce ciò che `FinancialAnalysis` e `UpcomingPlanner` già calcolano.
- La Home non cambia (resta la versione breve).
- Nessun cambio al modo di calcolare il "disponibile".

## Approcci considerati

1. **Due schede dentro Statistiche** — scelto da te. Separa i periodi, che è la causa principale della confusione; ogni scheda è corta.
2. Una pagina riordinata con "Questo ciclo" in cima e il resto sotto, in parte richiudibile: meno lavoro, ma resta lunga e i periodi si susseguono.
3. Solo correzioni puntuali (−100%, etichette): non risponde alla domanda principale.

## Design

In alto, sotto il titolo, un selettore a due voci **Questo ciclo | Ultimi mesi** (stile dei chip già usati). Si apre sempre su "Questo ciclo"; la scelta resta finché l'app è aperta.

### Scheda "Questo ciclo"

1. **Riepilogo del ciclo** (scheda gialla in cima, al posto della diagnosi):
   periodo "10 nov – 9 dic · mancano N giorni"; righe *Entrati*, *Spesi*, *In arrivo* (uscite attese, con i nomi principali);
   numero grande **Disponibile fino allo stipendio** e, se positivo, "X € al giorno"; se negativo, il messaggio attuale ("rimanda le spese non necessarie").
   Fonte: `UpcomingForecast` (stesso numero della Home).
2. **Ritmo**: spese ordinarie fatte finora contro quelle che di solito hai fatto allo stesso giorno del ciclo (media dei cicli chiusi).
   Testo tipo "Più veloce del solito: +240 € rispetto a questo punto del ciclo" / "In linea" / "Più lento". *(Mia proposta: è la parte "come sta andando"; il calcolo è nuovo ma usa solo dati già presenti.)*
3. **Uscite in arrivo**: elenco delle uscite attese (come nella Home, tutte visibili).
4. **Categorie: questo ciclo vs media**: la scheda attuale, corretta (vedi sotto).
5. **Spese straordinarie del ciclo**: elenco delle uscite fuori dall'ordinario (`oneOffs` del ciclo in corso), con l'importo, così si capisce subito perché il ciclo è diverso.
6. **Avvisi del ciclo**: solo i consigli che riguardano il ciclo in corso ("sta correndo", "categoria sopra la media", "spese straordinarie").

### Scheda "Ultimi mesi"

Tutto ciò che è media o storico, con il titolo "Ultimi N cicli chiusi":
1. Diagnosi con punteggio (testo accorciato: senza ripetere i numeri dei riquadri sotto).
2. Riquadri: entrate medie, uscite medie, margine medio, tasso di risparmio.
3. **Andamento** (6 / 12 mesi): solo cicli chiusi; **importo scritto sopra ogni barra**; mese migliore e peggiore.
   Un ciclo eccezionale non schiaccia più gli altri: la scala si ferma a circa il doppio del valore tipico e la barra fuori scala viene tagliata con il suo importo scritto. *(Mia proposta.)*
4. Consigli di lungo periodo e aumenti di prezzo.
5. **Indici** in un'unica scheda: indici di bilancio + regola 50/30/20 + costi fissi/variabili, senza ripetere il tasso di risparmio (già nei riquadri).
6. Spese ricorrenti, dove spendi di più, report.

### Correzioni di chiarezza

- **Categoria con spesa straordinaria** (es. Casa 9.077 € "−100%" in verde): quando la spesa ordinaria del ciclo è zero o quasi, al posto della percentuale si scrive "straordinaria"; la percentuale si mostra solo se confronta due spese ordinarie.
- **Costi fissi 40% e 41%**: non è un errore (uno è sulle entrate, l'altro sulle uscite) ma le etichette lo diranno: "41% delle uscite", "40% delle entrate".
- **Tasso di risparmio** mostrato una volta sola per scheda.
- **Etichette dei mesi**: un ciclo che va dal 10 novembre al 9 dicembre si chiama "Nov" come oggi, ma nel riepilogo si scrivono le date esatte.

## Lasciato a chi costruisce

- Disposizione grafica esatta, testi brevi, colori (seguendo lo stile esistente giallo/verde).
- Il calcolo del ritmo va messo in `FinancialAnalysis` (o in un oggetto puro accanto) e coperto da test, come il resto della logica.
- Nessuna modifica al database.
