# Talking to an SBrick

What BrickBack uses of SBrick protocol 17. Learned from two MIT/open projects, [node-sbrick-protocol](https://github.com/zkiiito/node-sbrick-protocol) and [sbrick.js](https://github.com/360fun/sbrick.js); thanks to their authors.

| | UUID |
|---|---|
| Remote control service | `4dc591b0-857c-41de-b5f1-15abda665b0c` |
| Remote control characteristic | `02b8cbcc-0e25-4bda-8790-a15f53e6010f` |

An SBrick is recognised by the company identifier `0x0198` in its advertisements, or by its name.

| Command | Bytes | Notes |
|---|---|---|
| Drive | `01` then (port, direction, power) | port 0–3, direction 0/1, power 0–255. The triplet can be repeated for several ports. |
| Log in | `05 00` + first 8 bytes of MD5(password) | Only when an owner password was set. |
| Measure | `0F 08` or `0F 09`, then read the characteristic | `08`: volts = value × 0.83875 / 2047. `09`: °C = value / 118.85795 − 160. Little-endian. |

Ports: 0 top left, 1 bottom left, 2 top right, 3 bottom right.

**Watchdog.** The SBrick cuts its outputs after about 0.5 s without a command. BrickBack repeats the state of the four ports every 200 ms.

**Confirmed on real hardware:** the four-ports-in-one drive command and the keep-alive, with a first train-only version of this app. Measurements, log in and the SBrick Plus still need confirmation: reports are welcome.
