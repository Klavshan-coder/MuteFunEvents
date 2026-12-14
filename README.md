# MuteFunEvents

Automatic server events with schematic builds, animations and loot chests for Paper 1.21.11+.

## Events

**Scheduled:** Meteor Shower, Volcano, Geyser, Killer Beacon, Cursed Graveyard, Nether Massacre, Death Chest
**Placeable:** Airdrop, Undead Altar, Money Beacon, Mystic Chest
**Triggered:** End Rewards (after the dragon dies)

## Features

- Player voting for the next event
- 5 loot rarities with an in-game loot editor
- GPS and teleport to active events
- Smart spawn search, terrain rollback and crash recovery
- WorldGuard regions, per-player colors via MuteThemes
- One config per event, safe reload

## Commands

`/event list | gps | tp | vote` (`mutefunevents.use`)
`/event start | stop | forcevote | give | loot | souls | reload` (`mutefunevents.admin`)

## Dependencies

Required: Paper 1.21.11+, Java 21
Optional: WorldEdit/FAWE, WorldGuard, Vault, PlaceholderAPI, MuteThemes

## Build

```bash
mvn package
```

---

Made by **MuteStudio** · [mutestudio.xyz](https://mutestudio.xyz) · [t.me/mutestudio](https://t.me/mutestudio)
