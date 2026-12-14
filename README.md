# OpenJPA - Progetto ISW2

Progetto Java 17/Maven per costruire il dataset class-level della Milestone 1,
confrontare i classificatori della Milestone 2, svolgere l'analisi what-if della
Milestone 3 e caratterizzare il refactoring automatico della Milestone 4 sul
progetto Apache OpenJPA.

Il programma usa esclusivamente:

- release Jira marcate `released`, con `releaseDate` ISO valida e nome strettamente `X.Y.Z`;
- release con snapshot Git risolvibile: tag ufficiale quando disponibile, altrimenti fallback temporale;
- il primo `ceil(N/3)` delle release valide, come indicato dalle slide (`ignore last 66%`);
- priorita' snapshot `TAG` -> `DATE_FALLBACK` sull'ultimo commit di `origin/master`
  non successivo alla data Jira;
- classi, interfacce ed enum sotto `src/main/java`, escludendo test, target,
  sorgenti generati e dichiarazioni `@interface` che CK non modella come classi.

I pattern predefiniti coprono `X.Y.Z`, `openjpa-parent-X.Y.Z` e i vecchi tag `X.Y.Z-incubating`. L'ordine di risoluzione e' configurabile. Se nessun pattern risolve un tag, `git.date.fallback.ref` indica il ramo usato dal fallback. Questa scelta include release Jira come `0.9.0`, che non possiedono un tag omonimo.

## Avvio in IntelliJ

1. Aprire il `pom.xml` come progetto Maven in IntelliJ e scegliere un JDK 17.
2. Eseguire l'entrypoint della milestone desiderata:
   - `it.uniroma2.isw2.openjpa.app.Milestone1Main` per la Milestone 1;
   - `it.uniroma2.isw2.openjpa.ml.Milestone2Main` per la Milestone 2;
   - `it.uniroma2.isw2.openjpa.whatif.Milestone3Main` per la Milestone 3;
   - `it.uniroma2.isw2.openjpa.refactoring.Milestone4Main` per la Milestone 4.

Al primo avvio il programma clona automaticamente il repository ufficiale OpenJPA
in `work/repositories/openjpa`. Il clone completo puo' richiedere alcuni minuti e
richiede una connessione Internet. Per riutilizzare un clone gia' presente, basta
impostarne il percorso (assoluto o relativo) in `repository.path` dentro
`config.properties`; in quel caso non viene effettuato alcun clone.

Da terminale:

```bash
mvn clean test
mvn exec:java
mvn -Dexec.mainClass=it.uniroma2.isw2.openjpa.ml.Milestone2Main exec:java
mvn -Dexec.mainClass=it.uniroma2.isw2.openjpa.whatif.Milestone3Main exec:java
mvn compile -Dexec.mainClass=it.uniroma2.isw2.openjpa.refactoring.Milestone4Main exec:java
```

Per usare un file di configurazione diverso:

```bash
mvn exec:java -Dconfig.file=/percorso/config.properties
```

Il dataset viene scritto, per impostazione predefinita, in
`output/milestone1/openjpa_milestone1.csv`. Una run completa interroga Jira,
scandisce la storia Git, crea worktree temporanei per PMD e può richiedere tempo.

## Milestone 2

La Milestone 2 legge il CSV prodotto dalla Milestone 1 senza interrogare nuovamente
Jira o Git. Confronta `RandomForest`, `NaiveBayes` e `IBk` con cinque strategie di
feature selection (`None`, `InfoGain`, `Spearman`, wrapper forward e wrapper backward),
ciascuna sia senza sia con balancing: in totale vengono valutate 30 configurazioni.

- La valutazione ufficiale richiesta dalle slide e' la 10-times 10-fold
  cross-validation; viene usata anche per scegliere il modello finale.
- Il walk-forward viene prodotto come controllo temporale aggiuntivo: ogni release
  viene prevista usando soltanto le release precedenti.
- `Project`, `Release` e `Class` sono identificatori e non entrano nel modello.
- `InfoGain + Ranker` e `Spearman + Ranker` selezionano le migliori 6 feature.
- I wrapper forward e backward cercano un sottoinsieme specifico per il classificatore,
  usando AUC della classe `Yes` in una 3-fold interna al training. Per contenere il
  costo della ricerca, il valutatore wrapper RandomForest usa 10 alberi; la
  RandomForest valutata nel fold esterno mantiene invece la configurazione completa.
  Il valutatore wrapper IBk usa una ricerca esatta KD-tree al posto della scansione
  lineare, senza cambiare distanza o numero di vicini.
- Ogni selezione viene rifatta all'interno del training fold: il test non contribuisce
  ne' al ranking ne' alla ricerca wrapper.
