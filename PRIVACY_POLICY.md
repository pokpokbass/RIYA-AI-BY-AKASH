# RIYA privacy policy

*Last updated: [date]. Developer: [developer name]. Contact: [contact email].*

## The short version

RIYA has no account, no ads, no analytics and no tracking, and the developer has no server that receives your data. Everything RIYA keeps stays on your phone. Information leaves the phone only when a feature that you switch on needs an online service that you chose, and only what that feature needs.

## Where information can go

| Service | What it is used for | What it can receive |
|---|---|---|
| **Gemini (Google)**, with your own API key | The live voice, speech, pictures, and a backup for chat | What you say in a call (as audio), your typed messages, picture descriptions, the results of phone actions (for example text that a tool read from the screen), and the things RIYA remembers about you, so she can use them |
| **Groq**, with your own API keys | Typed chat, writing your spoken sentences down (Groq voice engine), web research | The same kind of text as Gemini. Nothing is sent if you have no Groq key |
| **Google MediaPipe model storage** | A one-time download of the hand tracking model, only when you ask | Nothing about you. Camera pictures are looked at on the phone and are not recorded |
| **Web addresses you set yourself** | Guard alerts (webhook) | The alert, and a picture if you allow it. That server is yours; the developer does not see it |
| **People you set up** | The secretary and Guard alerts | The secretary answers WhatsApp messages and calls only for the contacts you choose, and sends the message it is answering to Gemini or Groq to write a reply. Guard alerts go to the number you enter as an SMS or a call |

These services have their own terms and privacy policies. Because you use your own keys, your use of them is between you and them.

## What is kept on your phone

- API keys, chats, memory, secretary log, intruder pictures and face data: locked with Android's secure storage (Keystore), on this phone only.
- Settings, daily usage counts, wallpapers and characters you added: on this phone only. Usage counts are plain numbers per day.
- Activity log: kept in memory only (the newest 500 lines), gone when RIYA is closed. It never holds keys, typed text or screen text.
- Backups: a file that you create and keep. It contains your keys and is locked with your passphrase.

You can see and delete each part in **Settings > Privacy and data**, or delete everything and start as new.

## What is never collected

- No analytics, crash reporting, advertising or tracking code.
- No account, no sign-in, no advertising ID, no location.
- Passwords typed into other apps are never read or sent.
- The camera and microphone are used only while a visible notification is shown (a call, Guard mode or hand control).
- Pictures of your face stay on the phone; the face check works without internet.

## Permissions and why

| Permission | Why |
|---|---|
| Microphone | To hear you in a call |
| Camera | For Guard mode, the face lock and hand tracking |
| Contacts | To find the person when you say "call Ali" |
| Phone and SMS | For the secretary to reject a call and send an SMS, and for Guard alerts |
| Notification access | So the secretary can see WhatsApp messages and reply to the contacts you chose |
| Accessibility | To read the screen, tap, type and scroll for you, to lock other apps you choose, and to open apps |
| Display over other apps | For the floating call button and character |
| All files access | To find a file you ask for and send it on WhatsApp |
| Unrestricted battery | So a call keeps running with the screen off |

## Children

RIYA is not meant for children under 13 [adjust to your law].

## Changes

If this policy changes, the new text is shown in the app (Settings > Privacy and data) and the date above changes.
