# KL Cooking changelog

## v1.11.4 (versionCode 21) — 2027-01-01
**An update no longer loses your place or your timers**
- Before the app installs an update it remembers the recipe you're on, the cook step and the ingredients you ticked.
- After the update it tries to reopen on its own; phones often block that, so it also shows a "KL Cooking updated, tap to go back" notification. Tapping it puts you on the same recipe and step.
- Timers are saved all the time: running timers keep their finish time through an update (or if the phone closes the app), their alarms are set again, and a timer that ran out meanwhile rings right away.

## v1.11.3 (versionCode 20) — 2027-01-01
**Timers now alert you when the app is in the background or the screen is off**
- The alarm notification keeps sounding until you tap Stop (or 2 minutes), with vibration, on the lock screen too.
- New "Stop" button on the notification; swiping it away also stops the timer.
- If the app is open it rings itself (no double sound); if it is in the background the notification rings.
- If notifications are blocked, the app tells you, and still rings the alarm sound when a timer ends.
- Timer list stays correct after the alarm fires while the app was away.
- New notification channel (old one removed) so the alarm sound setting takes effect on existing installs.

## v1.11.2 (versionCode 19) — 2026-12-27
- Each time the app opens it looks on GitHub for a newer version. Not for Google Play installs.
- New setting: download and install automatically (the default), just check and tell me, or off.
- New matching KL crown logo.

## v1.11.1 (versionCode 18) — 2026-12-27
- New look for the crown logo and app icon: the letters, blue color, glow and crown now match across all the KL apps.

## v1.11 (versionCode 17) — 2026-12-11
**New app icon**
- Crowned "Cooking" logo replaces the old icon (launcher, adaptive icon and Play Store 512 px version).
- Themed (monochrome) icon removed because the full-colour logo would turn into a blob.

## v1.10 (versionCode 16) — 2026-11-19
**Cookbook import and export**
- Settings → **Cookbook**: **Import cookbook** adds every recipe from a cookbook file (KL-Cookbook.json). Recipes whose name is already in the app are skipped, so importing twice is safe.
- **Export cookbook** saves your whole cookbook as one file you can send to anyone or keep as a backup. Photos are not included in the file (they stay in your Drive backup).
- Comes with a ready-made KL-Cookbook.json holding the 37 recipes from your Drive "cookbook" folder, tagged by folder.
- Kitchen shorthand also reads `1C` / `1c` as 1 cup and `Tb` as tbsp.
- 99 unit tests pass (6 new: all 37 recipes parse, crab cakes, cups shorthand, timers, export round trip, bad file).

## v1.9.3 (versionCode 15) — 2026-11-19
**Recipes without an "Ingredients" heading now import correctly**
- Fixed: a sheet (or pasted text) with a title, a list of ingredients, then a "Method" heading put all the ingredients into the description. The app now works out the ingredients from their shape whenever there is no Ingredients heading.
- Kitchen shorthand is understood: `4T` = 4 tbsp, `1t` = 1 tsp, `2#` = 2 lb.
- 93 unit tests pass (1 new, your crab cakes sheet).

## v1.9.2 (versionCode 14) — 2026-11-19
**Paste a Google Sheets link, get the recipe**
- A recipe typed in a Google Sheet now imports. Paste its link in **Paste a link** / **Paste a recipe**, or Share it to the app.
- The app first tries the sheet's public view (sheet shared as "Anyone with the link", Viewer). If that is not allowed it reads the sheet privately with your Google sign-in.
- Understands: columns headed **Ingredients** and **Steps/Instructions** (optional **Amount** and **Unit** columns); name/value rows (Title, Servings, Prep time, Cook time, Description, Tags); or "Ingredients" / "Instructions" heading cells with one item per cell below. A link with `#gid=` reads that tab.
- If the link is your setup sheet, the app says so and points you to Setup guide, Setup sheet.
- A shared Sheets link still goes to the setup check when setup is missing; otherwise it is treated as a recipe.
- 92 unit tests pass (9 new: sheet layouts, tab selection, errors).

