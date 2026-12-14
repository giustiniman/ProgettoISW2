# Revisione dei materiali di riferimento

## Criteri delle slide e CSV di esempio

Le slide della Milestone 1 richiedono un record per classe e release, circa 20 feature, `NSmells` e target bugginess. Il workflow suggerito conserva il primo terzo delle release, estrae le classi Java, calcola le feature e applica Proportion Total con il collegamento Jira/Git.

Il CSV di esempio fornisce i nomi delle metriche di processo fino a `WeightedAge`, ma contiene anche file non Java e una colonna `Method Name`. Molti valori interi sono rappresentati come numeri dell'ordine di milioni (`1.60E+07` per quantità che appaiono incompatibili con il dominio). È stato quindi usato come riferimento di schema, non come riferimento numerico né come autorizzazione a produrre righe non Java o method-level.

Il codice Jira fornito dal docente è un esempio minimo. Non filtra `released`, non filtra il naming semantico e indicizza le release con una mappa avente la data come chiave, perdendo una release quando due versioni condividono la stessa data. Il nuovo progetto conserva record distinti e applica i vincoli aggiunti dall'utente.

## Progetto Meola

### Architettura osservata

Il progetto è ampio (54 classi Java, più milestone e machine learning) e separa acquisizione Jira, wrapper JGit, metriche, bugginess, CSV e modelli. La configurazione sceglie tra BookKeeper e OpenJPA tramite una costante sorgente.

### Aspetti utili

- Filtra release rilasciate con data e nome `X.Y.Z`.
- Interroga Jira con la query corretta per bug `Fixed` in stato `Closed`/`Resolved`.
- Usa JavaParser e PMD programmaticamente.
- Esclude diversi percorsi di test/build durante la scansione.
- Tiene separate acquisizione, metriche e labeling.

### Difetti e limitazioni da non copiare

1. **Livello errato**: produce record per metodo, mentre la Milestone 1 richiede classi.
2. **Snapshot errato per OpenJPA**: sceglie l'ultimo commit precedente alla data partendo da `origin/master`. Le patch release provenienti da branch paralleli possono ricevere classi mai rilasciate.
3. **Repository chiuso troppo presto**: `DatasetApp` chiude JGit prima di `BugLinker` e `BugLabeler`, che continuano a usarlo.
4. **Errori nascosti**: il `catch` finale stampa solo un messaggio generico; diverse funzioni convertono problemi di parsing in righe mancanti o zeri.
5. **Metriche incomplete**: mancano gran parte delle feature richieste, compresi max/avg, age, weighted age e le metriche strutturali class-level concordate.
6. **Storia dei metodi fragile**: applica le posizioni dei metodi nello snapshot corrente ai diff di revisioni storiche; le linee si spostano e i valori possono diventare zero o essere attribuiti al metodo sbagliato.
7. **Affected version sottoutilizzate**: quando Jira contiene AV, vengono etichettate solo le versioni elencate, non l'intervallo `[earliest AV,FV)`.
8. **Proportion Total**: registra prima tutti i ticket con AV e usa la loro media globale per stimare i ticket senza IV; è l'approccio richiesto per questo progetto.
9. **Prima AV non garantita**: usa il primo elemento dell'array Jira invece della release cronologicamente più antica.
10. **Cold start non conforme alle slide**: usa la media di quattro progetti, non la mediana dei 75 progetti citata nelle slide, e la calcola tramite ulteriori richieste online durante la run.
11. **Linkage euristico rischioso**: aggiunge commit senza chiave Jira quando autore e file coincidono, aumentando possibili falsi positivi.
12. **Bug di normalizzazione path**: un ramo usa sempre `PROJECT1_SUBSTRING`, anche quando il progetto selezionato è OpenJPA.
13. **CSV non portabile**: separatore `;`, path assoluti locali e nomi metodo rendono il risultato diverso dall'esempio class-level.

## Progetto Jin

### Architettura osservata

Il progetto divide l'esecuzione in acquisizione CSV, labeling/checkpoint e costruzione finale del dataset. Usa comandi Git esterni, record/model semplici, JavaParser per alcune metriche e PMD CLI tramite un worktree.

### Aspetti utili

- Preferisce gli snapshot da tag ufficiale; su richiesta, usa il fallback temporale di Meola soltanto quando il tag manca.
- Costruisce l'inventario con `git ls-tree` sul commit dello snapshot.
- Etichetta l'intervallo corretto `[IV,FV)` e usa la earliest affected version valida.
- Segue i rename con `git log --follow` per le metriche di file.
- Separa labeling e calcolo feature con checkpoint ispezionabili.
- Calcola i change-set size sull'intero commit, non sul solo file.

