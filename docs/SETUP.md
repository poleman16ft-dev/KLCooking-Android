# KL Cooking v1.10 — Setup guide for first-timers

You do **not** need to know anything about Google Cloud or coding. Follow the cards in order. Tick them off as you go.
The same guide is inside the app: **Settings → Setup guide** (it also shows your app's exact package name and SHA-1 with Copy buttons).

**Have a paid Claude plan? Let Claude do it.** In the app: Settings → Setup guide → **Set up with Claude**. It opens Claude with the prompt already typed in; press send. On a computer with Chrome and the Claude in Chrome extension, Claude does Cards 1–6 in your own browser (you sign in, it clicks). Then you paste the API key into the app and tap Connect. The prompt is in `docs/CLAUDE_AUTOPILOT_PROMPT.md`. Claude can't tap on your phone or put the website online for you.

**Want a coach instead?** Paste `docs/CLAUDE_SETUP_PROMPT.md` (or the in-app "Copy the Claude prompt" button) into a chat with Claude. It will walk you through one tiny step at a time.

## Read first
- Everything here is **free**. You never need a credit card. If Google asks for one, close that page.
- It takes about **15–20 minutes**, once.
- The app works without any of this. Setup only adds **backup to your Google Drive** and **sharing by link**.
- Easiest on a computer. A phone works if you turn on "Desktop site" in your browser.
- Your recipes live in **your own** Google Drive in a folder called "KL Cooking". The app can only see files it created.

## What you need
1. A Google account (Gmail).
2. The KL Cooking app installed on your Android phone.
3. 20 quiet minutes.

---

## Part A — Google Cloud (one time)

### Card 1 · Open Google Cloud
Google Cloud is Google's control room for apps. You'll use a tiny free part of it.
1. Go to https://console.cloud.google.com
2. Sign in with the Gmail you want your recipes saved in.
3. If you see Terms of Service, tick the box → **Agree and continue**.
4. If it offers a free trial or asks for a card → **close it / Not now**.

### Card 2 · Create a project
A project is a folder at Google that holds your settings. Everything below goes in this one project.
1. Open https://console.cloud.google.com/projectcreate
2. Project name: `KL Cooking`
3. Leave the rest alone → **Create**.
4. Wait a few seconds. Check the top bar says **KL Cooking**. If not, click the project name at the top and pick it.

### Card 3 · Turn on the Google Drive and Sheets APIs
1. Open https://console.cloud.google.com/apis/library/drive.googleapis.com
2. Check the top bar says **KL Cooking**.
3. Click **Enable**. (If it says **Manage**, it's already on.)
4. Open https://console.cloud.google.com/apis/library/sheets.googleapis.com and click **Enable** there too. This lets the app read your private setup sheet.

### Card 4 · Set up the consent screen
This is the "KL Cooking wants to…" screen Google shows when you tap Connect.
1. Open https://console.cloud.google.com/auth/overview → **Get started**.
2. App name `KL Cooking`. User support email: your Gmail → **Next**.
3. Audience: **External** → **Next**.
4. Contact email: your Gmail → **Next** → tick the policy box → **Continue** → **Create**.
5. Left menu **Data Access** → **Add or remove scopes** → tick the one ending in `/auth/drive.file` ("See, edit, create and delete only the specific Google Drive files you use with this app") **and** the one ending in `/auth/spreadsheets.readonly` ("See all your Google Sheets spreadsheets": the app uses it only to read your private setup sheet) → **Update** → **Save**. Do **not** pick the plain `…/auth/drive` scope.
6. Left menu **Audience** → **Test users** → **Add users** → your Gmail → **Save**.
7. Later, when you're ready: **Audience → Publish app**. This scope isn't sensitive, so Google doesn't review it. While it's "In testing", only listed test users can sign in and Google may ask you to sign in again about once a week.

### Card 5 · Create the Android sign-in key  ← this fixes `UNREGISTERED_ON_API_CONSOLE`
This tells Google exactly which app may sign in. It must match your installed app.
1. In the app: **Settings → Setup guide**. At the top, tap **Copy** next to *Package name* and *SHA-1 fingerprint*.
   (Default values for the build in this zip: package `com.klventures.klcooking`, SHA-1 `F8:24:A3:F0:9F:1A:48:AB:9C:A0:28:8A:27:D0:82:F7:86:51:F5:EE`. Always trust what the app shows.)
2. Open https://console.cloud.google.com/auth/clients/create
3. Application type **Android**. Name `KL Cooking Android`.
4. Package name: paste it. SHA-1: paste it (with the colons).
5. Leave the rest → **Create**.
6. **Wait 5 minutes** (Google says it can take up to a few hours) before connecting.

> **Installing from Google Play?** Play re-signs the app with its own key. Create a **second** Android client with the same package name and the SHA-1 from Play Console → your app → Test and release → App integrity → *App signing key certificate*.

### Card 6 · Create an API key (only for sharing)
1. Open https://console.cloud.google.com/apis/credentials
2. **Create credentials → API key** → **Copy**.
3. Click the key's name → **API restrictions → Restrict key** → tick **Google Drive API** → **Save**.
4. In the app: **Settings → Setup guide → Step 6** → paste the key into the box there. (Or let Claude save it in a Setup sheet, below.)

---

## Part B — The recipe website (only to share with other people)
Shortcut: download **KLCooking-Web-v1.6.zip**, unzip it to your Desktop (you get `Desktop/KLCooking`) and tell Claude where the folder is. It already has `firebase.json` and `.firebaserc` (project `kl-cooking`).
Needs a computer. Skip it if you only want backup.

### Card 7 · Add your key
1. Open `web/config.js` in the KLCooking folder.
2. Replace `PASTE_YOUR_API_KEY_HERE` with your key. Save.

### Card 8 · Put it online free
1. Install Node.js (https://nodejs.org).
2. In a terminal: `npm install -g firebase-tools`
3. `firebase login`
4. In the KLCooking folder: `firebase init hosting` → public directory **web** → single-page app **No** → don't overwrite files.
5. `firebase deploy --only hosting`
6. Copy the address it prints (ends with `.web.app`).
7. In the app: **Setup guide → Step 7** → paste it into the box (end with `/`).

*(GitHub Pages also works: upload the contents of `web/`, turn Pages on.)*

---

## Part C — Connect

### Card 9 · Connect Google Drive
1. In the app: **Settings → Connect Google Drive**.
2. Pick your Gmail → **Allow**.
3. You should see **Connected**.

### Card 10 · Try it
1. Home → **Paste a recipe** (or **New recipe**) and add a small test recipe.
2. Pull down on the home screen to sync. A folder **KL Cooking** appears in https://drive.google.com
3. Open the recipe → **Share** → open the link on your phone browser (only if you did Part B).

---

## Setup sheet (private, optional, Claude can do this)
Keep your setup info in one **private** Google Sheet, for example **KL Master Config**, with a tab named exactly **KL Cooking**: column A = Setting, column B = Value, rows `api_key` and `web_address` (extra rows like notes are ignored). You can use the same master sheet for every KL app (one tab each).
1. Keep it **Restricted**. Don't share it.
2. In the app: **Setup guide → Setup sheet (private)** → paste the link (or share the link to KL Cooking from Claude) → **Check my setup sheet**. Google shows an "unverified app" notice and asks to view your Sheets. That's expected for your own app, so tap Continue / Allow. The app only reads the KL Cooking tab.
3. From then on, whenever the app is missing the API key or web address (at start, when you share, when you open a shared recipe), it **looks in the sheet first** and fills in only what's missing. It asks you only if the sheet doesn't have it. It never overwrites what you typed.
4. You can always type the values into Steps 6 and 7 yourself instead.
5. Old way: if you ever made the sheet public and used **Load from a public link**, then once the app says the key is saved, set the sheet back to private (Share → General access → Restricted) and tap **Done, it's private**.

## Adding recipes fast
**From a Google Sheet (v1.9.2):** type the recipe in a sheet with headings **Ingredients** and **Steps** (optional Amount and Unit columns; Title, Servings, Prep time, Cook time rows above). Share it as "Anyone with the link" (Viewer) or sign in with Google in the app, then tap **Paste a link** and paste the sheet link.

- **Home → Paste a recipe.** Paste recipe text or a web link → **Find recipe** → check the preview → **Apply to recipe** → **Save**.
- **Share from your browser:** tap Share on a recipe page → **KL Cooking**.
- Links work best. If a site blocks the app, copy the recipe text and paste that.

## If you see an error
| Message | What it means / fix |
|---|---|
| `UNREGISTERED_ON_API_CONSOLE`, "Unknown error [8]", or error 10 | Card 5. The package name + SHA-1 must match the app exactly, in the **same project** as Card 3. Brand new? Wait a few minutes up to a few hours. From Play? Add the Play key too. |
| `accessNotConfigured` or "Sheets API has not been used" | Card 3. The Drive API or the Google Sheets API isn't enabled in this project. |
| "Access blocked" / "app not verified" | Card 4 step 6. Add your Gmail as a test user and use that account. |
| Connected but sharing says "isn't available" | Cards 6–8. API key missing, or web address not set. |
| Asked for a credit card | Close the page. Nothing here needs billing. |

## How it works
- **Your recipes:** a `KL Cooking` folder in your Drive: one `.json` per recipe plus its photos.
- **Offline:** everything saves on the phone first and syncs when online.
- **Sharing:** *Share* sets a recipe and its photos to "anyone with the link can view". *Stop sharing* turns it off.
- **Remove access any time:** https://myaccount.google.com/permissions

## Not covered yet
Timers don't survive a force-close (the alarm and notification still fire). No ingredient scaling by servings yet. Pasted text is read by pattern matching, so unusual layouts may need a tidy-up. That's why the preview comes first.

---

## New in v1.8: the app makes the setup sheet for you

If the app has no setup sheet, it makes a private one called **KL Master Config** in your own Google Drive as soon as Drive is connected. You can also tap **Make my setup sheet** in the Setup guide. Open it, type your API key and web address in column B, then tap **Check my setup sheet**. A sheet the app made needs no extra Google permission.

---

## New in v1.9: paste a link

Tap **Paste a link** (next to Paste a recipe), or **Paste a recipe**, and paste a recipe web address and tap the button. The app brings in the ingredients, steps, times, servings, the main photo, step photos, nutrition, author and the source link. Check the preview, then tap **Apply to recipe**. If a site blocks the app, copy the recipe text from the page and paste that instead.

---

## New in v1.10: cookbook import and export, and where your recipes are saved

- Your recipes are saved **on your phone** first. Once Google Drive is connected they are also backed up to the **KL Cooking** folder in your own Drive (one file per recipe, plus photos). If you reinstall or reload the app, connect Drive again (Settings, Connect Google Drive) and your recipes come back.
- **Share your whole cookbook:** Settings, Cookbook, **Export cookbook**. Send the file to anyone with KL Cooking; they tap **Import cookbook**. Photos are not in the file.
- **Bring in many recipes at once:** Settings, Cookbook, **Import cookbook**, pick KL-Cookbook.json.
