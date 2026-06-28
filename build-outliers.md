# build-outliers.md — PowerLib

Deviazioni note dal template di build canonico Novaverse, con motivazione.
Tenere allineato quando si tocca `pom.xml` / CI.

## 1. groupId e package `it.mycraft` (non `it.novaverse`)

- **Stato**: `groupId=it.mycraft`, package base `it.mycraft.powerlib.*`, artifact
  `it.mycraft:powerlib-{common,bukkit,bungee,velocity}`.
- **Template canonico**: `it.novaverse.<subgroup>` + package `it.novaverse.<subgroup>.<repo>`.
- **Perché outlier**: PowerLib è una libreria storica con coordinate `it.mycraft`
  consumata cross-subgroup da decine di plugin (companies, creditcards, police, ...).
  Rinominare groupId/package è un breaking change per tutti i consumer (dipendenza Maven +
  shade/relocation `...libs.powerlib`) e va trattato come migrazione pianificata, non come
  modifica isolata. Il `distributionManagement` punta al Nexus Novaverse ma le coordinate
  restano `it.mycraft` per compatibilità: split intenzionale.

## 2. `.m2/settings.xml` versionato

- **Stato**: `.m2/settings.xml` è committato e la CI lo usa via `-s .m2/settings.xml`.
- **Perché outlier**: non contiene segreti — usa placeholder `${env.Nexus_REPO_USER}` /
  `${env.Nexus_REPO_PASS}` risolti a runtime dalle variabili CI. È il meccanismo con cui
  la pipeline inietta le credenziali Nexus. Rimuoverlo senza configurare un settings.xml
  iniettato dal runner romperebbe il deploy. Da migrare quando la CI fornirà il file via
  variabile di tipo File (serverId allineato a `nexus` come da template).

## 3. Dipendenza `bungeecord-api` da release su repo.papermc.io

- **Stato**: `net.md-5:bungeecord-api:1.20-R0.2` (release) risolto da
  `https://repo.papermc.io/repository/maven-public/`.
- **Perché**: lo snapshot precedente `1.20-R0.2-SNAPSHOT` era servito da
  `oss.sonatype.org` (decommissionato) ed è stato purgato, rompendo la pipeline. La release
  con lo stesso numero di versione è disponibile su repo.papermc.io: fix minimale e stabile.

## 4. Bump a Java 21 / spigot-api 1.21.1 con `api-version: '1.19'`

- **Stato**: i moduli compilano a Java 21 e usano spigot-api 1.21.1; `plugin.yml` dichiara
  `api-version: '1.19'`.
- **Impatto da valutare**: PowerLib è consumata anche da subgroup ancora su Java 17
  (spaceorbital, hub). Il bump a bytecode Java 21 può rompere i consumer non ancora migrati.
  Da verificare/segnalare come ottimizzazione pesante cross-plugin prima del merge in master;
  valutare se mantenere bytecode compatibile con i consumer correnti.

## 5. Wrapper Maven committato (`mvnw.cmd`, `.mvn/wrapper`)

- **Stato**: mantenuto il solo wrapper valido `.mvn/wrapper/maven-wrapper.properties` +
  `mvnw.cmd`. Rimosse le directory annidate corrotte `.mvn/.mvn/.mvn/...`.
- **Nota**: il template Novaverse preferisce non versionare il wrapper, ma qui è utile per
  build locali riproducibili (la CI usa l'immagine `maven:3-amazoncorretto-21`).
