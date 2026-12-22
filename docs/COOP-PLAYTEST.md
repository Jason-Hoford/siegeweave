# Siegeweave Forge · two-phone playtest

**[Download Siegeweave-Forge.apk](https://github.com/Jason-Hoford/siegeweave/releases/download/forge-v0.0.1-2/Siegeweave-Forge.apk)** · [Release notes and checksum](https://github.com/Jason-Hoford/siegeweave/releases/tag/forge-v0.0.1-2) · [Test report](COOP-TESTS.md)

## First game

1. Use Android 8 or newer. Install this same build on both phones. Open the APK from Downloads. It updates the first Siegeweave Forge playtest in place. The original game has a different app ID and separate progress.
2. Open **Siegeweave Forge** in landscape. Tap **Host Game** on one phone and **Join Game** on the other.
3. Choose **Wi-Fi** on both. Use a trusted home Wi-Fi network that lets its devices communicate. The host displays a room name and an address.
4. Select the matching room. If it never appears, enter the full address from the host, for example `192.168.1.24:43210`. The number after the colon is part of the address. It can change each time the host opens a room.
5. Compare the six digits on the screens before the host taps **Accept player**. Decline an unexpected request. If it expires, select the room again.
6. Choose the mission and difficulty on the host. Both players should mark themselves ready. Play a busy wave and long-press the map to send a ping.

### What the host sees

The room name helps the guest find you. The approval number checks the incoming request. These pictures show an emulator example. Use the numbers on your own screens.

| Waiting for a guest | Approving the request |
| --- | --- |
| ![Room name and manual address](coop/room.png) | ![Temporary number with Accept and Decline](coop/check.png) |

## Bluetooth without Wi-Fi

1. Keep the phones close and choose **Bluetooth** on both. Accept the Android prompts to turn on Bluetooth and grant nearby device access. On older Android versions the scanning phone may also need Location enabled.
2. The host accepts temporary visibility. Watch the countdown and tap **Renew visibility** if it expires. Declining visibility keeps the host listening for known devices.
3. The other player selects the host by name. A last successful host and paired phones can appear before the scan completes. Nearby devices may include phones that are not hosting this game.
4. If nothing appears, renew visibility first, then **Scan again**. You can also pair in Android settings and retry with the paired phone. Use **Change connection** to switch methods.

## If something goes wrong

| Symptom | Try this |
| --- | --- |
| No Wi-Fi room | Check that both phones are on the same private IPv4 subnet. Try the full address. Guest networks, VPNs and client isolation can prevent direct connections. |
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
- If there is a problem, note the game, phone models, Android versions, connection type, which side hosted and the first step that failed. In **Settings**, enable **Co-op network overlay** to record ping, message rates, stalls and resyncs. Crop private device names and addresses before sharing a screenshot.

[Back to the project](../README.md)
