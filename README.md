# BrickBack

**Bring your SBrick back to life.** A free, open-source Android app to control SBrick Bluetooth receivers, now that the original app no longer works.

*[Version française](README.fr.md)*

<img src="docs/screens/en-train.png" width="220"> <img src="docs/screens/en-outputs.png" width="220">

<img src="docs/screens/en-car.png" width="440">

<img src="docs/screens/en-edit.png" width="440">

## Why

The original app kept its profiles on a server and needed an account. The company stopped, the server stopped answering, and people lost the profiles they had made. The SBricks themselves still work perfectly.

BrickBack keeps everything on your phone. It has no account, no ads, no tracking, and not even permission to go online, so nobody can switch it off.

## What it does

- **Control boards** made of sliders, joysticks and buttons, which you move and resize with your finger, right in the app.
- **Ready-made boards**: train, car or truck, tracked vehicle, crane or excavator, four sliders.
- **Find what is plugged where**: hold an arrow, see what moves, name the output. The name then shows everywhere.
- **Several SBricks** in one model, and several outputs on one control.
- **Per output**: reverse, and maximum power (so the train stays on the track).
- **Soft start and stop** for sliders.
- **Sequences**: blinking lights, a crane routine, a station stop, once or in a loop.
- **Sounds**: steam train, whistle, departure, brakes, bell, horn, engine, siren, or your own files.
- **Gamepad** support: sticks, triggers and buttons.
- **Battery voltage** and temperature of each SBrick.
- **Share a model** as a small file. Your Bluetooth addresses are not in it.
- **Built-in guide**: tap the question mark.
- **10 languages**: English, French, Spanish, German, Dutch, Italian, Portuguese, Polish, Russian, Simplified Chinese.

A big STOP button is always there. Everything also stops when you leave the app, when a gamepad switches off, or when the connection is lost.

## Install

1. Download the `.apk` file from the **Releases** page, on your phone.
2. Open it, and allow the installation when Android asks.
3. Open the **SBrick** tab, add yours, try its outputs, then create a model.

Needs Android 6 or later with Bluetooth 4.0, and an SBrick with firmware 4.17 or later.

## What it does not do (yet)

- **Update the SBrick firmware.** The firmware files came from the original servers.
- **Bring back old profiles.** They were on those servers too.
- **Read the sensors** of the SBrick Plus. Its four outputs should work like those of a regular SBrick.
- **SBrick Light**, which is a different product.
- **iPhone and iPad.**

Please tell us which SBrick, firmware and phone you use, whether it works or not: open an *issue*.

## Other projects

[BrickController 2](https://github.com/imurvai/brickcontroller2) is an excellent choice if you mostly play with a gamepad, or if you also have other hubs.

## Build

Open the folder in Android Studio, or run `./gradlew assembleDebug`. The app uses no library. See [CONTRIBUTING.md](CONTRIBUTING.md) to help or to add a language, and [docs/PROTOCOL.md](docs/PROTOCOL.md) for the Bluetooth commands.

## Legal

Independent project, not affiliated with, or endorsed by, Vengit (SBrick) or the LEGO Group. SBrick and LEGO are trademarks of their respective owners, named here only to say what the app works with. No code, image or sound comes from the original app.

[MIT licence](LICENSE).