### Difetti e limitazioni da non copiare

1. **Progetto hardcoded**: classi, file, regex ticket, package base e tag sono specifici di SYNCOPE.
2. **Release non filtrate**: `GetReleaseInfo` verifica soltanto `releaseDate`; non richiede `released=true` né `X.Y.Z`.
3. **Collisione sulle date**: usa mappe indicizzate da `LocalDateTime`, quindi versioni con la stessa data si sovrascrivono.
4. **Selezione arbitraria**: usa le prime 25 release invece del primo terzo richiesto dalle slide.
5. **Proportion Total**: calcola una media globale su tutti i ticket con IV nota prima di stimare gli altri; questa scelta è stata adottata esplicitamente.
6. **FV dalla data sbagliata**: FV viene ricostruita dalla `resolutionDate` invece che dalla prima release successiva al fix commit.
7. **Non è SZZ completo**: `BuggyClassExtractor` verifica soltanto che il diff del fix contenga righe rimosse; non esegue `git blame` e non produce BIC.
8. **Scansione Git più ampia del commento**: `git log --all` rende superflui gli hash dei tag aggiunti alla command line e include tutti i ref disponibili.
9. **Feature incomplete**: mancano `LOC`, `NR`, tutte le medie, `WeightedAge`, `RFC`, `LCOM`, `ChangeEntropy` e `Ownership`; `NOM`, `NS`, `ND` non sostituiscono le feature concordate.
10. **CBO approssimato**: `FanOut` conta solo import che iniziano con il package Syncope, non il coupling della classe.
11. **Incoerenza temporale**: `NAuth` e `NFix` sono cumulativi, mentre altre metriche usano la finestra tra release.
12. **Churn massimo**: inizializzato a zero, restituisce zero anche se tutte le revisioni hanno churn negativo.
13. **Age non corrispondente alla formula dichiarata nelle slide** e nessuna weighted age.
14. **PMD solo Windows**: costruisce sempre un comando tramite `cmd.exe` e richiede un eseguibile PMD esterno.
15. **Silenzio sugli errori strutturali**: un errore JavaParser restituisce tre zeri indistinguibili da valori reali.

## Decisioni del nuovo progetto

| Tema | Decisione |
| --- | --- |
| Snapshot | Priorita': tag `X.Y.Z`, `openjpa-parent-X.Y.Z`, `X.Y.Z-incubating`, infine ultimo commit di `origin/master` entro la data Jira. |
| Popolazione release | Jira `released`, data ISO, regex `^\\d+\\.\\d+\\.\\d+$`, snapshot risolvibile. |
| Porzione | Primo `ceil(N/3)` delle release Jira con snapshot. |
| Entità | Classe/interfaccia/enum Java di produzione, non metodi né annotation type. |
| Storia | Change metrics nell'intervallo topology-aware della release; Age e Ownership storiche. |
| Jira/Git | Chiave ticket esatta nel messaggio; niente linkage euristico. |
| SZZ | Diff del fix, intervalli rimossi sul parent e `git blame`; primo parent per i merge. |
| IV/FV | Earliest AV coerente; FV uguale alla prima release non precedente al primo fix commit collegato, ignorando `fixVersions` e `resolutionDate` per questa scelta. |
| Proportion | Media Total su tutti i ticket con IV nota; nessun cold start. |
| Leakage | Codice e feature sono limitati allo snapshot e all'intervallo della release; SZZ e Proportion Total usano invece la conoscenza successiva necessaria a costruire a posteriori il target storico, senza inserirla tra i predittori. |
| Smell | PMD incorporato come dipendenza Maven, portabile tra sistemi operativi. |
| CSV | Virgola, escaping RFC 4180 di base, interi reali e decimali con locale ROOT. |

## Limitazioni residue

Basic SZZ non è refactoring-aware, usa il primo parent dei merge e può perdere bug fix senza righe rimosse. Il mapping class path non ricostruisce una catena completa di rename precedente al fix. CK 0.7.0 usa binding recovery sugli snapshot storici e non restituisce record per le dichiarazioni `@interface`, che vengono escluse esplicitamente. Questi limiti sono dichiarati e gli errori di CK/PMD interrompono la run invece di diventare zeri indistinguibili da valori reali.