## v1.9.1 (versionCode 13) — 2026-11-15
**New "Paste a link" button**
- Home now has **Paste a link** right next to **Paste a recipe** (the two sit side by side above New recipe).
- Tap it: if you already copied a recipe link, the app goes straight to it and shows the preview. If not, a small box asks for the link (single line, with Paste from clipboard). It finds the first web address in whatever you paste, so a copied message with extra words around the link works too.
- Errors (site blocked, no recipe found, bad address) show inside the link box so you can fix the address and try again. **Paste a recipe** is unchanged and still takes text or a link.

## v1.9 (versionCode 12) — 2026-11-15
**Paste a link, get the whole recipe**
- Paste a recipe link (Paste a recipe button, or Share from your browser) and the app now grabs: title, ingredients, steps with timers found in them, servings, prep and cook times, tags, the cover photo, **a photo for each step** when the page has them (up to 12), the description, **nutrition** (calories, protein, carbs, fat), the **author** and the **source link**. The last three go into the description so you can always find where it came from.
- The preview ("Check what we found") shows each step's photo before you apply. Tapping Apply puts the photos on the steps, so cook mode shows them.
- Works on more sites: if a page has no standard recipe data, the app reads the older page markup, and fills a missing picture or title from the page's own preview info. If a page has two recipe blocks it uses the fuller one. Relative picture addresses are made complete.
- Sites that block apps or sit behind a login still fail with the message "Copy the recipe text from the page and paste that instead", and the text paste works.
- 6 new tests built from a realistic recipe page. 83 tests in all.

## v1.8.2 (versionCode 11) — 2026-11-12
**Finish screen choices and a timer crash fix**
- When you finish a recipe in cook mode you now get three buttons: **Restart recipe** (back to step 1, ingredient ticks cleared), **Go to app home screen** (your recipe list), and **Go to phone home screen** (leaves the app and keeps it running, so timers still ring). Before, both buttons went back to the start of the recipe.
- **Timer crash:** starting a timer asks the phone for an alarm and a notification. If the phone refuses either, that used to be able to close the app. Those calls are now protected, so the on-screen timer always runs, and a refused alarm shows a short message instead of a crash. I could not reproduce your crash here, so this is a protective fix, not a confirmed one.
- **Crash report:** if the app ever closes unexpectedly, the next launch shows a box with the error and a **Copy** button. Paste it to Claude and the exact cause can be fixed. Nothing is sent anywhere.

## v1.8.1 (versionCode 10) — 2026-11-12
**Fix: the Apply and Cancel buttons on "Check what we found" can be tapped**
- v1.8's fix wasn't enough on your phone. The preview was a separate pop-up window that ran past the bottom of the screen. It is now a normal full screen inside the app, padded for the status and navigation bars, so the bottom buttons sit above the bottom bar.
- Added an **Apply** button in the top bar too, so you never depend on the bottom row. The Back gesture cancels.

## v1.8 (versionCode 9) — 2026-11-12
**No master sheet? The app makes one for you**
- For every user: once Google Drive is connected, if the app has no setup sheet it looks in your Drive for **KL Master Config** (a sheet this app made earlier) and, if none exists, creates one, private, in your own My Drive. It saves the link by itself. This also happens in the silent check-before-ask, so nobody has to find or build a sheet by hand.
- The new sheet is pre-filled with the app's package name and SHA-1 and any key or web address the app already holds. The notes row says what to type. Setup guide: new **Make my setup sheet** button (shown when there is no sheet yet) and **Open my setup sheet**.
- A sheet the app made is read back through Google Drive with the permission the app already has. It needs **no Sheets API and no extra scope**. A sheet you paste in yourself still uses the v1.7 read-only Sheets route.
- Old sheets are never touched. If a link is already saved, nothing is created. The app searches by name first, so it won't make duplicates.
- 6 new tests (create, reuse, CSV quoting, Drive read-back, errors).
- **Fix: pasted recipes losing steps.** Steps typed as "1.Cut onion" (no space after the number, common from notes apps) are now recognized and the number is removed. Short first steps like "Cut onion and tomatoes in half" are no longer filed as ingredients, and an ingredient line such as "Hand full of garlic cloves" is no longer mistaken for the recipe title.
- **Fix: "Check what we found" buttons unreachable.** The preview now fits inside the phone's system bars, so Cancel and Apply to recipe can be tapped.
- 4 more tests built from a real pasted recipe (17 steps, 8 ingredients, 45 min timer). 76 tests in all.