- La standardizzazione viene appresa sul training e poi applicata al test.
- `Resample` bilancia soltanto il training; il test conserva la distribuzione reale.
- Precision, Recall e F1 sono riferite alla classe positiva `Buggy=Yes`.
- `NPofB20` usa un budget pari al 20% delle LOC e ordina per probabilita' buggy/LOC.

Il `BClassifier` viene scelto sui risultati della 10-times 10-fold massimizzando lo score
trasparente `(AUC + Kappa + NPofB20) / 3`. I parametri sono in `config.properties`.
I wrapper richiedono molti piu' addestramenti delle tecniche filter; l'esecuzione
completa puo' quindi richiedere sensibilmente piu' tempo rispetto alla vecchia matrice.

Gli output sono:

- `output/milestone2/walk_forward_details.csv`: 11 release di test per ognuna delle 30 configurazioni;
- `output/milestone2/cross_validation_summary.csv`: medie delle 10 ripetizioni;
- `output/milestone2/classifier_comparison.csv`: confronto finale e riga `Selected=Yes`.

Protocollo, risultati e assunzioni della prova reale sono documentati in
[`docs/MILESTONE2_REPORT.md`](docs/MILESTONE2_REPORT.md).

## Milestone 3

La Milestone 3 legge il dataset A della Milestone 1 e il file
`classifier_comparison.csv` della Milestone 2. Dalla sola riga `Selected=Yes`
ricava automaticamente il `BClassifier`, lo riaddestra sull'intero dataset A e
costruisce i dataset richiesti dalle slide:

- `B+`: sole istanze di A con `NSmells > 0`, mantenendo il target reale;
- `C`: sole istanze di A con `NSmells = 0`, mantenendo il target reale;
- `B`: copia di B+ con il solo `NSmells` impostato a zero e `Buggy` sconosciuto.

La standardizzazione e l'eventuale feature selection vengono apprese soltanto su
A. Il balancing riguarda soltanto il training finale. B+, B e C non vengono
usati per rifittare il preprocessing o il classificatore. B conserva lo stesso
ordine e tutte le stesse feature di B+: cambia esclusivamente `NSmells`.

Gli output sono scritti in `output/milestone3`:

- `what_if_table.csv`: valori Actual/Estimated per A, B+, B e C;
- `prevention_summary.csv`: misure di prevenzione e controlli controfattuali;
- `model_used.csv`: modello M2 riutilizzato, metriche CV e training finale;
- `datasets/dataset_B_plus.csv`, `dataset_B.csv`, `dataset_C.csv`: dataset derivati.

Le formule principali seguono direttamente le slide:

- `PreventedTotal = EstimatedBuggy(B+) - EstimatedBuggy(B)`;
- `PreventedProportion = PreventedTotal / ActualBuggy(A)`;
- `PreventedAmongSmellyBuggy = PreventedTotal / ActualBuggy(B+)`.

Il report completo, inclusi risultati, interpretazione e limiti causali, e' in
[`docs/MILESTONE3_REPORT.md`](docs/MILESTONE3_REPORT.md).

## Milestone 4

La Milestone 4 seleziona due classi dell'ultima release ufficiale configurata
(`milestone4.release`, attualmente `4.2.0`), indipendentemente dal primo terzo
di release usato per il dataset delle Milestone 1-3. L'analisi usa una whitelist
del solo modulo `openjpa-kernel`, quindi tutti gli altri moduli sono esclusi.
Le classi vengono ordinate per `NSmells` dopo avere applicato i filtri su LOC,
WMC, smell, classe pubblica concreta, Javadoc della classe, metodi pubblici
documentati e ricchezza delle firme: almeno 6 parametri pubblici complessivi,
almeno 2 metodi parametrizzati e almeno un metodo con 3 parametri. Le metriche
statiche e gli smell della release finale vengono ricalcolati direttamente sul
relativo snapshot Git. Per
`Matteo`, `M=13` e `13 mod 5=3`: vengono scelte la quarta classe dall'inizio e la
quarta dalla fine della graduatoria.

L'entrypoint risolve esclusivamente il tag Git ufficiale della release finale,
estrae le classi `C_0`, genera `C_1`-`C_4`, compila ogni versione, applica i test
cumulativi BB/CF/MT e ricalcola PMD e CK. Esporta inoltre la graduatoria, la
diagnostica, le correlazioni con la bugginess e i prompt per replicare
l'esperimento con Microsoft Copilot.

Gli output sono in `output/milestone4`; protocollo, risultati e minacce alla
validita' sono documentati in
[`docs/MILESTONE4_REPORT.md`](docs/MILESTONE4_REPORT.md).

