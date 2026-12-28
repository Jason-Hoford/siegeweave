# Siegeweave Forge 5.2 · Wi-Fi playtest

**[Download the APK for every phone](https://github.com/Jason-Hoford/siegeweave/releases/download/forge-v0.0.1-5.2/Siegeweave-Forge-5.2.apk)** · [Release and checksum](https://github.com/Jason-Hoford/siegeweave/releases/tag/forge-v0.0.1-5.2)

## First game

1. Use Android 8 or newer and update Forge in place on all devices. Everyone must use 5.2.
2. On one phone tap **Host Game**. Choose **Wi-Fi / 2 players** for one guest or **Wi-Fi / 3 players** for two guests. A room waits for the selected number of pilots.
3. Each guest selects **Join Game → Wi-Fi / Find a room** on the same private network. The host displays the room name and address.
4. Choose the room or type the full address, including the port, for example `192.168.1.24:43210`. This can change every time a room opens.
5. Compare the six digits on each guest with the host prompt before accepting. A trio requires two separate approvals. The first guest should leave the waiting page open.
6. Check that each phone shows the same mission. Sketch routes and tap **Ready** on every device. Only the host selects the mission. The match starts at 2/2 or 3/3.
7. Open Settings and enable **Co-op network stats** to compare round trips, stalls and resyncs. If a link drops in battle, keep everyone in the app on the same Wi-Fi for up to a minute. The host waits for the guests and restores the shared state. Leaving the room intentionally ends the session.

## Three-pilot checks

- Pilot 1 builds a refinery, pilot 2 gathers ore and pilot 3 manages troops. Swap roles. Compare the shared resources on all phones.
- Draw three routes. Check that Undo only removes your own ink. Pause from a guest and resume on another phone.
- Play through the results and have the host choose the next mission. Check that the lobby starts with nobody ready.
- Test a short Wi-Fi interruption during a match. Both guests may briefly see the reconnect screen. Check pilot assignments and compare the score after recovery.
- Repeat with a two-person Wi-Fi room and with Bluetooth. The Bluetooth option is for two phones only.

## What the host sees

The room name helps the guest find you. The approval number checks the incoming request. These pictures show an emulator example. Use the numbers on your own screens.

| Two players | Three players |
| --- | --- |
| ![One guest required](coop/duo52.png) | ![Two guests required](coop/waiting52.png) |

## Forge 5.2 test results

The Android build and all 92 automated tests passed. The existing two-player tests include a complete TCP match, input timing, recovery after a dropped connection, and version mismatches. Three simulated players completed all 21 missions on Normal with matching final state hashes. A separate run used two real TCP connections on one computer for Counterstrike. Other tests covered a slow third player, host snapshot recovery, reversed reconnect order, independent pilot commands, shared pause, drawings and returning to the lobby.

The Android emulator opened both Wi-Fi room sizes and displayed the address fallback. It did not play a three-device match. Physical Wi-Fi discovery, Bluetooth pairing, packet timing, battery use and controller response still need a device playtest.

### How three-player rooms work

The host approves two room-specific tickets and runs the rival. Pilot 3 uses simulation seat 3 so seat 2 continues to belong to the rival. Both guests submit commands to the host. The host orders commands once and broadcasts that schedule to both guests. Clients acknowledge progress every three ticks. The host limits its lead over the slower guest and measures round trips to both. Checksums are compared every 30 ticks. If a guest disconnects during battle, both guests reconnect to the host with their saved tickets and receive a fresh snapshot. Keep the apps open. Tickets do not survive restarting the app.

The existing co-op difficulty and shared income rules apply to both room sizes. The game does not add a second rival or increase income for the third pilot. Mixed 5.1 and 5.2 rooms are unsupported.

## Bluetooth without Wi-Fi

1. Keep the phones close and choose **Bluetooth** on both. Accept the Android prompts to turn on Bluetooth and grant nearby device access. On older Android versions the scanning phone may also need Location enabled.
2. The host accepts temporary visibility. Watch the countdown and tap **Renew visibility** if it expires. Declining visibility keeps the host listening for known devices.
3. The other player selects the host by name. A last successful host and paired phones can appear before the scan completes. Nearby devices may include phones that are not hosting this game.
4. If nothing appears, renew visibility first, then **Scan again**. You can also pair in Android settings and retry with the paired phone. Use **Change connection** to switch methods.

## If something goes wrong

| Symptom | Try this |
| --- | --- |
| No Wi-Fi room | Check that all phones are on the same private IPv4 subnet. Try the full address. Guest networks, VPNs and client isolation can prevent direct connections. |
| Wrong address or number | Back out and ask the host to read the current address. A room number and the six-digit approval check serve different purposes. |
| No permission prompt | Use **Open App settings** to grant nearby device access. On older Android versions check Location. |
| Versions or content differ | Install the same APK from this release on both devices. |
| Connection lost during play | Keep both apps open and restore the same network or Bluetooth link. Returning to the same room lets the host send a state snapshot. Restarting the app loses the Wi-Fi ticket. |
| Android refuses an update | Check the app name, signer and version. Preserve the existing installation and saves. |

Use trusted networks and people. The local room handshake confirms which player you expect. It does **not** encrypt the session. No public server, account, QR service or router port forwarding is needed.

## Five-minute check for Dad

- Try a game over Wi-Fi, then swap who hosts and try Bluetooth. On a fresh host, deny visibility once and renew it.
- On Wi-Fi, try both tapping the advertised room and entering its address. Decline a request once. Check that the host does not get repeated prompts.
- During a busy wave, briefly background one app and return. Check whether both sides resume on the same wave. Watch for missing shots, delayed taps or a stuck timer.
- If there is a problem, note the game, phone models, Android versions, connection type, which side hosted and the first step that failed. In **Settings**, enable **Co-op network stats** to record ping, message rates, stalls and resyncs. Crop private device names and addresses before sharing a screenshot.

[Back to the project](../README.md)
