# AGENTS.md — PowerLib

Convenzioni di casa per il repo **`miscellaneous/powerlib`**. Il codice nuovo deve
sembrare scritto dallo stesso autore del resto del repo.

## Cos'è

PowerLib è la **libreria di utility standard Novaverse** (Bukkit/Bungee/Velocity):
item builder, hook, config helper, chat/Adventure, reflection, integrazioni
(Nexo, ItemsAdder). Si **shada e si riloca** nei plugin consumatori sotto
`it.novaverse.<subgroup>.<plugin>.libs.powerlib`. È consumata cross-subgroup da
decine di plugin: l'API pubblica deve restare stabile.

## Coordinate

- **groupId**: `it.mycraft` · **package base**: `it.mycraft.powerlib.*`
  (deviazione storica dal pattern `it.novaverse.*`; vedi `build-outliers.md`).
- **Moduli**: `common`, `bukkit`, `bukkit-plugin`, `bungee`, `bungee-plugin`,
  `velocity`, `velocity-plugin`, `all`.
- **Deploy**: `distributionManagement` → `repo.novaverse.it/repository/maven-{releases,snapshots}/`.

## Build

- **Maven** multi-modulo; build con il wrapper `./mvnw`.
- **Java 21** (`<java.version>`), immagine CI `maven:3-amazoncorretto-21`, runner `jdk21`.
- **Lombok 1.18.30** (allineato su tutti i moduli; non usare versioni più vecchie:
  <1.18.30 rompe la compilazione su JDK 21).
- Resource filtering attivo: usare `${project.version}` nei descrittori (`plugin.yml`),
  mai versioni hardcoded.
- CI: stage `build/test/package/deploy`; il `deploy` è gated sul branch di default
  del repo (`master`).

## Regole di codice

- **Stabilità API**: i metodi pubblici (es. `ItemBuilder`, `ItemUtils`,
  `NexoUtils.getLastFurnitureError`) sono usati dai consumer. Cambi che rompono la
  firma vanno proposti come migrazione, mai silenziosi.
- **Lifecycle**: lo stato statico (`PowerLib.adventure`, `nexoListener`) va chiuso su
  disable via `PowerLib.shutdown()`; `inject()` è idempotente. Deregistrare i listener
  con `HandlerList.unregisterAll(...)`.
- **Hook esterni (Nexo/ItemsAdder)**: dietro guardia di disponibilità
  (`isPluginEnabled`) o reflection; non assumere la presenza del plugin.
- **Logging**: usare log prefissati `[PowerLib]`; non silenziare del tutto i
  fallimenti di reflection: almeno un log a debug, mai stack trace per singoli moduli
  non bloccanti.
- **Thread safety**: niente API Bukkit da thread async; attenzione allo stato statico
  condiviso (es. `ThreadLocal`) su thread pool.
- **Niente artefatti nel repo**: no `target/`, `.m2/repository`, IDE, wrapper duplicati.
- **Stringhe utente in italiano**; preferire le utility interne PowerLib a duplicati.

## Deviazioni note

Vedi `build-outliers.md` (groupId `it.mycraft`, `.m2/settings.xml` per la CI, dipendenza
`bungeecord-api` da repo.papermc.io, bump Java 21 cross-consumer, wrapper versionato).
