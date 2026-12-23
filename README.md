# Tidalwatch

A small, calm, affirming tracker for "shark week".

- Log when shark week starts and ends, how heavy the flow is, and how you feel.
- Gentle heads-up a few days before the next one, learned from what you log. No history needed to start.
- No fertility, pregnancy or anatomy content. No articles. Just tracking.
- Colour themes, including trans, non-binary and agender flag themes.
- Everything stays on your device. Optional tips from Claude use your own API key and are only sent when you tap.

Open the app: https://superstarsystem.github.io/shark-week/ and add it to your home screen.

## How it works (and why your information is safe)

- **No account, no sign-up, no tracking.** The app has no server or database of its own and collects no analytics. The developer can't see anything you log.
- **Your logs stay on your phone.** Everything you log is saved in your browser's storage on your own device. Nothing is uploaded anywhere.
- **Reminders are made on your phone.** Heads-ups and check-ins are worked out on your device too.
- **Backups are yours.** "Save a backup" makes a file that you keep wherever you choose. Your API key and lock settings are never put in it.
- **Optional app lock.** You can set a PIN, and no fingerprint or face unlock is used. Only a scrambled check of the PIN is saved, never the PIN itself. If you forget it, it can't be recovered: you can only start over and load a backup.
- **Claude tips are optional and only happen when you choose.** If you add your own Anthropic API key and tap "Get tips" (or turn on "Get tips when I open the app", which asks at most once a day), a short summary of your recent logs is sent to Anthropic to write the tips: dates, flow, symptoms, the next guessed date, and the things you said you wear or use. Your notes are only included if you tick the box. Nothing is sent automatically unless you turn that setting on. Your key is stored only on your device.
- **Where the app comes from.** The app's own files are loaded from GitHub Pages, like any website. GitHub only serves the app. It never sees your logs.

A few things worth knowing:

- Clearing your browser's data for this site, or uninstalling the browser, deletes your logs. Save a backup now and then.
- The app lock stops people from opening the app, but your logs on the phone are not encrypted.
- The code is all here in this project, so anyone can check that it does what it says.

## Why do you use AI?

I used AI to develop this because I don't know how to code. I still wanted something that keeps dysphoria to a minimum, for AFAB people, intersex people, and others who deal with similar things.

In a world where everything is "pay for this" and "subscribe for that", this was the quickest and easiest solution I could think of. I don't have the skills, and I can't afford to pay someone to write the code, so this was the best I could do to help.
