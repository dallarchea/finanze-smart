# Importazione con colonne riconosciute e movimenti provvisori — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Importare un estratto conto senza dover capire le colonne: l'app le riconosce dal contenuto, ricorda la scelta per formato e gestisce i movimenti non contabilizzati come provvisori.

**Architecture:** Tre pezzi di logica pura e testata in `utils/` (lettura tabellare, riconoscimento colonne, riconciliazione dei provvisori), poi l'integrazione in `FinanceViewModel.importRows`, nella finestra delle colonne e nel flusso di `MainActivity`. La memoria dei formati sta in DataStore.

**Tech Stack:** Kotlin, Jetpack Compose Material3, Room (schema invariato), DataStore, Apache POI, kotlin-csv; test JUnit in `app/src/test/java/com/appgestionesoldi/utils/`.

**Spec:** `docs/superpowers/specs/2026-12-05-importazione-colonne-automatiche-design.md`

## Global Constraints

- Nessun cambio di schema Room (versione resta 7). I provvisori usano il campo `source` esistente con `Transaction.SOURCE_PROVISIONAL = "provisional"`.
- Nessun formato di banca scritto a mano: Intesa passa dal riconoscimento per contenuto.
- Il primo file di un formato nuovo passa **sempre** dalla finestra di conferma (anche se il riconoscimento è sicuro); i formati noti si importano senza domande.
- Firma del formato = intestazioni normalizzate (minuscole, spazi compressi e tolti ai bordi) unite da `|`.
- Finestra di provvisorio: conferma con stesso importo (±0,005) e data del contabilizzato da `p.date` a `p.date + 5 giorni`; rimozione se il file ha movimenti contabilizzati con data > `p.date + 5 giorni` e nessuna corrispondenza.
- Testi in italiano nello stile esistente (`FlatCard`, `MappingDropdown`, colori `AppTheme.finance`). Messaggio finale nel formato "Importati 40 movimenti · 2 provvisori · 1 provvisorio confermato" (parti a zero omesse).
- Build/test: `./gradlew.bat testDebugUnitTest assembleDebug --console=plain -q` (Git Bash). File con fine riga CRLF: modificare con lo strumento Edit.
- Commit senza alcuna attribuzione a Claude/Anthropic (niente `Co-Authored-By`).

## Review Focus

- File Intesa: righe di preambolo prima dell'intestazione, con la parola "Data" in una riga del filtro ("I movimenti selezionati sono:", "Data", …): l'intestazione va trovata comunque (test in Task 2).
- CSV italiani separati da `;` (oggi letti con la virgola e quindi illeggibili): il separatore va riconosciuto (test in Task 2).
- Righe finali di totale o vuote ("Saldo contabile", celle vuote): non devono diventare movimenti né confondere il riconoscimento (test in Task 1 e 2).
- Reimportare lo stesso file due volte, con righe in attesa: nessun doppione, i provvisori restano provvisori (test in Task 3).
- Preautorizzazione: provvisorio −100 € e poi contabilizzato −45 € dieci giorni dopo nel file successivo → resta solo il −45 € (test in Task 3).

---

### Task 1: Riconoscimento delle colonne dal contenuto

**Files:**
- Create: `app/src/main/java/com/appgestionesoldi/utils/ColumnDetector.kt`
- Test: `app/src/test/java/com/appgestionesoldi/utils/ColumnDetectorTest.kt`

**Interfaces:**
- Produces:
  - `data class ColumnMapping(val date: Int, val amount: Int, val description: Int, val category: Int? = null, val status: Int? = null)` (indici di colonna).
  - `data class DetectedColumns(val mapping: ColumnMapping?, val confident: Boolean)` — `mapping` null se manca data, importo o descrizione.
  - `object ColumnDetector { fun detect(headers: List<String>, rows: List<List<String>>): DetectedColumns; fun isPending(status: String?): Boolean; fun signature(headers: List<String>): String }`

