# Rapporto di validazione

Data dell'ultima prova: 15 novembre 2026, fuso Europe/Rome.

## Build e test automatici

Comando:

```text
mvn test
```

Esito: `BUILD SUCCESS`, 32 test, 0 failure, 0 error, 0 skipped.

Copertura funzionale dei test:

- selezione `ceil(N/3)` e confronto numerico delle versioni semantiche;
- earliest affected version coerente;
- FV ricavata dal primo fix commit collegato e non dalla `resolutionDate` o dalle `fixVersions` Jira, incluso il caso di backport multipli;
- Proportion Total: tutti i ticket senza IV usano la stessa media calcolata sull'intero insieme dei ticket con IV nota;
- assenza di cold start: se non esistono ticket validi per calcolare P, il calcolo fallisce esplicitamente;
- formule aggregate di processo, incluso `NFix` che conta soltanto i fix commit presenti nell'intervallo Git della release;
- metriche statiche WMC/CBO/RFC/LCOM e LOC senza commenti;
- schema CSV con 27 colonne ed escaping di un path contenente virgola;
- Basic SZZ end-to-end su un repository Git temporaneo: modifica di una classe di produzione, diff delle righe rimosse e `git blame` del parent.
- priorita' snapshot: tag ufficiale quando presente, fallback temporale quando il tag manca.
- esclusione dei commit amministrativi SVN sui tag e degli hash meccanici configurati;
- eliminazione di spazi finali/EOL senza ignorare il whitespace semanticamente significativo dentro le stringhe Java.
- costruzione disgiunta di B+ e C, copia appaiata B con il solo `NSmells=0` e
  target mancante, senza modificare A;
- riuso sul controfattuale del preprocessing appreso sul training, senza rifit;
- lettura univoca del `BClassifier` selezionato dalla Milestone 2 e separazione
  fra formula ufficiale di prevenzione e transizioni predette appaiate.

## Prova reale della Milestone 3

L'entrypoint `it.uniroma2.isw2.openjpa.whatif.Milestone3Main` e' terminato con
`BUILD SUCCESS`. Ha letto A e la configurazione selezionata dalla Milestone 2,
riaddestrando `RandomForest/Balancing` sull'intero A.

| Dataset | Istanze | Actual Buggy | Estimated Buggy |
| --- | ---: | ---: | ---: |
| A | 11.657 | 1.560 | 1.767 |
| B+ | 7.806 | 1.418 | 1.613 |
| B | 7.806 | non disponibile | 1.200 |
| C | 3.851 | 142 | 154 |

La formula richiesta dalle slide produce 218 buggy potenzialmente prevenute,
pari al 13,9744% delle buggy di A e al 15,3738% delle buggy con smell. Il controllo
appaiato rileva 420 transizioni predette `Yes -> No`, 7 transizioni `No -> Yes` e
una riduzione netta stimata di 413. Interpretazione e limiti sono documentati in
`docs/MILESTONE3_REPORT.md`.

Due esecuzioni consecutive della Milestone 3 hanno prodotto i sei file di output
identici byte per byte. Un controllo separato ha verificato cardinalita',
partizione A/B+/C, allineamento B+/B, azzeramento degli smell e assenza del target
reale in B.

## Prova end-to-end reale

Repository: clone del repository ufficiale `apache/openjpa`, con tutti i tag.

Esito: `BUILD SUCCESS`; 587 secondi per la seconda esecuzione completa di controllo.

- Release Jira `released`, con data valida, `X.Y.Z` e snapshot risolvibile: 36.
- Release selezionate: 12.
- Fix commit collegati: 2.927.
- Associazioni di classe prodotte da SZZ: 3.613.
- Ticket con IV nota: 564; ticket con IV stimata: 470.
- Proportion Total: 2,210061.
- Commit amministrativi/meccanici esclusi dagli intervalli: 23.
- Righe `(release, classe)`: 11.657.
- Righe `Buggy=Yes`: 1.560 (13,38%).
- Duplicati `(Release, Class)`: 0.
- Righe class-release con almeno uno smell PMD: 7.806.
- Righe con almeno un fix nell'intervallo (`NFix>0`): 917.

Release incluse e righe:

