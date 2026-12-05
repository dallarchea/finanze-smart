# Importazione dell'estratto conto: colonne capite dal contenuto

Data: 2026-12-05 · Dimensione: lavoro medio (logica pura nuova, finestra delle colonne rivista, movimenti provvisori; nessun cambio di schema)
Stato: approvato (sezione "provvisori" aggiunta dopo la tua scelta)

## Perché

Importando un estratto conto la parte difficile è **capire quali sono le colonne giuste** (tua risposta).
Oggi la finestra "Colonne del file" mostra quattro menu con i soli nomi delle colonne, a ogni importazione, e i nomi ingannano:
nel file Intesa ci sono *Operazione* ("Pagamento Tramite Pos") e *Dettagli* ("Torrefazione Caffe Gras"), e *Valuta* contiene "EUR", non una data.

## Obiettivi

- L'app capisce le colonne **dal contenuto** del file, per qualunque banca (tua scelta): quale contiene date, quale importi, quale i nomi.
- La scelta viene **ricordata per quel formato di file**: dalla seconda volta lo stesso estratto conto si importa senza domande.
- Quando serve chiedere, ogni colonna mostra un **esempio** del suo contenuto.

## Non obiettivi

- Nessun formato di banca scritto a mano: anche Intesa passa dal riconoscimento per contenuto.
- File con entrate e uscite in due colonne separate (Dare/Avere): restano come oggi, si sceglie una colonna. *(Mia proposta: si aggiunge dopo, se ti serve.)*
- Anteprima dei movimenti prima di importare: fuori da questo lavoro.
- Nessuna modifica allo schema del database né al modo in cui i movimenti vengono categorizzati.

## Approcci considerati

1. **Riconoscere dal contenuto e ricordare per formato** — scelto da te.
2. Solo finestra più chiara con esempi e ricordo dell'ultima scelta: meno lavoro, ma chiede sempre la prima volta e a ogni banca nuova.
3. Solo il formato Intesa preimpostato: zero domande per Intesa, nessun aiuto per le altre banche.

## Design

### Riconoscimento (logica pura, testata)

Dalle righe del file (dopo la riga di intestazione già trovata da `findHeaderRowIndex`) si guardano fino a ~50 righe di dati:
- **Data**: la colonna in cui la gran parte delle celle non vuote (almeno 80%) è una data leggibile da `parseDate`.
  Se più colonne sono date (data contabile e data valuta), vince quella con l'intestazione che contiene "data" ed è più a sinistra.
- **Importo**: la colonna in cui almeno l'80% delle celle è un numero (con virgola o punto, segno, "€"), non una data, e con valori diversi tra loro.
  A parità vince l'intestazione con "importo"/"amount".
- **Descrizione**: tra le colonne di testo rimaste, quella con **più valori diversi** e testi più lunghi
  (così *Dettagli* batte *Operazione*, e *Valuta* con sempre "EUR" è esclusa).
- **Categoria della banca**: intestazione con "categoria"/"category", facoltativa.
- Il risultato dice anche se il riconoscimento è **sicuro** (data, importo e descrizione trovati senza ambiguità).

### Memoria per formato

- La "firma" di un formato è l'elenco delle intestazioni normalizzate (minuscole, senza spazi in più).
- Per ogni firma si salva la scelta di colonne in DataStore (impostazioni), non nel database.

### Flusso

1. Scegli il file come oggi.
2. Se il formato è **già noto** → si importa subito con le colonne ricordate.
3. Se è **nuovo** → compare la finestra con le colonne già scelte dal riconoscimento e, sotto ogni menu, un esempio della prima riga
   (es. *Descrizione: Dettagli · "Torrefazione Caffe Gras"*). Basta toccare "Importa"; la scelta viene salvata.
   *(Mia proposta: anche quando il riconoscimento è sicuro, il primo file di un formato nuovo passa dalla conferma, così un errore non entra in silenzio.)*
4. Nelle impostazioni, una voce "Dimentica i formati degli estratti conto" per ricominciare se una scelta salvata è sbagliata.

```
Colonne del file
L'app le ha riconosciute dal contenuto: controlla e importa.
Data         [Data ▾]            es. 03/12/2026
Importo      [Importo ▾]         es. -4,50
Descrizione  [Dettagli ▾]        es. Torrefazione Caffe Gras
Categoria    [Categoria ▾]       es. Ristoranti e bar
                         Annulla   Importa
```

### Movimenti non contabilizzati: provvisori (tua scelta)

Oggi una riga "NON CONTABILIZZATO" entra come movimento normale: una preautorizzazione (benzinaio 100 €, poi addebito 45 €)
resta come spesa fantasma, e se alla contabilizzazione cambiano data o descrizione il movimento compare due volte.

- **Colonna dello stato**, riconosciuta dal contenuto come le altre: una colonna di testo con pochi valori diversi, di cui almeno uno indica
  un movimento in attesa ("non contabilizzat…", "da contabilizzare", "in attesa", "pending", "autorizzat…"). Facoltativa: senza, tutte le righe sono contabilizzate.
  Fa parte della scelta di colonne ricordata per il formato e compare nella finestra come "Stato (facoltativo)" con il suo esempio.
- Le righe in attesa entrano come movimenti **provvisori**: nuova origine `Transaction.SOURCE_PROVISIONAL = "provisional"` nel campo `source`
  già esistente (nessun cambio di schema). Contano nei conti come gli altri; nell'elenco mostrano "· provvisorio".
- **A ogni importazione** successiva, per ogni provvisorio già salvato:
  - se nel file c'è un movimento **contabilizzato** con lo stesso importo, datato dal giorno del provvisorio a 5 giorni dopo
    (a parità, quello con la descrizione più simile), il provvisorio **diventa** quel movimento: data, descrizione e importo della banca,
    origine "import", e restano categoria e divisione scelte da te. Il contabilizzato non viene aggiunto una seconda volta;
  - se non c'è, ma il file arriva con movimenti contabilizzati **oltre 5 giorni** dopo la data del provvisorio,
    il provvisorio viene **tolto** (preautorizzazione annullata o importo cambiato: entra il movimento vero, se c'è);
  - altrimenti resta provvisorio (il file è troppo vecchio per dirlo). Se la stessa riga è ancora in attesa nel nuovo file, non si duplica.
- Un provvisorio che corrisponde a un pagamento già registrato da una notifica non viene aggiunto (come oggi per le righe contabilizzate),
  e il pagamento resta "Notifica" finché non arriva la riga contabilizzata.
- Il messaggio finale li conta: "Importati 40 movimenti · 2 provvisori · 1 provvisorio confermato".

## Lasciato a chi costruisce

- Soglie esatte e criteri di parità del riconoscimento, purché coperti da test (file tipo Intesa, CSV con data in formato ISO, file con due colonne data).
- Dove mettere la logica (es. `utils/ColumnDetector.kt`) e come leggere le righe una sola volta per anteprima e riconoscimento.
- Testi brevi, in italiano, nello stile esistente.