## v1.7 (versionCode 8) — 2026-11-12
**The app checks your private master sheet before it asks you for anything**
- Keep your setup info in one private Google Sheet (e.g. **KL Master Config**) with a tab named **KL Cooking** (column A = Setting, column B = Value; rows api_key, web_address). Paste its link once in the Setup guide, or share the link to KL Cooking from your chat with Claude.
- The sheet stays **private**. The app reads it with your own Google sign-in (read-only Google Sheets permission, one tab only). No public link, no "make it private" step.
- **Check-before-ask:** when the app is missing the API key or web address (at app start, when you share a recipe, when you open a shared recipe, and when the Setup guide opens), it looks in the sheet first, silently, and fills in only what is missing. It never overwrites what you typed. It only asks you if the sheet doesn't have it. **Check my setup sheet** (button) refreshes everything from the sheet.
- Setup guide: Step 3 now also turns on the Google Sheets API, and Step 4 adds the `spreadsheets.readonly` scope. Friendly errors for "Sheets API not turned on", "sign in again" and "wrong Google account".
- The old public-link loader (v1.5/v1.6) is still there under "Old way", with its make-it-private reminder.
- Both Claude prompts updated: read KL Master Config first, enable the Sheets API, add the scope, keep the sheet Restricted.
- Heads-up: Google's only sheet-reading permission covers viewing your sheets. The app reads just the "KL Cooking" tab, and the Setup guide says so.
- 7 new tests (Sheets API read, tab fallback, friendly errors, check-before-ask, shared links).

## v1.6 (versionCode 7) — 2026-11-12
**Make the setup sheet private again**
- When **Load from sheet** succeeds and the key (and web address, if present) are saved, a dialog says "Your key is saved in the app. Now make your setup sheet private: open the sheet, tap Share, set General access back to Restricted." Buttons: **Open my sheet** and **Done, it's private** (or Later).
- Until you tap Done, a small reminder card shows on the **Setup guide** and **Settings** screens only. Nowhere else.
- New last step in the Setup guide: **Make the setup sheet private**.
- The app keeps its own copy of the key and web address on the phone. It never reads the sheet again unless you tap **Load from sheet**, so the sheet can stay private. Typing the values yourself never triggers the reminder.

**Claude asks you less**
- Both Claude prompts now include what the app already has (Drive connected, key saved, web address, sheet saved; never the key itself). Claude is told to use what it already knows (memory, signed-in Chrome account, the real state of Google Cloud such as an existing kl-cooking project), skip finished steps, and ask only what it cannot work out, in one message.
- Both prompts include the line "Once the app says the key is saved, set the sheet back to private." The "do it for me" prompt also has an optional Step 9 to put the website online.

**Website zip**
- New separate download KLCooking-Web-v1.6.zip: web/ folder (config.js still says PASTE_YOUR_API_KEY_HERE), firebase.json, .firebaserc (project kl-cooking) and a 3-line README. Unzips to Desktop/KLCooking.
- 8 new tests (reminder logic, restart, sheet private afterwards, prompts).

## v1.5 (versionCode 6) — 2026-11-12
- **Setup sheet:** Claude can save your setup info in a Google Sheet called "KL Cooking Setup" (column A = Setting, column B = Value; rows api_key, web_address). Paste the sheet's link in the Setup guide and tap **Load from sheet**: the app reads it and fills in the API key and web address. The sheet has to be shared "Anyone with the link → Viewer", and the app explains that and shows a clear message if it isn't.
- **Type it yourself instead:** Steps 6 and 7 of the Setup guide now have their own input boxes (API key, web address) that save as you type. No trip to Settings needed. Settings still works too.
- Both Claude prompts updated: the "do it for me" prompt adds a Step 8 that builds the sheet (and asks your OK before sharing it); the coaching prompt can build it on request.
- 6 new tests (sheet link parsing, CSV quirks, shared / unshared / wrong-layout sheets).

