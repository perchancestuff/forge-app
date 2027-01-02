# Forge

An Android app for Perchance generators, with home screen widgets.

Forge opens Perchance generators in a proper app instead of a browser tab, remembers the last generator you were on, and lets you pin individual generators to your home screen as widgets with their own cover art.

## Download

Always the newest build:

https://github.com/perchancestuff/forge-app/releases/download/latest/app-debug.apk

Android only. This is a direct APK download, so your phone may ask you to allow installs from your browser. Updates install in place, and the app tells you when a new build is available.

## Widgets

- Long press your home screen and open Widgets
- Add a Forge generator widget
- Enter a generator name or URL, for example `forge-story` or `https://perchance.org/forge-story`
- The widget pulls the generator cover image, title, and description itself, and caches the cover so it still shows offline and after a reboot
- Tap the widget to open straight into that generator

## Features

- Perchance generators in a dedicated app, no browser tab juggling
- Resumes the last generator you had open
- Home screen widgets per generator, with cached cover art
- In-app update notice when a new build is published
- File uploads and popup windows from generators work in the app

## Building

Builds run on GitHub Actions on every push to `main`. A green build publishes the APK to the `latest` release linked above.

## Credit

Made by perchancestuff, part of the forge.

Unofficial fan-made app. Not affiliated with Perchance.

## Donate

Support Forge: https://ko-fi.com/forgedonation
