# ElementalSMPAddon

Add-on for ElementalStones 3.x (Paper 1.21+). Does NOT modify the ElementalStones jar.

## Commands (OP / elementaladdon.admin)
- /spin [player] [element]        slot-machine spin on that player's screen, lands on the element and gives it
- /randomelement <player|all> [force]   instant random element, no animation (skips players who have one)
- /elementlevel <player> [1-5]    view or set level
- /elementreset <player>          remove a player's element

## Rules it enforces
- One element per player, kept through death
- Level 1 to 5, each player kill = +1 level, each level unlocks the next ability
- Death resets the level to 1
- Quests no longer matter (see replace-quests/quests.yml)

## Build
Push this folder to a GitHub repo. Actions builds the jar (Actions tab > latest run > Artifacts).
Or locally with JDK 21 + Gradle: `gradle build` -> build/libs/ElementalSMPAddon.jar
