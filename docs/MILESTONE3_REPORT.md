# Milestone 3 - Analisi what-if degli smell

Data della prova: 15 novembre 2026, fuso Europe/Rome.

## Obiettivo e protocollo

L'obiettivo e' stimare quante classi buggy avrebbero potuto essere evitate se gli
smell osservati fossero stati rimossi. La prova usa gli artefatti gia' prodotti:

- A: `output/milestone1/openjpa_milestone1.csv`, 11.657 istanze class-release;
- confronto M2: `output/milestone2/classifier_comparison.csv`;
- `BClassifier`: l'unica configurazione marcata `Selected=Yes` dalla Milestone 2.

I dataset derivati sono:

| Dataset | Costruzione | Istanze |
| --- | --- | ---: |
| A | Dataset originale | 11.657 |
| B+ | Righe di A con `NSmells > 0` | 7.806 |
| B | Copia di B+ con `NSmells = 0` e target sconosciuto | 7.806 |
| C | Righe di A con `NSmells = 0` | 3.851 |

Il modello e' riaddestrato su tutto A. Standardizzazione e, se richiesta dalla
configurazione scelta, feature selection vengono apprese su A una sola volta e
poi applicate senza rifit ad A, B+, B e C. Il resampling bilancia esclusivamente
il training. Questa separazione evita che i dataset controfattuali influenzino il
modello con cui vengono valutati.

## Modello selezionato dalla Milestone 2

Il file di confronto indica `RandomForest` con pipeline `Balancing`:

| Precision | Recall | F1 | AUC | Kappa | NPofB20 | Score di selezione |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0,654860 | 0,735128 | 0,692662 | 0,944254 | 0,641988 | 0,619551 | 0,735264 |

Il training finale usa 11.657 istanze prima del bilanciamento e 20.194 dopo il
bilanciamento. La pipeline usa tutte le 23 feature disponibili: i tre
identificatori e il target non sono contati come feature.

## Risultati Actual/Estimated

| Dataset | Actual Buggy | Estimated Buggy |
| --- | ---: | ---: |
| A | 1.679 | 1.894 |
| B+ | 1.542 | 1.738 |
| B | non disponibile | 1.738 |
| C | 137 | 156 |

Applicando la formula controfattuale alle predizioni del modello:

- `PreventedTotal = EstimatedBuggy(B+) - EstimatedBuggy(B)`;
- `PreventedProportion = PreventedTotal / ActualBuggy(A)`;
- `PreventedAmongSmellyBuggy = PreventedTotal / ActualBuggy(B+)`.

Con l'ultima esecuzione, B+ e B hanno entrambe 1.738 istanze buggy stimate.
Di conseguenza `PreventedTotal = 0`: il modello non modifica alcuna predizione
quando `NSmells` viene posto a zero.

## Controllo controfattuale appaiato

B+ e B contengono le stesse righe nello stesso ordine. Questo permette anche di
confrontare la predizione della singola istanza prima e dopo aver posto
`NSmells=0`:

- nessuna predizione passa da `Yes` in B+ a `No` in B;
- nessuna predizione passa da `No` in B+ a `Yes` in B;
- la riduzione netta stimata e' `1.738 - 1.738 = 0`.

Questi numeri usano predizioni appaiate sulle stesse istanze e differiscono
soltanto per il valore di `NSmells`.

## Interpretazione corretta e limiti

- La prova e' un'analisi what-if del classificatore, non una dimostrazione
  causale che eliminare gli smell impedisca realmente i difetti.
- In B cambia soltanto `NSmells`. Le altre metriche, anche se correlate agli
  smell, restano fisse: e' un intervento controllato ma semplificato.
- Il target reale di B non esiste, perche' B descrive uno scenario mai osservato;
  per questo nel CSV viene lasciato mancante e si riporta soltanto `Estimated`.
- Le predizioni su A, B+ e C sono ottenute dal modello finale addestrato su A e
  servono alla tabella what-if. Non sono una misura indipendente di accuratezza:
  per valutare la generalizzazione restano valide le metriche di cross-validation
  della Milestone 2.
- Il modello bilanciato sovrastima i buggy in A e B+. Tale comportamento rende
  indispensabile presentare sia la formula ufficiale sia il controllo appaiato,
  senza confondere le due quantità.
- Il risultato riguarda istanze class-release, non necessariamente 218 classi
  Java uniche: la stessa classe puo' comparire in release differenti.

## Artefatti riproducibili

- `output/milestone3/what_if_table.csv`;
- `output/milestone3/prevention_summary.csv`;
- `output/milestone3/model_used.csv`;
- `output/milestone3/datasets/dataset_B_plus.csv`;
- `output/milestone3/datasets/dataset_B.csv`;
- `output/milestone3/datasets/dataset_C.csv`.

L'entrypoint e' `it.uniroma2.isw2.openjpa.whatif.Milestone3Main`. Il seed e gli
altri parametri sono letti dallo stesso `config.properties` della Milestone 2.
Due esecuzioni consecutive hanno prodotto tutti e sei gli artefatti con SHA-256
identico. Un controllo indipendente ha inoltre verificato che B+ e C partizionino
A, che B mantenga chiavi, ordine e feature di B+ e che in B cambino soltanto
`NSmells` e il target, correttamente lasciato sconosciuto.
