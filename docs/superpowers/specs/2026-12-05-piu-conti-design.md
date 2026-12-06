# Più conti: principale e conto di accumulo, separati

Data: 2026-12-05 · Dimensione: progetto (nuova tabella dei conti, cambio di schema Room 7 → 8, Home nuova per il conto di accumulo)
Stato: da approvare (domande del revisore risolte; "Messi da parte" scelto da te)

## Perché

Hai un secondo conto, con una carta collegata a Google Wallet, che usi come **riserva del conto principale** ("conto di accumulo"):
ci versi dal principale e rende interessi (3%). Oggi l'app conosce un solo insieme di movimenti, quindi:
- i pagamenti con la carta del conto di accumulo finiscono mescolati con quelli del principale;
- il suo estratto conto non si può distinguere dall'altro, e i bonifici che arrivano dal principale entrerebbero come **entrate**
  (nel principale sono già giroconti: lo stesso spostamento conterebbe due volte);
- non c'è un posto dove vedere quanto c'è nella riserva e quanto cresce.

## Obiettivi

- **Conti separati** (tua scelta): aprendo l'app scegli il conto; dentro un conto vedi solo i suoi movimenti, numeri e statistiche.
- Ogni conto ha un **numero** (quello della banca) e un **alias modificabile** (tua scelta) che è il nome mostrato.
- Due tipi di conto:
  - **Principale**: tutto come oggi (ciclo dallo stipendio, "Fino allo stipendio", budget, spese previste, obiettivi, avvisi, widget).
  - **Accumulo**: una Home dedicata con saldo, interessi, versamenti, spese con la carta e previsione a 12 mesi.
- I movimenti finiscono **da soli nel conto giusto**: notifiche wallet dalle ultime 4 cifre della carta, estratti conto dal formato del file.
- Uno spostamento fra due tuoi conti non è mai né un'entrata né una spesa.
- Gli estratti conto con importi scritti come testo con la valuta ("-4 EUR", "0.02 EUR") si importano (oggi danno zero righe).

## Non obiettivi

- Saldo reale del conto **principale** (resta in "In arrivo" nel README).
- Budget, spese previste, obiettivi, avvisi e riepilogo settimanale per il conto di accumulo: restano solo del principale.
- Collegare l'obiettivo "Fondo emergenza" al saldo dell'accumulo (proposto, non confermato: eventualmente dopo).
- Vista "tutti i conti insieme" con totali sommati.
- Più di un conto principale con stipendi diversi (il tipo "principale" è uno solo; si possono aggiungere altri conti di accumulo).

## Anti-obiettivi

- Perdere o spostare male i movimenti di oggi: dopo l'aggiornamento tutto deve trovarsi nel conto principale, identico a prima.
- Un backup vecchio che non si ripristina più.
- Il numero del conto che esce dal telefono: resta nel database locale come ogni altro dato.

## Approcci considerati

1. **Conti veri nell'app** — scelto (implicito nella tua risposta su numero e alias): tabella dei conti, ogni movimento ha il suo conto,
   ogni schermata filtra per il conto aperto. Lavoro grande e cambio di schema, ma regge un terzo conto e la scelta all'apertura.
2. Conto di accumulo come obiettivo speciale: metà del lavoro, nessun cambio di schema, ma niente scelta del conto, spese della carta
   mescolate nelle statistiche del principale e nessun terzo conto. Scartato perché va contro la separazione che vuoi.
3. Un database separato per ogni conto: isolamento facile, ma giroconti fra conti e backup diventano complicati. Scartato.

## Design

### Dati

- Nuova tabella **conti**: id, numero (testo come lo scrivi tu, es. IBAN o "1000/0000xxxx"), alias, tipo (`MAIN` / `SAVINGS`),
  ultime 4 cifre delle carte collegate (zero o più), e solo per l'accumulo: tasso annuo (%), saldo iniziale e data del saldo iniziale.
- Ogni movimento ha il **conto** a cui appartiene. Anche i pagamenti in attesa di conferma ("Da confermare") e i provvisori.
- Migrazione 7 → 8: si crea il conto principale (alias "Conto principale", numero vuoto, tipo `MAIN`) e tutti i movimenti esistenti
  vanno lì. Il numero si aggiunge poi dalle impostazioni del conto.
