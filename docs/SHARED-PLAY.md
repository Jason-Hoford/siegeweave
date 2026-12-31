# Forge 5.4 shared play

## Two pilots on one device

Choose **2 ON DEVICE** on the title screen. Pick a mission and difficulty, then start. The camera fits the whole map and stays fixed. Both pilots share Flux, reserves and a core. Each has a ship and a separate 90-second power charge. The rival uses the same two-player settings as network co-op.

Pair two gamepads before starting, or use touch for P1 and a single gamepad for P2. Android determines the order of detected controllers. The cyan ring with one tick marks P1. The gold ring with two ticks marks P2. Move each stick briefly to see which ship is yours.

![Shared map with separate pilot controls](forge/shared-54.png)

P1 uses the regular [controller layout](GAMEPAD.md). P2 has a separate selection strip under the score. The table uses default mappings.

| P2 action | Xbox / PlayStation |
|---|---|
| Fly | Left stick or D-pad |
| Choose structure | LB and RB / L1 and R1 |
| Build or upgrade under ship | RT or LT / R2 or L2 |
| Choose an army share and launch | X / Square, cycle with bumpers, then confirm |
| Choose production over a factory | Y / Triangle, cycle with bumpers, then confirm |
| Switch a nearby relay | Y / Triangle |
| Choose and activate a power | Click L3, flick the right stick left or right, click R3 |
| Confirm or cancel | A or B / Cross or Circle |
| Pause both pilots | Menu / Options |

## Watch from a big screen

1. Install the same build on the host and each viewing device. Connect them to the same trusted private Wi-Fi.
2. Start a match. On the solo or shared device, or on the co-op host, choose **Pause → Allow Wi-Fi Spectators**. The pause screen shows the room address and connected viewer count. Resume when ready.
3. On the viewing device choose **Join Game → Watch live / Spectator**. Pick the advertised room. If discovery fails, enter the host's address and port with the address keypad.
4. Use Android Back, L3, the mapped Back button or tap the score strip to leave. The host can choose **Pause → Stop Sharing** at any time.

![Full-map spectator view](forge/spectator-54.png)

Sharing is off by default and ends when the host leaves the match. Anyone with a compatible build on the same private subnet can watch while sharing is enabled. There is no encryption or individual approval. Use a trusted network. A viewer has no pilot, orders, pause control or camera controls. The display shows the whole battlefield with the match clock, both core health values and the outcome. Joining a new match requires a fresh connection.

## Host load and limits

The host takes a compressed simulation snapshot when someone joins. After that it encodes the orders already executed each tick once and queues the same bytes for each viewer. Each writer has its own bounded queue of 120 ticks. An overloaded viewer disconnects instead of stalling a player.

The three-viewer loopback test joined mission 16 after 300 ticks and sent four movement commands every tick for 900 ticks. All three viewers ended with the host's state hash. A fourth connection was refused. At 30 ticks per second the combined stream was 2,430 bytes/s (19.4 kbit/s) before TCP and Wi-Fi overhead. With 90 small TCP writes per second, allowing 40–60 bytes of TCP/IP headers per write gives about 48–63 kbit/s before acknowledgments and Wi-Fi framing. Initial snapshots, additional orders and accelerated games change those numbers. The development machine took about 9 microseconds per tick to encode and enqueue three copies. That timing excludes network I/O and initial snapshots. Phone CPU, battery use and physical Wi-Fi performance remain unmeasured.

Run the network check with `./gradlew :net:test --tests '*SpectatorTest'`. The Android integration check used two emulators on a shared virtual Wi-Fi network, with simulated gamepads on the host.
