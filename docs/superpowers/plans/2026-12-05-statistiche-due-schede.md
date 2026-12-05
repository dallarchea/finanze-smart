# Statistiche in due schede — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** La schermata Statistiche si apre su "Questo ciclo" (entrati, spesi, in arrivo, disponibile fino allo stipendio, ritmo) e sposta medie e storico in "Ultimi mesi", con i difetti di chiarezza corretti.

**Architecture:** La logica nuova (ritmo del ciclo, scala del grafico) va in oggetti puri in `utils/` con test JUnit; `FinancialAnalysis` riceve piccole aggiunte. `AnalysisScreen.kt` diventa un contenitore con il selettore delle schede; la scheda "Questo ciclo" vive in un file nuovo, "Ultimi mesi" riusa le card esistenti.

**Tech Stack:** Kotlin, Jetpack Compose Material3, JUnit 4, Gradle (`./gradlew.bat`).

**Spec:** `docs/superpowers/specs/2026-12-05-statistiche-due-schede-design.md`

## Global Constraints

- "Disponibile fino allo stipendio" = `UpcomingForecast.freeToSpend` di `UpcomingPlanner.forecast` (stesso numero della Home); nessun calcolo alternativo.
- Nessuna modifica al database né alla Home.
- Testi in italiano; stile esistente (`FlatCard`, `SectionHeader`, chip `FilterChip`, colori `AppTheme.finance`).
- La scheda iniziale è sempre "Questo ciclo"; la scelta resta con `rememberSaveable`.
- Commit senza alcuna attribuzione a Claude/Anthropic (niente `Co-Authored-By`).

## Review Focus

- Meno di 3 cicli chiusi (utente nuovo): il ritmo non si mostra, il resto della scheda sì.
- Ciclo appena iniziato (giorno 1, nessuna spesa): ritmo "in linea", nessun crash o divisione per zero.
- Ciclo senza entrate ancora (stipendio non arrivato): il disponibile è negativo e lo si dice, senza "X € al giorno".
- Tutti i cicli con importi simili: la scala del grafico non taglia nessuna barra.
- Categoria con sola spesa straordinaria: mai una percentuale, sempre "straordinaria".

---

### Task 0: Branch

- [ ] **Step 1:** Verificare che le 6 funzioni di `feat/nuove-funzionalita` siano committate (`git status` pulito); poi `git checkout -b feat/statistiche-due-schede`.

### Task 1: Ritmo del ciclo

**Files:**
- Create: `app/src/main/java/com/appgestionesoldi/utils/CyclePace.kt`
- Modify: `app/src/main/java/com/appgestionesoldi/utils/FinancialAnalysis.kt` (soglia straordinarie, righe ~184-186)
- Test: `app/src/test/java/com/appgestionesoldi/utils/CyclePaceTest.kt`

**Interfaces:**
- Produces:
  - `enum class PaceVerdict { FASTER, IN_LINE, SLOWER }`
  - `data class CyclePace(val dayOfCycle: Int, val spentSoFar: Double, val usualSoFar: Double, val verdict: PaceVerdict) { val difference: Double get() = spentSoFar - usualSoFar }`
  - `object CyclePaceCalculator { fun compute(transactions: List<Transaction>, cycle: FinanceCycle, today: LocalDate = LocalDate.now(), cyclesBack: Int = 6): CyclePace? }`
  - `FinancialAnalysis.oneOffThreshold(avgExpenses: Double): Double` = `maxOf(500.0, avgExpenses * 0.4)`, usato anche dentro `analyze` al posto del calcolo in linea.

Regole: spese ordinarie = `amount < 0`, categoria non esclusa (`Categories.isExcluded`), singolo importo sotto `oneOffThreshold(media mensile delle uscite dei cicli considerati)`. `usualSoFar` = media, sui cicli chiusi con movimenti (fino a `cyclesBack`), delle spese ordinarie con data ≤ inizio ciclo + (`dayOfCycle` − 1) giorni. Servono almeno 3 cicli chiusi, altrimenti `null`. Verdetto: `difference > max(50, usualSoFar * 0.10)` → FASTER; `< −` stessa soglia → SLOWER; altrimenti IN_LINE.

