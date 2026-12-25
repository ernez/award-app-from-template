# UAT 2: KScan reads real receipts from thermal paper on a physical phone

Resolves test 2 in `01-UAT.md` (roadmap success criterion 3, second half; decision D-11). We do it together in one session: you handle the phone and the paper, Claude handles the stack, the install and reading the screen over USB.

**Question this answers:** does the scanner library we chose (KScan 0.10.0) read the QR codes on real thermal-paper receipts with a phone camera? The QR codes were so far decoded only offline from photos with a different decoder, so this is unanswered. If KScan fails reliably, we build the fallback (CameraX plus ML Kit) behind the `QrScanner` interface.

## What you need

- The Android phone and its USB data cable (a charge-only cable will not work).
- **Real paper receipts.** At least the two Federation (FBiH) receipts that were photographed earlier, if you still have the paper. More is better, and variety matters: a fresh one, a faded or old one, a creased or curled one, a small one folded flat, and a Republika Srpska receipt if you have one. Aim for 5 to 10; fewer is acceptable but say so.
- Normal room light, and a dim corner or a lamp for one extra attempt.
- The computer with this repo, Docker running, and the Android SDK (`adb`) as before.

## Part A: you prepare the phone (about 5 minutes)

1. Open **Settings, About phone** and tap **Build number** seven times. The phone says developer mode is on (it may ask for your screen lock).
2. Open **Settings, System, Developer options** (the path varies by brand; search "developer") and switch on **USB debugging**.
3. Connect the phone to the computer with the cable. Unlock the phone.
4. A prompt "Allow USB debugging?" appears on the phone. Tick "Always allow from this computer" and tap **Allow**.
5. Tell Claude "phone connected". Claude runs `adb devices` and must see it listed as `device` (not `unauthorized`). If it says `unauthorized`, unlock the phone and accept the prompt again. If it is missing, try another cable or port, or set the USB mode to "File transfer".

Keep the phone unlocked, with the screen timeout set to a long value (Settings, Display, Screen timeout, 10 minutes) so it does not lock during the test.

## Part B: Claude prepares the stack and installs the apps

Claude does these; you only watch.

1. Start Keycloak, PostgreSQL and the backend from a throwaway env file outside the repo (never `deploy/.env`).
2. `adb reverse tcp:8080 tcp:8080` and `adb reverse tcp:8081 tcp:8081`.
3. Build and install the Shopper app on the phone with `OIDC_ISSUER=http://localhost:8080/realms/myaward` and `API_BASE_URL=http://localhost:8081`.
4. Open the Shopper app and sign in as the bootstrap shopper, then open **Scanner test** from the profile screen.

If the phone asks to allow installing over USB ("Install via USB"), allow it. Some brands also block `adb` installs until you enable it in Developer options.

## Part C: the scanning session (you and Claude)

Do the receipts one at a time, in this order: all the fresh ones first, then the difficult ones.

For each receipt:

1. Lay the receipt flat on a table, QR code up. Smooth it with your hand; for a curled one, hold the edges down.
2. Hold the phone about 15 to 25 cm above the QR code, parallel to the paper, steady, with the code roughly in the middle of the preview square. Avoid casting your shadow or reflecting a lamp on the paper.
3. Allow up to 10 seconds. Move slowly closer or farther once if nothing happens. Count up to **3 separate attempts** (lift the phone away and start again).
4. Tell Claude "scanned" when the screen shows a decoded payload, or "failed" after 3 attempts.
5. Claude reads the screen over USB (screenshot kept outside the repo), compares the decoded text with the payload recorded in the fixtures, and records the result.
6. Tap **Clear** in the app before the next receipt.

Also, with any receipt that worked: try once in dim light and once with the code slightly tilted, and record whether it still decodes.

**Privacy:** the screen shows the raw payload, which can hold buyer data. Do not scan receipts of other people. The screenshots stay in the scratchpad and are never committed; the repo never gets a receipt image.

## Results table (Claude fills it in during the session)

| # | Receipt (fixture id or description) | Condition | Attempt that worked (1-3) or failed | Seconds | Format shown | Payload matches fixture? | Notes |
|---|--------------------------------------|-----------|-------------------------------------|---------|--------------|--------------------------|-------|
| 1 | | | | | | | |

## Pass or fail rule (proposed, confirm before we start)

- **PASS:** KScan decodes every receipt that was decodable offline, in normal light, within 3 attempts, and the decoded payload equals the fixture payload character for character. Failures only on receipts that are visibly unreadable (torn QR, faded to nothing) are recorded but do not fail the test.
- **FAIL:** a clearly readable receipt that KScan cannot read in 3 attempts in good light, or a payload that differs from the fixture. Then we do not guess: we record which receipts and why, and open the fallback decision (CameraX plus ML Kit) as the next task.
- **Not enough evidence:** fewer than 5 receipts. Then the test is recorded as `pass` or `issue` only for what was scanned, with the number stated; it is not a statement about thermal paper in general.

## Part D: wrap up (Claude)

1. Update test 2 in `01-UAT.md` with: phone model, Android version, date, the results table (counts and conditions, no payloads), and the verdict.
2. Stop the stack and remove the port forwards (`adb reverse --remove-all`), and uninstall nothing without asking.
3. You can turn USB debugging off again on the phone.

## If something goes wrong

- **Camera permission screen:** tap **Grant camera access** and allow. If the dialog never appears, open the phone's Settings, Apps, My Award Shopper, Permissions, Camera, and allow it.
- **Black or frozen preview:** close the app from recents and reopen it; check no other app is using the camera.
- **Nothing decodes at all, even on a fresh receipt:** this is the real finding. Do not keep trying; tell Claude. We will check a plain QR code on a screen first, to tell a scanner problem from a paper problem.
- **Receipt reads only when the phone is very close or far:** note the distance in the table; it is useful for the later app design.
- **Phone locked mid-session:** unlock it, and Claude will check the app is still signed in.
