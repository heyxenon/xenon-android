# Google Play declarations for the play build

What Play Console asks for the `play` flavor (`dev.xenon.play`, phone and watch), and what each demo video must show. `android/check-play.sh` fails CI if a permission or foreground service type not listed here comes back into a play manifest.

The app id is `dev.xenon.play` for the phone and the watch; Play fixes it at the first upload. The link scheme is `xenon-play` and the plugin signal is `dev.xenon.play.SIGNAL`. Nothing else in the app carries the id: there is no FileProvider, account type or content authority.

## What the play build leaves out

- Reading and pressing on this phone's own screen (no accessibility service). Another of the person's devices types and taps on it as its Bluetooth keyboard.
- All files access. The person picks folders once in Android's folder picker (read only); files sent to the phone land in Download/xenon; "send my photo" opens the photo picker from a notice.
- The ringing screen over the lock screen. Ring plays the alarm sound with a heads-up notice; tapping it opens the ringing screen.
- Updates from outside the store, the battery and package permissions, and usage counts.

## Foreground service types

Every type is held by one service, `Running`, which shows an ongoing notice with Stop. Only the person starts it (turning xenon on, or after a restart once they did). Each video: a phone recording, with the notice shown.

### Phone: connectedDevice

- Task: "Keeps this phone connected to the user's other devices over their private network and Bluetooth, so they can use it from their laptop, watch or another phone: send files, ask the assistant on this phone, and type on a paired device as its Bluetooth keyboard."
- If deferred: "The user's other devices lose this phone: files they send fail, and a Bluetooth keyboard link to another device drops mid-use."
- Video: turn xenon on, the ongoing notice; from a second device, send a file that arrives on the phone; on the phone, link to a paired device as its keyboard and type; press Stop in the notice.

### Phone: mediaProjection

- Task: "Shows this phone's screen to another of the user's own devices, only after the user starts it and accepts Android's screen capture prompt. It stops when the user presses Stop."
- If deferred: "The screen the user chose to share freezes or stops on their other device."
- Video: press Show this screen, Android's capture prompt, the screen appearing on the other device, Stop.

### Phone: microphone

- Task: "Listens while the user talks to the assistant, and for “Hey xenon” if the user turns it on (off by default). The wake word is heard on the phone."
- If deferred: "A spoken request is cut off, and “Hey xenon” stops working."
- Video: turn on Wake with “Hey xenon”, the “Listening for “Hey xenon”” notice, say it and get a spoken answer, turn it off.

### Watch: connectedDevice

- Task: "Keeps the watch connected to the user's other devices over their private network, so they can ask the assistant from the watch and reach their phone and computers."
- If deferred: "Requests from the watch fail until it is opened again."
- Video: the watch app on, its notice, a request from the watch answered by another device, Stop.

### Watch: microphone

- Task: "Listens while the user talks to the assistant on the watch, only while a conversation they started is open."
- If deferred: "A spoken request on the watch is cut off."
- Video: start talking on the watch, the notice, the spoken answer, the end of the conversation.

Not used on Play: specialUse, remoteMessaging, dataSync, camera, location, mediaPlayback, phoneCall, health.

## Location all the time (ACCESS_BACKGROUND_LOCATION)

Not in the play build yet: its manifest removes the permission and `PLACE_PLUGINS` is false. To apply, drop both and use the notes below.

- Feature: place plugins, which act when the user arrives at or leaves a place they chose ("remind me to buy milk when I get to the shop").
- Why in use is not enough: "The plugin must act when the user arrives, which is when xenon is closed and the phone is in their pocket."
- Asked only when a plugin waits for a place, after this disclosure: "xenon collects location data to enable place plugins, which act when you arrive at or leave a place, even when the app is closed or not in use. Your location stays on this phone unless you ask the assistant."
- Video (under 30 s): ask xenon for a place plugin, turn it on, the disclosure, Android's prompt with "Allow all the time", then the plugin's notice firing on arrival.

## Health apps (watch: heart_rate and steps)

Not in the play build yet: the watch's play manifest removes these permissions and `HEALTH_SENSORS` is false. To apply, drop both and use the notes below.

- Permissions: `BODY_SENSORS` (Wear OS 5 and older), `health.READ_HEART_RATE` (Wear OS 6), `ACTIVITY_RECOGNITION`. Nothing in the background.
- Health apps declaration: tick the activity and fitness feature (steps) and the heart rate one; describe it as "The watch reads the heart rate or step counter once, only when the user asks the assistant, and tells them the number. The reading is not stored or used for anything else."
- Health Connect declaration for `health.READ_HEART_RATE`: the same text; xenon reads the watch's sensor only and nothing from Health Connect's data store.
- Data safety: Health and fitness, heart rate and steps, collected for app functionality, optional; shared only with the AI service the user chose when they ask.

## Other forms

- Full-screen intent: not declared; the play build doesn't request it.
- Exact alarms: `SCHEDULE_EXACT_ALARM`, which the user grants; no `USE_EXACT_ALARM`.
- Notification access, Do Not Disturb: no form; xenon explains each in the app before Android's settings screen.
- Photos and videos: no `READ_MEDIA_*` at launch. If added later, the Photo and video permissions declaration and an in-app disclosure come with it.
- All files access: not requested.