- [ ] **Step 1: Test che falliscono** (`FinanceCycle(salaryDay = 27)`, `today = 2026-12-03` → giorno 7 del ciclo 27 nov – 26 dic; tre cicli chiusi set/ott/nov con −100 € al giorno 2 e −300 € al giorno 20 del ciclo):
  - `piu veloce del solito`: ciclo attuale −250 € al giorno 3 → `usualSoFar == 100.0`, `spentSoFar == 250.0`, `verdict == FASTER`
  - `in linea`: ciclo attuale −120 € → `IN_LINE`
  - `piu lento`: nessuna spesa nel ciclo attuale → `spentSoFar == 0.0`, `SLOWER`
  - `le spese straordinarie non contano`: −120 € e −900 € → `spentSoFar == 120.0`
  - `servono tre cicli chiusi`: solo due cicli storici → `null`
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest --tests "*CyclePaceTest"` → FAIL (classe mancante)
- [ ] **Step 3:** Implementare `CyclePaceCalculator.compute` e `FinancialAnalysis.oneOffThreshold`.
- [ ] **Step 4:** Stesso comando → PASS; poi `./gradlew.bat testDebugUnitTest` → tutti verdi (FinancialAnalysisTest invariato).
- [ ] **Step 5:** Commit `feat: ritmo di spesa del ciclo rispetto al solito`

### Task 2: Ritocchi all'analisi (straordinarie, consigli del ciclo, scala del grafico)

**Files:**
- Modify: `app/src/main/java/com/appgestionesoldi/utils/FinancialAnalysis.kt` (`CategoryTrend` ~riga 28-41, `SavingTip` ~65-71, consigli ~329-360)
- Create: `app/src/main/java/com/appgestionesoldi/utils/TrendScale.kt`
- Test: `app/src/test/java/com/appgestionesoldi/utils/FinancialAnalysisTest.kt`, `app/src/test/java/com/appgestionesoldi/utils/TrendScaleTest.kt`

**Interfaces:**
- Produces:
  - `CategoryTrend.isOnlyExtraordinary: Boolean` = `current > 0.005 && currentOrdinary < 1.0`; `deltaPercent` restituisce `null` in quel caso.
  - `SavingTip.aboutCurrentCycle: Boolean = false`; `true` per "Spese straordinarie nel ciclo", "Questo ciclo sta correndo", "<categoria> sopra la media".
  - `object TrendScale { fun ceiling(values: List<Double>): Double }` = `min(max, 2 × mediana dei valori > 0)`, mai sotto la mediana; `1.0` se la lista è vuota o tutta zero.

- [ ] **Step 1: Test che falliscono**
  - FinancialAnalysisTest `categoria con sola spesa straordinaria`: con `sample()` più −9000 € "Fattura impresa" in Casa nel ciclo attuale → la `CategoryTrend` "Casa" ha `isOnlyExtraordinary == true` e `deltaPercent == null`.
  - FinancialAnalysisTest `consigli del ciclo marcati`: con `sample()` il consiglio "Ristoranti sopra la media" ha `aboutCurrentCycle == true`; ogni consiglio con titolo "Spese in calo" o "Ottimo tasso di risparmio" ha `false`.
  - TrendScaleTest: `ceiling(listOf(3000.0, 3100.0, 2900.0, 12365.0)) == 6100.0`; `ceiling(listOf(3000.0, 3200.0)) == 3200.0`; `ceiling(emptyList()) == 1.0`.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest` → FAIL sui test nuovi
- [ ] **Step 3:** Implementare le tre modifiche.
- [ ] **Step 4:** `./gradlew.bat testDebugUnitTest` → PASS
- [ ] **Step 5:** Commit `feat: analisi più chiara per spese straordinarie e consigli del ciclo`

### Task 3: Scheda "Questo ciclo" e selettore

**Files:**
- Create: `app/src/main/java/com/appgestionesoldi/StatsCurrentCycle.kt`
- Modify: `app/src/main/java/com/appgestionesoldi/AnalysisScreen.kt:73-154`, `app/src/main/java/com/appgestionesoldi/FinanceViewModel.kt` (nuovo flow)

