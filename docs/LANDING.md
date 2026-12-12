# Android Backstage

Use supported Android apps on a private display while you use the main screen.
Android shares app sessions, audio and the clipboard. Some apps require the main screen.

## Setup

1. Install Backstage on Android 11 or later.
2. Connect to Wi-Fi.
3. Follow the Wireless debugging steps in the app.
4. For hosted access, sign in and approve each assistant.
5. Check the phone name before you start a task.

Most actions require an unlocked phone by default. In Settings, you can allow work while the screen is off.
Some apps still need an unlock. If Android stops the connection, open Backstage to reconnect.

## Hosted plans

| Limit | Personal | Pro | Team |
| --- | --- | --- | --- |
| Phones | 1 | 5 | 25 |
| Assistants | 1 | 50 | 200 |
| Private screens | 1 | 20 | 50 |
| Daily actions | 500 | 10,000 | 50,000 |
| File size | 15 MiB | 128 MiB | 128 MiB |
| Recording and webhooks | No | Yes | Yes |

New accounts start with a seven-day Pro trial. The account then switches to Personal for free.
The hosted service does not currently sell Pro or Team subscriptions. Device memory and app limits can reduce the number of simultaneous screens.

## Access

The hosted gateway can read the commands, results and files that an assistant requests.
The local bridge keeps the phone link on your computer. Your assistant provider receives the tool results.
See [data handling](PRIVACY-BOUNDARY.md) and [self-hosted setup](SETUP.md).

Use Blocked apps to restrict direct access. Shared content can still appear in other apps.
Keep command-line access off unless you trust all connected assistants with system commands.