## Flusso

1. Jira: scarica release e bug `Fixed` in stato `Closed` o `Resolved`.
2. Release: applica i filtri, risolve prima i tag e poi gli eventuali fallback temporali, quindi seleziona il primo terzo.
3. Intervalli: per ogni snapshot sceglie il predecessore Git più vicino, usando il predecessore stesso se antenato oppure il merge-base se le storie divergono; i merge commit e le operazioni amministrative SVN sui tag sono esclusi.
4. Inventario: legge le sole classi Java di produzione, calcola LOC/CK con CK 0.7.0 e conta con PMD le violazioni `design` e `bestpractices`.
5. Link Jira/Git: riconosce chiavi `OPENJPA-N` nell'intero messaggio dei commit.
6. SZZ basic: per ogni fix analizza le righe preesistenti rimosse o sostituite e usa `git blame` sul parent. Una classe entra nel labeling solo se SZZ trova almeno una riga precedente.
7. Proportion Total: ricava FV dalla prima release successiva al fix commit, usa la prima affected version Jira coerente e calcola una sola media globale sui ticket con IV nota per stimare quelli senza IV.
8. Metriche: calcola le change metrics nell'intervallo della release e le sole feature esplicitamente storiche sull'intera storia raggiungibile. Le differenze ignorano spazi a fine riga, righe vuote ed EOL; ulteriori commit meccanici verificati possono essere elencati in `git.excluded.commits`.
9. CSV: scrive 22 feature, `NSmells` e `Buggy`.

## Release e labeling

Le release vengono ordinate per data e poi per versione semantica. Gli indici usati da Proportion appartengono alle release Jira valide con uno snapshot Git risolvibile. La colonna diagnostica mostrata a console distingue `TAG:<nome>` da `DATE_FALLBACK:<ref>`.

- `OV`: ultima release con data non successiva alla creazione del ticket.
- `FV`: prima release con `releaseDate` non precedente al giorno UTC del primo fix commit collegato al ticket. Se un ticket ha piu' fix commit, viene usato quello cronologicamente piu' antico; le `fixVersions` Jira e la `resolutionDate` non determinano FV.
- `IV`: prima affected version valida con `IV <= OV` e `IV < FV`.
- `P = (FV - IV) / (FV - OV)` per i ticket con IV nota e `FV != OV`.
- `IV_stimata = round(FV - (FV - OV) * media(P))`, limitata a `[1, OV]`.
- Una classe individuata da SZZ è `Buggy=Yes` nelle release dell'intervallo semiaperto `[IV, FV)` in cui la classe esiste.

La media di P è **Total**, come nel progetto di Jin: viene calcolata una volta su tutti i ticket con IV nota e `FV != OV`, prima di stimare gli altri ticket. Non esiste un cold start né un parametro configurabile di fallback. Se non esiste alcun ticket utilizzabile per calcolare P, la pipeline si interrompe esplicitamente invece di inventare un valore. Quando `FV == OV`, la formula di stima restituisce `IV=OV`.

L'uso di fix futuri per riconoscere che un difetto era già presente in una release serve a costruire il target storico e non entra nelle feature. `NFix` conta soltanto i fix commit appartenenti all'intervallo Git della release misurata.

## Formule delle colonne

Sia `J(c,R)` l'insieme dei commit non-merge dell'intervallo Git della release `R`
che modificano sostanzialmente la classe `c`, dopo i filtri descritti sotto. Le metriche di cambiamento usano esclusivamente `J`;
`Age` e `Ownership` conservano invece la storia precedente della classe.