- I formati di estratto conto ricordati (già in DataStore) ricordano anche **a quale conto** appartiene quel formato.
- Backup: include i conti. Un backup vecchio senza conti si ripristina tutto nel conto principale.

### Scelta del conto

```
Finanze Smart

┌──────────────────────────────┐
│ Conto principale             │
│ 1000/0000…  · Fino allo      │
│ stipendio: 963 €             │
└──────────────────────────────┘
┌──────────────────────────────┐
│ Accumulo · carta •1234       │
│ Saldo 1.312,40 €             │
└──────────────────────────────┘
       + Aggiungi un conto
```

- All'apertura compare la scelta; con **un solo conto** si entra direttamente (mia proposta: con un conto solo la scelta è inutile).
- Dentro un conto, il nome in alto (alias) riporta alla scelta.
- "Aggiungi un conto": numero, alias, tipo, cifre della carta; per l'accumulo anche tasso (proposto 3%), saldo attuale e data.
- Impostazioni del conto: modificare alias, numero, cifre della carta, tasso, **correggere il saldo** (nuovo saldo di partenza da oggi).
  Il conto principale non si elimina; un conto di accumulo si elimina solo se non ha movimenti (mia proposta).

### Home del conto di accumulo

```
Accumulo                              ‹ conti

Saldo                     1.312,40 €
Interessi quest'anno      +  31,80 €
Versato questo mese       +  70,00 €
Speso con la carta        −  21,00 € (questo mese)

Tra 12 mesi, senza altri versamenti:  ~1.352 €

Movimenti
  Interessi                 +0,02 €   3 dic
  Pagamento con carta       −4,00 €  27 nov
  Versamento dal principale +50,00 € 17 nov
```

- **Saldo** = saldo iniziale + somma dei movimenti del conto dalla data del saldo iniziale.
- **Interessi**: le righe di liquidazione interessi ("Liquidazione interessi…", "interessi", "competenze") sono una categoria propria
  (netto di commissioni, come lo dà la banca), non un'entrata.
- **Versamenti / prelievi**: i bonifici fra il conto di accumulo e un altro tuo conto sono giroconti; qui si mostrano come
  "Versato" (in entrata) o "Prelevato" (in uscita), non come entrate e spese.
- **Speso con la carta**: le uscite che non sono giroconti.
- **Previsione**: saldo × (1 + tasso/12)^12, senza versamenti futuri. Il tasso è annuo (mia scelta: i conti di accumulo lo danno così);
  si cambia nelle impostazioni del conto. Lordo, senza tasse.