Regole (dallo spec): data = ≥80% delle celle non vuote leggibili con `parseDate`, a parità intestazione con "data" e più a sinistra; importo = ≥80% numeri (via `parseAmount`, scartando celle che sono date), con almeno 2 valori distinti, a parità intestazione con "importo"/"amount"; descrizione = colonna di testo restante, esclusi i "codici" (≥80% celle senza spazi e con cifre), con più valori distinti (a parità testo medio più lungo); categoria = intestazione con "categoria"/"category"; stato = colonna di testo con ≤5 valori distinti di cui almeno uno `isPending`. `isPending` vero se il testo (minuscolo) contiene "non contabilizz", "da contabilizzare", "in attesa", "pending", "autorizzat". `confident` falso se due colonne pareggiano per data o importo senza che l'intestazione decida. Le celle vuote non contano nelle percentuali; righe con meno celle delle intestazioni vanno trattate come celle vuote.

- [ ] **Step 1: Test che falliscono** in `ColumnDetectorTest`:
  - `riconosce il formato Intesa`: intestazioni `["Data","Operazione","Dettagli","Conto o carta","Contabilizzazione","Categoria ","Valuta","Importo"]`, 6 righe tipo `["03/12/2026","Pagamento Tramite Pos","Torrefazione Caffe Gras","Conto 1000/00003696","NON CONTABILIZZATO","Ristoranti e bar","EUR","-4,5"]` con dettagli e importi diversi, metà "CONTABILIZZATO" → `mapping == ColumnMapping(date=0, amount=7, description=2, category=5, status=4)`, `confident == true`.
  - `csv con data iso e importo con punto`: `["Booking date","Amount","Payee","Reference"]`, 6 righe tipo `["2026-11-02","-12.30","Esselunga Milano","REF0001"]` con Payee e Reference tutti diversi → `mapping == ColumnMapping(date=0, amount=1, description=2)`: le colonne "codice" (≥80% celle senza spazi, con cifre, es. `REF0001`) sono escluse dalla descrizione.
  - `due colonne data vince quella chiamata data`: `["Valuta","Data","Importo","Descrizione"]` con le prime due colonne entrambe date → `date == 1`, `confident == true`.
  - `righe di totale e vuote non confondono`: come Intesa più una riga `["","","","","","","Saldo contabile","1.234,56"]` e una riga vuota → stesso mapping.
  - `senza importi mapping nullo`: solo colonne di testo → `mapping == null`, `confident == false`.
  - `isPending`: vero per "NON CONTABILIZZATO", "In attesa", "PENDING"; falso per "CONTABILIZZATO", "", null.
  - `signature`: `signature(listOf(" Data ","Importo  ","Categoria ")) == "data|importo|categoria"`.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest --tests "*ColumnDetectorTest" --console=plain -q` → FAIL (riferimenti non risolti)
- [ ] **Step 3:** Implementare `ColumnDetector`.
- [ ] **Step 4:** stesso comando → PASS
- [ ] **Step 5:** Commit `feat: riconoscimento delle colonne dell'estratto conto dal contenuto`

### Task 2: Lettura unica del file e righe importate

**Files:**
- Modify: `app/src/main/java/com/appgestionesoldi/DataParser.kt` (sostituire `parseCsvData`, `parseExcelData`, `extractHeaders` con le funzioni sotto; `findHeaderRowIndex`, `parseAmount`, `parseDate`, `getFileName` restano)
- Modify: `app/src/main/java/com/appgestionesoldi/utils/Categorizer.kt` (`ImportedRow` + `val pending: Boolean = false`)
- Test: `app/src/test/java/com/appgestionesoldi/utils/StatementTableTest.kt`

