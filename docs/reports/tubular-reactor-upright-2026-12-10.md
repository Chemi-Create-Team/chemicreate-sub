# Tubular reactor upright only (0.44.1)

Request: the tubular reactor (PFR) may only stand upright.

- `ExchangerStructure.Kind` gains `vertical`; REACTOR is vertical. Its run goes up (`along(be)` = UP), forms only from stacked casings
  (2 to 12 high, controller at the bottom); a lying row never forms. The casings' horizontal facing now only turns the shell-side nozzles:
  `shellSide(be)` = the controller's facing for the reactor, the top for the exchangers. Tube side: bottom face in, top face out (or reversed).
- `cell()` returns the block itself for an upright run (1 across), so no `getClockWise()` on UP; structure search, invalidation, `affects()`,
  `shape()` (keeps the horizontal facing) and `form()` (tries UP then DOWN, controller keeps the placed facing, axis Y) follow.
- Placement: the reactor casing faces the player who places it, so the thermowell and shell nozzles point at them.
- Blockstates: x 90 plus y by facing (end faces bottom/top, thermowell to the facing side).
- Ponder: structure rebuilt as a 6-high column with feed into the bottom, product out of the top, shell pumps on the north face; steps 0-3 texts updated (en/ja/zh, ponder_lessons.json).
- Tests: `TubularReactorGameTests` builds columns (`Direction.UP`) and checks that a lying row does not form; `ThermalControlGameTests.exchanger/tube/shell` handle upright runs. All 680 required gametests pass. In-game screenshot checked.