| Colonna | Definizione implementata |
| --- | --- |
| `LOC` | Valore `loc` prodotto da CK 0.7.0 per la classe top-level dello snapshot. |
| `LOC_Touched` | `Σ(i∈J)(added_i + deleted_i)`. |
| `NR` | Numero di revisioni distinte in `J`. |
| `NFix` | Revisioni in `J` il cui messaggio è collegato a un bug Jira valido. |
| `NAuth` | Autori e-mail distinti in `J`; `%aE` applica l'eventuale `.mailmap`. |
| `LOC_Added` | `Σ added_i`. |
| `MAX_LOC_Added` | `max(added_i)`. |
| `AVG_LOC_Added` | `LOC_Added / NR`. |
| `Churn` | `Σ(added_i - deleted_i)`. |
| `MAX_Churn` | `max(added_i - deleted_i)` sulle revisioni reali, anche se negativo. |
| `AVG_Churn` | `Churn / NR`. |
| `ChgSetSize` | Somma dei file committati insieme alle revisioni della classe. |
| `MAX_ChgSet` | Massimo change-set size. |
| `AVG_ChgSet` | `ChgSetSize / NR`. |
| `Age` | Settimane tra la prima revisione della classe e la data Jira della release. |
| `WeightedAge` | `Σ(i∈J)(age_at_touch_i * LOC_touched_i) / Σ(i∈J)LOC_touched_i`; zero se la classe non cambia nella release. |
| `WMC` | Valore `wmc` di CK 0.7.0. |
| `CBO` | Valore `cbo` di CK 0.7.0. |
| `RFC` | Valore `rfc` di CK 0.7.0. |
| `LCOM` | `lcomNormalized` di CK 0.7.0, limitato a `[0,1]`. |
| `ChangeEntropy` | Media su `J` dell'entropia normalizzata delle LOC toccate fra tutti i file del commit. |
| `Ownership` | Quota cumulativa di commit della classe attribuita all'autore principale. |
| `NSmells` | Numero di violazioni PMD `design` + `bestpractices` nello snapshot. |
| `Buggy` | `Yes`/`No` secondo Jira + Git + SZZ + finestra `[IV,FV)`. |

Valori medi, age, LCOM, entropia, ownership e weighted age sono esportati con punto decimale e sei cifre decimali. I conteggi restano interi: non viene riprodotta la notazione scientifica anomala presente nel CSV di esempio.

## Struttura per dominio

Il package base e' `it.uniroma2.isw2.openjpa`:

- `app`: entrypoint `Main` e orchestrazione della pipeline;
- `config`: caricamento e validazione della configurazione;
- `jira`: acquisizione di release e ticket Jira;
- `git`: `GitClient` espone una piccola facciata per il repository; `GitHistory`
  contiene parsing e metriche della storia, mentre `BasicSzz` isola l'algoritmo SZZ;
- `release`: normalizzazione, ordinamento e selezione delle release;
- `labeling`: Proportion Total e costruzione del target `Buggy`;
- `metrics`: metriche statiche e di processo;
- `ml`: caricamento del dataset, preprocessing, classificatori e valutazione della Milestone 2;
- `whatif`: costruzione di B+/B/C, riuso del modello selezionato e analisi della Milestone 3;
- `refactoring`: selezione classi, generazione C_1-C_4, compilazione, test e confronto della Milestone 4;
- `smell`: conteggio delle violazioni PMD;
- `export`: schema ed esportazione CSV;
- `model`: record immutabili, ciascuno nel proprio file.

Non esiste un package `util` generico: le funzioni restano nel dominio che le usa,
evitando una raccolta eterogenea di helper senza una responsabilita' precisa.

Il confronto puntuale con i due progetti di riferimento e le limitazioni residue è in [docs/REFERENCE_REVIEW.md](docs/REFERENCE_REVIEW.md).

## Limiti dichiarati

- La pulizia della storia non usa soglie sulla dimensione: i grandi commit funzionali restano. Sono esclusi automaticamente i commit il cui metadato `git-svn-id` punta a `/tags/`, le differenze esclusivamente di spazi finali/EOL/righe vuote e gli hash esplicitamente configurati dopo verifica manuale. Non viene ignorato il whitespace interno alle righe, perché potrebbe cambiare stringhe Java. La configurazione predefinita documenta tre commit OpenJPA puramente meccanici (licenze e formattazione).

- Il linkage richiede la chiave Jira nel messaggio Git; fix senza chiave non vengono inventati con euristiche su autore/file.
- Basic SZZ usa il primo parent dei merge. Refactoring e rename avvenuti prima del fix possono ridurre il recall.
- CK 0.7.0 usa Eclipse JDT e il binding recovery: dipendenze non disponibili nello snapshot possono ridurre la precisione di CBO/RFC, ma gli errori o risultati mancanti non vengono convertiti silenziosamente in zeri.
- CK non produce record per le dichiarazioni `@interface`, che sono escluse esplicitamente dalla popolazione class-level.
- Un errore di elaborazione PMD interrompe la run invece di essere confuso con `NSmells=0`.
- PMD 7.7 viene eseguito con un solo worker. Il ruleset mantiene tutte le regole `design` e `bestpractices`, ma sostituisce `UseEnumCollections` con una variante equivalente che gestisce in sicurezza i costruttori raw o non completamente risolti presenti nei vecchi snapshot OpenJPA.
- Il fallback su `origin/master` replica la strategia di Meola ma puo' includere classi non appartenenti a una release sviluppata su un ramo parallelo; per questo viene usato soltanto quando manca il tag.
- Jira e il repository locale possono cambiare; per riproducibilita' vanno registrati data di esecuzione, hash degli snapshot e configurazione usata.
