# Test plan with real phones

`./build.sh test` and `./build.sh simulate` cover everything else.

Requirements: the server is running, at least three phones have the current app, all are logged in, Bluetooth and location are on.

## Flow

| No. | Steps | Expected |
|---|---|---|
| 1 | Log out and log in again | The browser opens, then the “Scene Log” appears |
| 2 | Tap “Log in”, go back in the browser | The button is there again |
| 3 | Phone 1 creates a group, the others see it and join | The group appears within seconds, the camera opens exactly once |
| 4 | Leave all phones next to each other for 2 min, press the shutter, wait in the “Scene Log”, tap “Download” after about 90 s | “Waiting for publication” appears at once, later “Download” and “Open”. One photo per phone, all “Verified”, “In sync” and with witnesses |
| 5 | Open the same scene on the website | Same grade and same values |
| 6 | Two people press at the same time | One countdown, one scene |
| 7 | Two captures in quick succession | Two scenes, every photo in the right one |
| 8 | Front camera, light, zoom with two fingers, tap to focus | The zoom follows the fingers, the circle appears under the finger |

## Interruptions

| No. | Steps | Expected |
|---|---|---|
| 9 | Leave the app during the countdown, return after 10 s | No late photo, the message “No photo”, the scene of the others stays valid |
| 10 | Switch Bluetooth off while the camera is open | The page “Permissions” opens, the phone leaves the group. It continues after Bluetooth is on again |
| 11 | Switch Wi-Fi off for 5 s right after the capture | The photo still arrives |
| 12 | Press the shutter in airplane mode | “Network error”, works again afterwards |
| 13 | Press the shutter without location | “No location” |
| 14 | Close the camera and join another group at once | The phone is in the new group and captures there |
| 15 | Screen off for 10 min, then capture | There are still witnesses |
| 16 | Leave the app overnight while the server is off, start the server, open the app | No new login needed |
| 17 | Switch the dark theme while the camera or a photo is open | The page stays, the capture continues |
| 18 | Leave all phones next to each other for 2 h, then run `adb shell dumpsys bluetooth_manager` | Proofs still work, no unused connection stays open for more than about 10 s |

There must be no new file in `crash-reports/` afterwards.