- Il "mese" della Home di accumulo è il mese di calendario (non c'è stipendio).

### Conto principale

- Resta tutto com'è, ma ogni schermata, calcolo, statistica, ricerca, esportazione CSV e widget guarda **solo** i movimenti del principale.
- Un versamento dal principale verso un tuo conto di accumulo (riconosciuto come giroconto fra tuoi conti) va nella categoria
  **Risparmi**, quindi conta in "Messi da parte" (tua scelta). Vale per i movimenti nuovi: lo storico resta com'è. Le uscite non cambiano
  (Risparmi e Giroconti sono già esclusi dalle spese).

### Dove finiscono i movimenti

- **Notifica wallet**: se il testo contiene le ultime 4 cifre di una carta ("•••• 1234", "*1234") collegata a un conto → quel conto.
  Altrimenti → conto principale. Nella scheda "Da confermare" si può cambiare il conto prima di salvare (mia proposta).
- **Notifica dell'app della banca**: stessa regola sulle cifre della carta; senza cifre → conto principale.
- **Estratto conto**: nella finestra "Colonne del file" (che compare alla prima importazione di ogni formato nuovo) c'è anche
  il menu **Conto**, preimpostato sul conto aperto in quel momento; la scelta viene ricordata col formato. Un formato già noto
  importa direttamente nel suo conto, qualunque conto sia aperto.
- Se il file ha una colonna tipo "Conto o carta" e un valore contiene il numero di un conto o le cifre di una sua carta, quella riga va
  in quel conto (mia proposta; altrimenti la riga va nel conto del formato).
- Deduplica, provvisori e conferme dalle notifiche lavorano **dentro lo stesso conto**: un movimento non conferma mai un provvisorio
  di un altro conto.
- Movimento inserito a mano: va nel conto aperto.

### Riconoscere i giroconti fra i tuoi conti

- Sono giroconti le righe con categoria Giroconti (come oggi) e quelle collegate a un altro tuo conto (vedi "Decisioni" in fondo).
- Nel conto principale non cambia la regola di oggi.

### Importi con la valuta

- `parseAmount` accetta "EUR"/"€" prima o dopo il numero, con o senza spazio ("-4 EUR", "0.02 EUR", "EUR -4,50").
  Anche il riconoscimento della colonna importo li considera numeri.

## Rischi

- La migrazione dello schema è irreversibile sul telefono: va testata su una copia dei dati (backup JSON) prima dell'installazione
  sul telefono vero, e l'app deve fare un backup automatico prima di migrare se possibile.
- Molte query e schermate oggi non filtrano per conto: dimenticarne una mescola i conti. Serve un controllo esplicito di ogni punto
  che legge i movimenti (Home, Movimenti, Obiettivi, Statistiche, ricerca, esportazione, widget, avvisi, riepilogo settimanale).

## Lasciato a chi costruisce

- Come tenere il "conto aperto" (stato nel ViewModel, salvato in DataStore per riaprire l'ultimo?) e la navigazione.
- Forma esatta della tabella dei conti (carte come testo separato da virgole o tabella a parte), purché la migrazione sia testata.
- Testi brevi in italiano nello stile esistente; nessun nome di banca nei testi visibili.

## Decisioni prese dopo la lettura del revisore (mie, da controllare)

- **Collegare le due metà di un giroconto**: un movimento di un conto è giroconto fra tuoi conti se nella descrizione c'è il numero
  di un altro tuo conto, oppure se in un altro tuo conto c'è un movimento di segno opposto e stesso importo (±0,005) entro 5 giorni.
  Le sole parole "bonifico ricevuto" non bastano: un bonifico di un amico resta un'entrata. Nessun campo di collegamento nel database:
  si classifica ogni riga, cercando l'altra metà al momento dell'importazione o della notifica. Se l'altra metà arriva dopo,
  all'importazione successiva la prima viene riclassificata (solo se la categoria era quella automatica).
- **Cosa è per conto e cosa è dell'app**: per conto sono movimenti, "Da confermare", provvisori e formati degli estratti conto.
  Regole di categoria e nomi corretti degli esercenti restano **dell'app** (valgono per tutti i conti). Obiettivi, spese previste,
  budget, ciclo e giorno dello stipendio sono **del principale**.
- **Saldo iniziale**: è il saldo **a fine giornata** della data indicata; contano i movimenti con data successiva.
  I movimenti precedenti restano visibili ma non cambiano il saldo. "Correggi saldo" aggiunge un nuovo punto di partenza
  (saldo a fine giornata di oggi) senza toccare la storia; vale l'ultimo punto di partenza.
- **Formato ricordato in un conto diverso da quello aperto**: si importa nel conto del formato e il messaggio lo dice
  ("Importati 12 movimenti in Accumulo"). I formati ricordati prima dell'aggiornamento appartengono al principale.
- **Backup prima della migrazione**: non automatico. La migrazione ha un test con un database versione 7 di prova, e prima di
  installare sul telefono vero si fa un backup JSON dall'app (passo dell'installazione, non codice).
- **Widget, avvisi, riepilogo settimanale**: sempre e solo il conto principale, qualunque conto sia aperto.

## Nomi e numero di conti (tue indicazioni del 6 dicembre)

- La parola **"accumulo" non compare mai** nell'app. Internamente il tipo resta `SAVINGS`, ma nei testi non si nomina.
- Finché non metti un alias, un conto si chiama **"Conto" + ultime 4 cifre del numero** (es. "Conto ••9622"); senza numero, "Conto" + progressivo.
  Il conto principale si chiama "Conto principale" finché non gli dai un alias.
- **Conti illimitati**: puoi aggiungerne quanti vuoi. Uno solo è quello dello stipendio (il principale, con la Home di oggi);
  tutti gli altri hanno la Home con saldo, interessi, versati, speso con la carta e previsione.
- Nel modulo "Aggiungi un conto" non c'è la scelta del tipo: numero, alias (facoltativo), carte, saldo attuale e
  "Tasso di interesse annuo" (facoltativo, 0 se il conto non rende; nessuna previsione se il tasso è 0).
