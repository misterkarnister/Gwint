# Gwint

Java implementation of the Witcher 3 minigame (simplified, power-only rules).
You build a deck, pick a leader, get 10 cards and exchange up to 2 of them,
then play cards turn by turn until one player wins two rounds.

## Current rules

- Choose one of four factions: Northern Kingdoms, Scoia'tael, Monsters or Nilfgaard.
- Deck: at least **22 non-special cards**, at most **10 special cards**. Neutral
  cards may be added to any faction. Per-card copy limits come from `karty.json`.
- Pick a leader. The leader is recorded but has no effect in this version.
- Draw 10 cards, exchange at most 2 with the remaining deck.
- On your turn: play a card or pass. A round ends when both players have passed.
  The higher total power wins the round; a tie awards no round win.
- Remaining cards carry over to the next round. First to two round wins takes
  the match; if nobody reaches two wins after three rounds, the player with
  more round wins wins, or the match is a draw.

Card abilities, weather and special-card effects are implemented by the rules
engine. Leader abilities are recorded but remain inert.

## Build and run

Requires JDK 27 (the NetBeans project is configured with source/target 27)
and Gson (bundled in `Gwint/lib`).

From the project directory:

```
cd Gwint
ant jar
java -jar dist/Gwint.jar
```

Or let NetBeans open `Gwint/` and use Run / Clean and Build. If `ant` is not on
`PATH`, use the Ant bundled with NetBeans.

Optional arguments:

```
java -jar dist/Gwint.jar --seed 42                  # reproducible random AI
java -jar dist/Gwint.jar --preview                  # open the Swing card preview at the end
java -jar dist/Gwint.jar --gui                      # play on the Swing board
java -jar dist/Gwint.jar --cli                      # play in the console (default)
java -jar dist/Gwint.jar --profile Tester           # use or create a named profile
java -jar dist/Gwint.jar --profiles-dir ./profiles  # choose profile storage
java -jar dist/Gwint.jar --help                     # show all options
```

## Console commands

Deck building:

- `list [units|specials]` — show available card ids
- `add <id> [amount]` / `remove <id> [amount]`
- `show` — show the current deck
- `auto` — generate a random legal deck
- `done` — finish (only works when the deck is legal)

During a round:

- `play <number>` — play a card from your hand
- `pass` — end your participation in this round
- `leader` — mark the leader ability as used (once per match)
- `help`

## Tests

```
cd Gwint
ant test
```

JUnit 4 and Hamcrest jars are in `Gwint/lib`.

## Layout

- `src/gwint/Karta.java` — card definition loaded from `assets/data/karty.json`
- `src/gwint/CardCatalog.java`, `LeaderCatalog.java` — data loading and validation
- `src/gwint/DeckList.java`, `CardInstance.java`, `Player.java`, `Leader.java` — model
- `src/gwint/Match.java`, `GameRules.java`, `Actions.java` — game engine
- `src/gwint/PlayerController.java`, `ConsoleHumanController.java`,
  `RandomAiController.java` — controllers
- `src/gwint/Gwint.java` — CLI/Swing entry point
- `src/gwint/GraphicView.java` — Swing card preview
- `assets/data/leaders.json` — leader definitions
- `test/gwint/` — JUnit tests
