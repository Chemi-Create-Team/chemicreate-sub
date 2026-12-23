# Narrow pump drive (2026-12-23)

- `narrow/NarrowDrive.java` assigns each occupied pump quadrant to the adjacent parallel Create shaft. Each shaft's real signed RPM is read independently; the block exposes no kinetic through-connection. A singleton or diagonal pair can use either side with just one shaft. Other masks use their respective columns. The old block-state AXIS and saved lane fields are retained.
- `narrow/NarrowFlow.java` uses the assigned signed RPM for output direction, pump-to-pump connections and the existing four-tick transfer budget: round(abs(RPM)/2), clamped to 1–250 mB when rotating. `NarrowBE.java` shows the lane RPM with goggles and retains the existing placement, group, wrench, pickup, and tank data.
- `narrow/NarrowBeltRenderer.java` renders 6 px wide closed belt paths, Create belt-scroll texture (the Create 504-tick/RPM scroll scale) and scaled Create pulleys using the shaft's Create rotation angle. `NarrowRenderer.java` extends the render bounds to include the neighbouring shaft. Diagonal split belts occupy separate positions along the shaft.
- `ponder/NarrowPonderScenes.java` demonstrates singleton, one-sided, independent two-shaft and diagonal drives. The captions are translated in English, Japanese and Chinese. Player connection instructions and the complete arrangement table are in [narrow-pump-drive.md](../narrow-pump-drive.md).
- `narrow/NarrowGameTests.java` covers all 16 occupancy masks, four shaft-presence combinations, three axes, signed independent speeds, actual motor-powered pumping, direction, fluid conservation and the prior lane interactions.

## Verification

The requested run used a temporary `gameDirectory = file("build/qa644run")` under `gameTestServer`.

`bash build/qa037/run.sh thin644 runGameTestServer -Dkombinat.gameTestClasses=NarrowGameTests,CreativeCatalogGameTests`

14 required GameTests passed. Log: `build/qa037/thin644.log`.

An additional development client run used the narrow pump Ponder (temporary game directory `build/qa644client`). The first client pass exposed a stale vertex buffer after rendering the pulley; this was corrected by requesting the belt buffer after the pulley. The second pass rendered the diagonal split belts without the render exception, and displayed the English connection caption. The client was stopped manually after visual inspection. Client log: `build/qa037/thin644client.log`.

## Limits

The drive reads Create kinetic speed including stopped shafts; it does not contribute a separate stress cost to the shaft network. Visual inspection was of a horizontal Ponder example, so all axes and all masks were verified for drive logic but not individually inspected in the client. No performance benchmark or live client survival playthrough was performed.

Implementation fbeece5a, 0.64.4. Verified 4, 3, diagonal and singleton arrangements in world (run/belt644.png). Release build passed after removing temporary capture code. See build/qa037/belt644b.log and release644.log.