## v1.4 (versionCode 5) — 2026-11-12
- **Set up with Claude** now opens Claude with the prompt already typed in. Just press send. No copy and paste. (The prompt is still copied as a backup in case the box opens empty.)
- The coaching prompt card has the same **Open Claude with this prompt** button, plus **Just copy it**.

## v1.3 (versionCode 4) — 2026-11-12
- **Set up with Claude** (Setup guide, top card): for people on a paid Claude plan. Copies a "do it for me" prompt (your package name and SHA-1 filled in) and opens Claude. With the Claude in Chrome extension on a computer, Claude clicks through Google Cloud in your own browser (project, Drive API, consent screen, Android key, API key). You still sign in to Google and tap Connect yourself.
- **Send to my computer** button shares the prompt by email/Drive/Messages.
- Prompt is also saved as docs/CLAUDE_AUTOPILOT_PROMPT.md. The earlier coaching prompt (docs/CLAUDE_SETUP_PROMPT.md) is still there for free plans or phone-only use.
- Home banner mentions the Claude option.

## v1.2 (versionCode 3) — 2026-11-12
**Setup made foolproof**
- New **Setup guide** (Settings → Setup guide, or the banner on the home screen until you connect): numbered cards for total beginners covering Google Cloud project, Drive API, consent screen, Android sign-in key, API key and website. Tick-boxes remember your progress.
- The guide shows this installed app's **package name and SHA-1 read live from the app**, with Copy buttons, so what you register at Google always matches the build you're running.
- **Copy / Share the Claude prompt:** a long, detailed prompt that turns Claude into a one-step-at-a-time setup coach (your exact values filled in). Also saved as docs/CLAUDE_SETUP_PROMPT.md.
- Plain-English message for the sign-in error UNREGISTERED_ON_API_CONSOLE / error 10 that points to Step 5. Sign-in errors now show in Settings with an "Open the setup guide" button.
- docs/SETUP.md rewritten for first-time users.

**Logo:** back to the original cooking pot with steam.

**Paste is easy to find**
- Home screen now has a **Paste a recipe** button (above New recipe). It opens the editor with the paste box already open.

## v1.1 (versionCode 2) — 2026-11-12
**Paste a recipe and the app fills it in**
- New recipe screen has a **Paste a recipe** button. Paste recipe text or a web link.
- The app finds the title, description, servings, prep/cook time, tags, ingredients (split into amount and name) and steps.
- A time in a step ("simmer 20 minutes", "bake 25-30 minutes") becomes that step's timer automatically.
- Links: reads the recipe card most recipe sites embed, and downloads the dish photo as the cover.
- **Check what we found** preview screen shows everything (photo, times, ingredients, steps, timers) before anything is applied. Cancel changes nothing; Apply fills the editor, and you can edit everything after.
- **Share to KL Cooking:** the app now appears in Android's Share menu, so a recipe or link shared from a browser or notes app opens straight into the preview.
- 19 new tests for the parser (text styles, markdown, no headings, web-page copy with noise, one-paragraph instructions, fractions, ranges, links).

## v1.0 (versionCode 1) — 2026-11-12
First release.

**App (Android, Kotlin / Jetpack Compose)**
- Add, edit and delete your own recipes: name, description, servings, prep/cook time, tags, ingredients, steps.
- Photos: finished-dish photo and a photo per step (camera or gallery), auto-shrunk.
- **Notes on every photo** (cover and step photos).
- Cook mode: one step at a time with big text, photo, back/next, progress bar, screen stays on, ingredient checklist.
- Timers: per-step timer plus quick custom timers; several at once; pause/resume/reset; rings with notification even when the screen is off.
- Google Drive storage (`drive.file` scope, free, no billing): offline-first sync, pull to refresh, auto-sync after changes.
- Sharing by link ("anyone with the link"), stop sharing, open a shared recipe by link and save it to your cookbook.
- Search by title, tag or ingredient.

**Web version**
- Opens shared recipes and shows them like the app: cover, chips, ingredients, steps, photos and notes.
- Cook mode with timers, ingredient checklist, quick timer, screen wake lock; print layout.

**Tests**
- 21 unit tests (including sync/sharing against an in-memory fake Google Drive) and an end-to-end web test in headless Chrome.
