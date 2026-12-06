<p align="center">
  <img src="docs/banner.svg" alt="Finanze Smart — i tuoi soldi, fino al prossimo stipendio" width="100%">
</p>

<p align="center">
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8.0%2B-0A0A0A?style=flat-square&logo=android&logoColor=FACC15">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-1.9-0A0A0A?style=flat-square&logo=kotlin&logoColor=FACC15">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-0A0A0A?style=flat-square&logo=jetpackcompose&logoColor=FACC15">
  <img alt="Privacy" src="https://img.shields.io/badge/dati-solo%20sul%20telefono-16A34A?style=flat-square">
</p>

<p align="center">
  Un'app Android per tenere i conti <b>a cicli di stipendio</b>, non a mesi di calendario.<br>
  Registra da sola i pagamenti, capisce dove vanno i soldi e ti dice quanto puoi spendere oggi.
</p>

<p align="center">
  <img src="docs/screenshots/home.png" width="18.5%" alt="Home">&nbsp;
  <img src="docs/screenshots/mov.png" width="18.5%" alt="Movimenti">&nbsp;
  <img src="docs/screenshots/goals.png" width="18.5%" alt="Obiettivi">&nbsp;
  <img src="docs/screenshots/stats.png" width="18.5%" alt="Statistiche, questo ciclo">&nbsp;
  <img src="docs/screenshots/stats-mesi.png" width="18.5%" alt="Statistiche, ultimi mesi">
</p>
<p align="center"><sub>Home · Movimenti · Obiettivi · Statistiche: questo ciclo e ultimi mesi — dati dimostrativi</sub></p>

---

