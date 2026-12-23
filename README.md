# Tidalwatch

A small, calm, affirming tracker for "shark week".

No fertility, pregnancy or anatomy content. No articles. No account and no subscription. Just tracking, with as little dysphoria as possible.

Open the app at https://superstarsystem.github.io/shark-week/ and add it to your home screen. On Android in Chrome, use the menu and pick "Add to home screen" or "Install app".

## What it does

**Tracking**
- Tap "Shark week started" and "Shark week ended". You can also add past ones, with or without an end date.
- Log flow (spotting, light, medium, heavy), how you feel (cramps, bloating, dysphoria, tiredness and more, plus your own), and a short note.
- A quick "How's today?" card on Home, so logging only takes a couple of taps.
- If you log spotting or flow, the app asks whether shark week has started.

**Heads-ups and patterns**
- A gentle heads-up a few days before the next one, learned from what you log. You don't need any history to start.
- Patterns from before and after shark week, for example "you've often logged cramps 2 days before".
- Optional phone reminders: a heads-up, and check-ins during shark week or now and then outside it.
- No streaks, and nothing that makes a missed day feel like failure.

**Calendar**
- Shark week days are shaded by flow: the darker the red, the heavier the day.

**Look and feel**
- Colour themes: Classic, Ocean, Purple, Kelp, and Trans, Non-binary and Agender flag themes.
- A tide background that is calm when shark week is far away and gets choppier as it gets closer. It can be switched off.
- Playful heads-ups like "🦈 Sharks are in the water", a little fin splash when you log, and a daily shark fact.

**Optional extras (all off unless you turn them on)**
- **App lock** with a PIN, with fingerprint or face unlock, or with both.
- **Tips from Claude**, using your own Anthropic API key. They are practical and gear-aware (binder, packer and so on) and follow strict wording rules. You can get tips when you tap, ask for more, or get them once a day when you open the app.
- **Backups** you can save and load yourself.

## How it works (and why your information is safe)

- **No account, no sign-up, no tracking.** The app has no server or database of its own and collects no analytics. The developer can't see anything you log.
- **Your logs stay on your phone.** Everything you log is saved in your browser's private storage for this app, on your own device. Nothing is uploaded anywhere.
- **They're tucked away, not lying around.** Your logs don't show up in your photos, files, downloads or anywhere else on the phone. On the home screen, the app is just "Tidal Watch" with a wave icon. Someone casually picking up your phone wouldn't see anything that stands out, and with the app lock on they'd only see a PIN screen. To dig out the raw data, someone would need your unlocked phone and real technical know-how, such as connecting it to a computer with developer tools.
- **Reminders are made on your phone.** Heads-ups and check-ins are worked out on your device too.
- **Backups are yours.** "Save a backup" makes a file that you keep wherever you choose. Your API key and lock settings are never put in it.
- **Optional app lock.** You can set a PIN, turn on fingerprint or face unlock, or use both. Only a scrambled check of the PIN is saved, never the PIN itself. Fingerprint and face checks are done by your phone, so the app never sees your fingerprint or face. If you forget your PIN and can't use the fingerprint unlock, there is no way back in: you can only start over and load a backup.
- **Claude tips are optional and only happen when you choose.** If you add your own Anthropic API key and tap "Get tips" (or turn on "Get tips when I open the app", which asks at most once a day), a short summary of your recent logs is sent to Anthropic to write the tips: dates, flow, symptoms, the next guessed date, and the things you said you wear or use. Your notes are only included if you tick the box. Nothing is sent automatically unless you turn that setting on. Your key is stored only on your device.
- **Where the app comes from.** The app's own files are loaded from GitHub Pages, like any website. GitHub only serves the app. It never sees your logs.

A few things worth knowing:

- Clearing your browser's data for this site, or uninstalling the browser, deletes your logs. Save a backup now and then.
- In this web version, the app lock stops people from opening the app, but your logs on the phone are not encrypted.
- The code is all here in this project, so anyone can check that it does what it says.

## Coming next: a proper Android app

A native Android version is being built. It will have the same features and the same rules, plus:

- logs kept in the app's own private, encrypted storage, unlocked with your fingerprint, face or PIN through Android's own security
- more reliable reminders, run by Android itself
- automatic backups to a folder you choose

The web app keeps working until the Android app is ready, and you'll be able to move your logs over with a backup.

## Why do you use AI?

I used AI to develop this because I don't know how to code. I still wanted something that keeps dysphoria to a minimum, for AFAB people, intersex people, and others who deal with similar things.

In a world where everything is "pay for this" and "subscribe for that", this was the quickest and easiest solution I could think of. I don't have the skills, and I can't afford to pay someone to write the code, so this was the best I could do to help.
