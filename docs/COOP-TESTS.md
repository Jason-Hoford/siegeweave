# Siegeweave Forge · build 2 engineering and test notes

[Install and play together](COOP-PLAYTEST.md) · [Project home](../README.md)

The goal was to get two players into a game reliably, retain the original animated art and let a link recover without skipping simulation ticks. This is a development-signed Android playtest. Real two-phone Wi-Fi discovery and Bluetooth pairing remain field tests.

## Changes in the fork

- **Connection choice.** Host and Join both open an Android dialog. The platform manages permission prompts, dynamic device and room lists, and keyboard input. RemoteCompose still draws the menu, lobby, game controls, diagnostics and character documents. The map and effects retain their existing libGDX renderer.
- **Bluetooth.** The host distinguishes listening from temporary visibility. The countdown follows Android’s granted duration and can be renewed. Guests see the last successful lobby host, paired phones and newly discovered devices. Explicit selection replaces sequential dialing. Cancelling closes pending sockets and stops discovery. An unanswered initial choice returns to the picker after three attempts.
- **Local Wi-Fi.** The host binds a temporary port on a private IPv4 Wi-Fi address. Android service discovery advertises the game-specific room. A typed local address bypasses discovery. Both players compare a six-digit number. An accepted ticket and source address can reconnect while the room exists. Declining a request stops that attempt. Use a trusted network because the stream is unencrypted. The debug TCP launch extras are ignored by non-debuggable APKs.
- **Reliable play.** Live connections reject replacements. A silent handshake expires after six seconds. Queue bounds constrain backlogs and the game services at most 128 frames per render pass. A reconnecting guest waits for the host snapshot and replays unacknowledged inputs in order, including empty ticks. Simulation ticks are never dropped to conceal a stall.
- **Latency.** Two consecutive high RTT samples can grow the input window one tick at a time, from three to at most six. Eight low samples allow a one-tick reduction. Promised ticks are never retracted. The game keeps the existing command format and simulation rules.
- **Frame work.** Send the selected map with the initial lobby message. Wait for it before drawing the guest preview. Transfer the previously painted terrain when the immutable map and mission number match. The old screen gives up its texture before disposal. A different map or a resumed screen can redraw normally. The render thread checks UI values before allocating a new co-op snapshot.
- **Diagnostics.** Enable **Co-op network overlay** in Settings. TX and RX count application messages and bytes, including four-byte framing. They exclude Bluetooth, IP and other lower-level overhead. Queue is a sampled high-water count. Delay is scheduled input lead. Resyncs can include deliberate reconnects. A resync alone does not prove a hash mismatch.
- **HUD.** The Flux value has a dedicated width so three-digit amounts remain legible.

## Measurements from the signed APK

**10 of 10 scheduled joins reached play.** The guest loaded 30 recovery snapshots. No state mismatch, broken lockstep or fatal exception appeared in the completed session logs. The game logged reuse of the lobby terrain in 10 runs. Reuse avoids a second paint when possible. The first paint can still cause a visible hitch.

The guest ran on an Android 36.1 emulator at 1600 × 720 landscape. A local JVM fixture built from the game's test bots, content and networking code hosted mission 4. The test tapped Wi-Fi, entered the host address and started a bot match. The host approved the test ticket automatically. Each session allowed 88 seconds after the Join action. The host dropped the link every 800 ticks. The separate host-side test used a disposable Android test client to exercise both **Decline** and **Accept player** in the UI. This setup exercises real Android code and local sockets. It does not measure a home router, multicast reachability or Bluetooth range.

| Observation | Value |
| --- | --- |
| TX / RX messages per second | 32.2 / 32.2 |
| TX / RX application bytes per second | 313.5 / 337.7 |
| Round trip, median / p95 | 35 / 85 ms across 844 samples |
| Jitter, median absolute change between consecutive RTT samples | 17 ms |
| Largest sampled outgoing queue | 5 messages |
| Cumulative input wait, median of final samples | 858.0 ms |
| Frame time, median of window p50 / p95 / p99 | 32.6 / 60.2 / 65.7 ms |
| Frames over 33 ms / over 50 ms | 12,039 / 3,469 of 24,414 |
| Longest recorded frame including startup | 396.8 ms |
| Process PSS, median first / last sample | 70.9 / 72.4 MiB across 10 paired samples |

Frame windows cover about five seconds of active game time and exclude paused and result screens. Timings use libGDX frame deltas, not display presentation timestamps. The percentiles are medians of window percentiles. Input waits count stalled frames on a linked, unpaused game. The last logged tick may precede shutdown. Short memory samples cannot rule out leaks. Hardware, concurrent builds and sustained emulator load affect these numbers.

| Run | Last sampled tick | Snapshots | Ping median / p95 ms | Wait ms | Frames over 50 ms |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 | 2616 | 3 | 35 / 87 | 778 | 402 |
| 2 | 2621 | 3 | 35 / 79 | 620 | 381 |
| 3 | 2604 | 3 | 34 / 86 | 1005 | 341 |
| 4 | 2580 | 3 | 36 / 113 | 1704 | 328 |
| 5 | 2576 | 3 | 36 / 87 | 1462 | 274 |
| 6 | 2581 | 3 | 36 / 83 | 1145 | 311 |
| 7 | 2462 | 3 | 33 / 79 | 650 | 384 |
| 8 | 2434 | 3 | 36 / 79 | 900 | 355 |
| 9 | 2452 | 3 | 36 / 85 | 816 | 331 |
| 10 | 2592 | 3 | 34 / 96 | 740 | 362 |

## Other checks and limits

An earlier signed candidate completed ten 125-second runs with 38 recovery snapshots. A prolonged rerun subsequently slowed to around 10–11 FPS and lost the virtual Wi-Fi interface. Some UI attempts ended before address entry. One local test host also timed out waiting for a complete header. We retained these as failed setup attempts, fixed the fixture to continue accepting requests, and restarted the emulator for the separate measurements above. Performance on a particular phone is still an open question.

### Physical phone baseline

The earlier Forge build ran a six-minute solo observation on an Android 15 phone at 2× speed on mission 7. It reached the results screen before the recording ended. Idle frames made it unsuitable for a gameplay-wide FPS claim. The physical phone was not upgraded to this APK. The quantitative build 2 results above come from Android emulation.

## Build and reproduce

The build uses the repo Gradle wrapper, Android SDK and Android Studio JDK. The tested code commit is `1d8401f`. From this project directory on Windows, run

```powershell
.\gradlew.bat spotlessApply :app:assembleDebug :app:assembleForge check
```

The Android and JVM suites reported 55 passing tests, including 22 in the networking module. No failures or skips appeared in those XML reports. Automated coverage includes silent handshake timeout, duplicate sockets, room rejection and reconnect, peer version mismatch, two successive drops before an input is acknowledged, changing latency windows and deterministic state agreement.

For independent confirmation, use the [two-phone checklist](COOP-PLAYTEST.md) and the same build on both devices. Compare the network overlay during a busy wave, switch host roles, deny visibility once and retry. A full physical-device comparison requires that additional test.

| Artifact | Identity |
| --- | --- |
| File | `Siegeweave-Forge.apk` |
| Android app ID | `io.github.hoford.siegeweave.forge` |
| Version | `0.0.1-forge.2`, code 2 |
| Size | 4,936,956 bytes |
| SHA-256 | `d5faa7abc895e93852c5bdd44cff289051f72a598591b4c612830c3ce55721e9` |

The APK signature was verified against the prior playtest signer. An emulator install over the preceding playtest succeeded. Keep the original game installed separately. A different developer signing key will not update this APK in place.