**Interfaces:**
- Consumes: `ColumnMapping`, `ColumnDetector.isPending` (Task 1).
- Produces:
  - `data class StatementTable(val headers: List<String>, val rows: List<List<String>>)` (righe di dati dopo l'intestazione, celle come testo; date Excel già in `dd/MM/yyyy`).
  - `suspend fun readStatement(context: Context, uri: Uri): StatementTable?` — Excel via POI (primo foglio), altrimenti CSV con separatore riconosciuto; null se illeggibile.
  - `fun detectDelimiter(firstLines: List<String>): Char` — il più frequente tra `;`, `,`, `\t` nelle prime righe non vuote.
  - `fun tableFromRows(raw: List<List<String>>): StatementTable` — usa `findHeaderRowIndex`, intestazioni vuote → "Colonna N".
  - `fun StatementTable.toImportedRows(mapping: ColumnMapping): List<ImportedRow>` — salta righe con data e importo vuoti o data illeggibile (`parseDate` null); `pending = ColumnDetector.isPending(stato)`.

- [ ] **Step 1: Test che falliscono** in `StatementTableTest`:
  - `intestazione intesa dopo il preambolo`: righe grezze `[["I movimenti selezionati sono:"],["Data","01/11/2026 - 03/12/2026"],["Conti e Carte:","Tutti"],[],["Data","Operazione","Dettagli","Conto o carta","Contabilizzazione","Categoria ","Valuta","Importo"],[...dati]]` → `tableFromRows(raw).headers[2] == "Dettagli"` e `rows.size` = numero di righe dati.
  - `separatore punto e virgola`: `detectDelimiter(listOf("Data;Descrizione;Importo","01/12/2026;Bar;-2,50")) == ';'`; con virgole → `','`.
  - `righe importate`: tabella Intesa con una riga "NON CONTABILIZZATO" importo "-4,5" e una "CONTABILIZZATO" importo "1.234,56" e una riga "Saldo contabile" senza data → 2 righe; la prima `pending == true`, `amount == -4.5`, `description == "Torrefazione Caffe Gras"`; la seconda `pending == false`, `amount == 1234.56`.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest --tests "*StatementTableTest" --console=plain -q` → FAIL
- [ ] **Step 3:** Implementare; aggiornare `MainActivity` (righe ~370-395) perché usi `readStatement` + `toImportedRows` con la `CsvMappingDialog` attuale finché il Task 4 non la sostituisce (mappare i nomi scelti in indici). Nessun altro cambio di comportamento.
- [ ] **Step 4:** `./gradlew.bat testDebugUnitTest assembleDebug --console=plain -q` → PASS
- [ ] **Step 5:** Commit `refactor: lettura unica di CSV ed Excel, separatore riconosciuto`

### Task 3: Movimenti provvisori

**Files:**
- Create: `app/src/main/java/com/appgestionesoldi/utils/ProvisionalReconciler.kt`
- Modify: `app/src/main/java/com/appgestionesoldi/Transaction.kt` (`SOURCE_PROVISIONAL = "provisional"`), `FinanceViewModel.kt` (`importRows` ~321-382), `Components.kt` (TransactionRow: "· provvisorio"), `utils/MovementSearch.kt` (~58: origine "Provvisorio" nel CSV), `Dialogs.kt` (~399: un provvisorio si modifica come un movimento importato)
- Test: `app/src/test/java/com/appgestionesoldi/utils/ProvisionalReconcilerTest.kt`

**Interfaces:**
- Consumes: `ImportedRow.pending` (Task 2).
- Produces:
  - `data class Reconciliation(val confirmed: List<Pair<Transaction, ImportedRow>>, val removed: List<Transaction>, val remainingRows: List<ImportedRow>)`
  - `object ProvisionalReconciler { fun reconcile(provisional: List<Transaction>, rows: List<ImportedRow>): Reconciliation }` — regole della sezione "provvisori" dello spec e dei Global Constraints; tra più candidati sceglie la data più vicina, poi la descrizione più simile (stessa chiave `Categorizer` se esiste, altrimenti la prima). `remainingRows` = righe non usate per confermare.

In `importRows`: prima della deduplica, `reconcile(provvisori salvati, righe)`; i confermati si aggiornano (data/parsedDate/descrizione/importo della banca, `source = SOURCE_IMPORT`, categoria e campi delle spese divise invariati); i rimossi si cancellano; poi `remainingRows` seguono il percorso attuale (deduplica, notifiche); le righe `pending` nuove entrano con `source = SOURCE_PROVISIONAL`. Una riga pending già presente come provvisorio identico (stessa chiave di deduplica) non si duplica. Messaggio finale secondo i Global Constraints.

- [ ] **Step 1: Test che falliscono** in `ProvisionalReconcilerTest`:
  - `conferma con stesso importo entro 5 giorni`: provvisorio −4,50 del 01/12 "Torrefazione", riga contabilizzata −4,50 del 03/12 → `confirmed.size == 1`, `removed` vuoto, `remainingRows` senza quella riga.
  - `preautorizzazione annullata`: provvisorio −100 del 01/11 "Q8", righe contabilizzate −45 del 02/11 "Q8" e −20 del 12/11 → `removed == [provvisorio]`, `remainingRows` contiene −45 e −20.
  - `file troppo vecchio non decide`: provvisorio del 01/12, righe contabilizzate fino al 04/12 senza corrispondenza → né confermato né rimosso.
  - `riga ancora in attesa non conferma`: provvisorio −4,50 01/12, riga −4,50 01/12 `pending = true` → non confermato, la riga resta in `remainingRows`.
  - `due candidati vince la data più vicina`: provvisorio −10 del 01/12, righe −10 del 05/12 e −10 del 02/12 → confermato con quella del 02/12.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest --tests "*ProvisionalReconcilerTest" --console=plain -q` → FAIL
- [ ] **Step 3:** Implementare reconciler e integrazione.
- [ ] **Step 4:** `./gradlew.bat testDebugUnitTest assembleDebug --console=plain -q` → PASS
- [ ] **Step 5:** Commit `feat: movimenti non contabilizzati come provvisori`

### Task 4: Formati ricordati e finestra con esempi

**Files:**
- Modify: `app/src/main/java/com/appgestionesoldi/data/SettingsRepository.kt` (mappe dei formati), `Dialogs.kt` (`CsvMappingDialog` ~627-688 e Impostazioni ~221), `MainActivity.kt` (flusso ~215 e ~370-395), `FinanceViewModel.kt` (passaggi verso il repository)

**Interfaces:**
- Consumes: `ColumnDetector.detect/signature`, `ColumnMapping` (Task 1); `readStatement`, `toImportedRows` (Task 2); `importRows` (Task 3).
- Produces:
  - `SettingsRepository`: `suspend fun savedMapping(signature: String): ColumnMapping?`, `suspend fun saveMapping(signature: String, mapping: ColumnMapping)`, `suspend fun forgetMappings()` — un'unica chiave stringa in DataStore (es. "statement_formats"), una riga per formato `firma=date,amount,description,category,status` con `-` per i facoltativi assenti.
  - `@Composable fun CsvMappingDialog(table: StatementTable, initial: ColumnMapping?, onDismiss: () -> Unit, onConfirm: (ColumnMapping) -> Unit)` — menu Data, Importo, Descrizione, "Categoria della banca (facoltativa)", "Stato (facoltativo)"; sotto ogni menu "es. <valore della prima riga di dati non vuota in quella colonna>"; sottotitolo "L'app le ha riconosciute dal contenuto: controlla e importa." quando `initial != null`, altrimenti "Indica quali colonne contengono data, importo e descrizione.".

Flusso: file scelto → `readStatement` (null → snackbar attuale "Impossibile leggere il file. Usa un CSV o un Excel.") → firma → mapping salvato? importa subito : finestra con `detect(...).mapping` precompilato → conferma salva il mapping e importa. Impostazioni: voce "Dimentica i formati degli estratti conto" sotto "Esporta tutti i movimenti", con snackbar "Formati dimenticati".

- [ ] **Step 1:** Implementare repository, finestra e flusso.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest assembleDebug --console=plain -q` → BUILD SUCCESSFUL
- [ ] **Step 3:** Commit `feat: formati degli estratti conto ricordati e colonne con esempi`

### Task 5: Verifica e PR (controller)

- [ ] Emulatore con dati dimostrativi: importare un CSV `;` e un xlsx in formato Intesa preparati a mano (dati inventati) con una riga NON CONTABILIZZATO: prima volta finestra con esempi corretti, seconda volta import diretto, provvisorio visibile; poi un secondo file con la riga contabilizzata → "1 provvisorio confermato".
- [ ] PR verso main senza attribuzione.