**Interfaces:**
- Consumes: `CyclePaceCalculator.compute` (Task 1), `CategoryTrend.isOnlyExtraordinary`, `SavingTip.aboutCurrentCycle` (Task 2), `FinanceViewModel.upcoming: Flow<UpcomingForecast>` (esistente), `FinanceViewModel.cycle`.
- Produces:
  - `FinanceViewModel.cyclePace: Flow<CyclePace?>` (stessa sorgente di `financialReport`, `flowOn(Dispatchers.Default)`).
  - `@Composable fun CurrentCycleTab(report: FinancialReport, forecast: UpcomingForecast?, pace: CyclePace?)` in `StatsCurrentCycle.kt`: disegna un proprio `LazyColumn` con lo stesso padding di `AnalysisScreen`.
  - In `AnalysisScreen`: `private enum class StatsTab(val label: String) { CURRENT("Questo ciclo"), HISTORY("Ultimi mesi") }`, stato `rememberSaveable { mutableStateOf(StatsTab.CURRENT) }`, chip in cima.

Contenuto, nell'ordine della spec: riepilogo giallo (date "d MMM – d MMM · mancano N giorni", Entrati/Spesi/In arrivo, "Disponibile fino allo stipendio" grande, "X € al giorno" solo se positivo, altrimenti il testo già usato in `UpcomingCard`); ritmo ("Più veloce del solito: +240 € rispetto a questo punto del ciclo" / "In linea con il solito" / "Più lento del solito: −X €"), nascosto se `pace == null`; uscite in arrivo (tutte); `CategoriesCard` (spostata qui, con "straordinaria" al posto della percentuale quando `isOnlyExtraordinary`); spese straordinarie del ciclo da `report.oneOffs`; consigli con `aboutCurrentCycle`.

- [ ] **Step 1:** Implementare flow, tab e `CurrentCycleTab`; rendere `CategoriesCard`/`TipCard` non private o spostarle dove servono.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL
- [ ] **Step 3:** Commit `feat: Statistiche, scheda Questo ciclo`

### Task 4: Scheda "Ultimi mesi"

**Files:**
- Modify: `app/src/main/java/com/appgestionesoldi/AnalysisScreen.kt` (`TrendCard` ~234-306, `RatiosCard` ~361-393, `StructureCard` ~396-428, `DiagnosisCard`)
- Modify: `app/src/main/java/com/appgestionesoldi/utils/FinancialAnalysis.kt` (testo diagnosi ~491)

Ordine: diagnosi, riquadri, andamento, consigli senza `aboutCurrentCycle`, aumenti di prezzo, "Indici" (ratios senza "Tasso di risparmio" + 50/30/20 + fissi/variabili in un'unica card), ricorrenti, dove spendi di più, report. Sottotitolo della sezione: "Ultimi N cicli chiusi" (`r.monthsAnalyzed`).

- Andamento: solo cicli con `!isCurrent`; altezza = `min(valore, TrendScale.ceiling(...)) / ceiling`; importo abbreviato sopra ogni barra (es. "3,1k"); barra oltre la scala con un segno di taglio e l'importo intero.
- Etichette costi fissi: diagnosi "I costi fissi sono il 41% delle uscite"; indice rinominato "Costi fissi sulle entrate".
- Diagnosi: niente ripetizione di entrate/uscite/margine già nei riquadri; resta giudizio + costi fissi + tendenza.

- [ ] **Step 1:** Implementare.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, test verdi (aggiornare in FinancialAnalysisTest solo le asserzioni sul testo della diagnosi, se ce ne sono).
- [ ] **Step 3:** Commit `feat: Statistiche, scheda Ultimi mesi più chiara`

### Task 5: Verifica sul telefono

- [ ] **Step 1:** `adb install -r app/build/outputs/apk/debug/app-debug.apk` (conferma "Installa" sul telefono); aprire Statistiche.
- [ ] **Step 2:** Screenshot di entrambe le schede con `adb exec-out screencap -p`; controllare: si apre su "Questo ciclo"; il disponibile coincide con la Home (oggi −818 €); Casa mostra "straordinaria"; il grafico ha gli importi e novembre non schiaccia gli altri mesi; il tasso di risparmio compare una volta per scheda.
- [ ] **Step 3:** Commit di eventuali ritocchi; PR verso `main` senza attribuzioni.