| Release | Data Jira | Snapshot | Classi | Buggy |
| --- | --- | --- | ---: | ---: |
| 0.9.0 | 2006-08-26 | `DATE_FALLBACK:refs/remotes/origin/master` | 880 | 74 |
| 0.9.6 | 2006-11-29 | `TAG:0.9.6-incubating` | 899 | 161 |
| 0.9.7 | 2007-04-27 | `TAG:0.9.7-incubating` | 900 | 152 |
| 1.0.0 | 2007-08-28 | `TAG:1.0.0` | 950 | 110 |
| 1.0.1 | 2007-11-09 | `TAG:1.0.1` | 951 | 105 |
| 1.0.2 | 2008-02-18 | `TAG:1.0.2` | 956 | 110 |
| 1.1.0 | 2008-05-22 | `TAG:1.1.0` | 979 | 122 |
| 1.0.3 | 2008-07-23 | `TAG:1.0.3` | 956 | 104 |
| 1.2.0 | 2008-08-12 | `TAG:1.2.0` | 985 | 184 |
| 1.2.1 | 2009-03-18 | `TAG:1.2.1` | 985 | 180 |
| 1.2.2 | 2010-01-18 | `TAG:1.2.2` | 985 | 131 |
| 2.0.0 | 2010-04-22 | `TAG:2.0.0` | 1.231 | 127 |

L'ordine e' cronologico, non lessicografico o per major. L'ingresso delle tre release 0.9 porta il primo terzo a 12 elementi: `2.0.1` e `1.0.4`, presenti nella precedente esecuzione tag-only, non rientrano piu' nella porzione selezionata. Soltanto `0.9.0` usa il fallback temporale; tutte le altre release della porzione usano un tag ufficiale.

## Controlli indipendenti sul CSV

- 27 colonne esatte: identificatori, 22 feature, `NSmells`, target.
- Tutte le 11.657 righe hanno campi numerici finiti e parsabili.
- Dominio target esatto: `Yes`, `No`.
- Nessuna notazione scientifica.
- `LOC` minimo: 1.
- `ChangeEntropy` nell'intervallo `[0, 1]`.
- `Ownership` nell'intervallo `[0.142857, 1]`.
- Nessun duplicato della chiave naturale `(Release, Class)`.
- Nessun path di test nella popolazione.
- Nessun valore mancante o infinito. I valori negativi compaiono soltanto nelle metriche di churn, dove sono ammessi dalla definizione.

Controllo specifico della release `1.2.1` dopo la pulizia: 939 classi su 985
non hanno revisioni nell'intervallo, `NR` massimo 7, `MAX_ChgSet` massimo 20 e
2.453 LOC complessivamente toccate. I precedenti commit SVN di creazione,
cancellazione e spostamento del tag non fanno piu' risultare modificate tutte le
classi della release.

## Artefatti

- `output/milestone1/openjpa_milestone1.csv`: dataset reale prodotto dalla prova.
- `README.md`: avvio IntelliJ/Maven, workflow, formule e assunzioni.
- `docs/REFERENCE_REVIEW.md`: confronto dei progetti Meola/Jin e difetti evitati.
- `src/test`: test automatici riproducibili.
- `output/milestone3`: dataset B+/B/C, tabella what-if, modello e riepilogo della
  prevenzione.

## Avvertenze

### Correzione della contaminazione da commit meccanici

La storia Git di OpenJPA deriva in parte da SVN. I commit con `git-svn-id` sotto
`/tags/` rappresentano copie, cancellazioni o spostamenti amministrativi e non
revisioni di sviluppo: vengono ora esclusi dalle metriche e da Basic SZZ.
Le differenze esclusivamente di spazi a fine riga, righe vuote o terminazioni EOL sono
neutralizzate con le opzioni Git di confronto appropriate. I commit puramente
meccanici che non possono essere riconosciuti senza ambiguita' dal contenuto
sono esclusi solo tramite la lista esplicita `git.excluded.commits`; non viene
usata alcuna soglia sul numero di file, per non eliminare refactoring o modifiche
funzionali legittime. Il CSV riportato sopra e' stato rigenerato applicando
questa correzione.

La prova fotografa Jira e il repository al 14 novembre 2026. Due esecuzioni complete
consecutive hanno prodotto un CSV identico byte per byte (SHA-256
`dbf14c7e92103d6916b9f4bfe3af855efb6aacb102eb9f92189d16af74eff461`).
Una nuova esecuzione può comunque differire se cambiano metadati Jira o ref Git.
Il CSV consegnato è quindi accompagnato da data, elenco release e regole di
selezione; per una replica formale conviene archiviare anche il clone Git o il
mapping completo tag-hash.