## Cosa fa

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>💶 Fino allo stipendio</h3>
      Il mese parte dal giorno in cui arriva lo stipendio. La Home mostra entrate, uscite e
      <b>quanto puoi spendere al giorno</b> fino al prossimo accredito, già al netto delle
      spese ricorrenti che devono ancora arrivare (affitto, bollette, abbonamenti) e delle
      quote per gli obiettivi.
    </td>
    <td width="50%" valign="top">
      <h3>📲 Pagamenti registrati da soli</h3>
      Legge le notifiche di <b>Google Wallet</b>, <b>Samsung Wallet</b> e dell'<b>app della banca</b>
      (compreso l'accredito dello stipendio) e propone il movimento già compilato e
      categorizzato. Gli esercenti abituali vengono <b>registrati da soli</b>, con un tasto
      “Annulla” nella notifica; la doppia notifica banca + wallet diventa un solo movimento
      e i nomi corretti a mano vengono ricordati. Nessun'altra app viene letta.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <h3>🧠 Statistiche in due schede</h3>
      <b>Questo ciclo</b>: entrati, spesi, in arrivo e quanto resta fino allo stipendio, il
      <b>ritmo</b> rispetto a come spendi di solito allo stesso giorno del ciclo, le categorie
      sopra la media e le spese straordinarie. <b>Ultimi mesi</b>: diagnosi, andamento dei
      cicli chiusi, indici, pagamenti ricorrenti e <b>aumenti di prezzo</b> degli abbonamenti
      (“Netflix: +1,00 €, 12 € in più l'anno”).
    </td>
    <td valign="top">
      <h3>🎯 Obiettivi e spese previste</h3>
      Fondo emergenza, vacanze, l'assicurazione di maggio: per ognuno l'app calcola la
      quota mensile, ti dice se sei in linea e quanto pesa sul tuo margine reale.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <h3>🔔 Budget e avvisi</h3>
      Budget per categoria con suggerimenti basati sullo storico, avvisi all'80% e al 100%,
      promemoria delle scadenze e un <b>riepilogo ogni lunedì</b> della settimana appena
      passata.
    </td>
    <td valign="top">
      <h3>🔐 Sicurezza e backup</h3>
      Blocco con <b>impronta o PIN</b>, backup completo in un file JSON da salvare dove vuoi
      e ripristino in un tocco. Import dell'estratto conto (CSV/Excel): le colonne vengono
      <b>riconosciute dal contenuto</b> e ricordate per quel formato, i movimenti non ancora
      contabilizzati entrano come <b>provvisori</b> e si confermano da soli col file successivo.
    </td>
  </tr>
  <tr>
    <td valign="top">
      <h3>🍕 Spese divise</h3>
      Una cena per quattro conta solo per la tua parte: dividi la spesa in 2, 3 o 4, scrivi
      chi ti deve il resto e la Home mostra <b>chi ti deve quanto</b> finché non segni
      “Saldato”.
    </td>
    <td valign="top">
      <h3>🔎 Ricerca ed esportazione</h3>
      Cerca tra tutti i movimenti per nome o importo (“&gt;50”, “16,50”), su questo ciclo,
      quest'anno o da sempre, ed <b>esporta in CSV</b> per Excel. Una spesa molto più alta del
      solito per quell'esercente o categoria viene segnalata subito.
    </td>
  </tr>
  <tr>
    <td colspan="2" valign="top">
      <h3>🏦 Più conti</h3>
      All'apertura scegli il conto: il principale, con il ciclo dello stipendio, e quanti
      <b>conti di risparmio</b> vuoi, ognuno con numero, nome modificabile e carte collegate.
      Il conto di risparmio ha la sua Home con <b>saldo, interessi dell'anno</b> e previsione a
      12 mesi in base al tasso. I versamenti dal principale contano in “Messi da parte”, i
      pagamenti con la carta di quel conto finiscono lì da soli e l'estratto conto si importa
      nel conto giusto.
    </td>
  </tr>
</table>

<table align="center">
  <tr>
    <td valign="middle" align="center"><img src="docs/screenshots/widget.png" width="360" alt="Widget"><br><sub>Widget per la schermata Home</sub></td>
    <td valign="middle" align="center"><img src="docs/screenshots/home-light.png" width="200" alt="Tema chiaro"><br><sub>Tema chiaro</sub></td>
    <td valign="middle" align="center"><img src="docs/screenshots/conti.png" width="200" alt="Scelta del conto"><br><sub>Scelta del conto</sub></td>
    <td valign="middle" align="center"><img src="docs/screenshots/risparmio.png" width="200" alt="Conto di risparmio"><br><sub>Conto di risparmio</sub></td>
  </tr>
</table>

## Privacy

- **Niente server, niente account.** I dati restano nel database dell'app sul telefono.
- L'accesso alle notifiche serve solo a riconoscere i pagamenti delle app supportate; tutto il resto viene ignorato.
- Il backup è un file che crei tu e salvi dove vuoi tu.

## Sotto il cofano

| | |
|---|---|
| **Linguaggio** | Kotlin, coroutine e Flow |
| **UI** | Jetpack Compose, Material 3, tema scuro e chiaro |
| **Dati** | Room (KSP), DataStore |
| **Widget** | Jetpack Glance |
| **Lavori in background** | WorkManager (budget, scadenze, riepilogo settimanale) |
| **Sicurezza** | AndroidX Biometric |

```
app/src/main/java/com/appgestionesoldi/
├── data/       database, impostazioni, backup
├── payments/   ascolto delle notifiche di pagamento
├── planner/    avvisi e lavori pianificati
├── security/   blocco con impronta/PIN
├── utils/      analisi finanziaria, categorie, previsioni (testate)
├── widget/     widget Glance
└── *.kt        schermate Compose e ViewModel
```

## Compilare

Serve **JDK 17** e l'Android SDK (minSdk 26, targetSdk 35).

```bash
./gradlew assembleDebug        # APK di debug
./gradlew testDebugUnitTest    # test della logica finanziaria
```

## In arrivo

- [ ] Saldo reale del conto e previsione a fine ciclo
- [ ] Backup automatico settimanale
- [ ] Report mensile in PDF
