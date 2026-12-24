# Notes for the Google Play "Data safety" form

**This is a starting point, not legal advice.** Google changes these forms and rules; read the current help pages in the Play Console and check each answer yourself.

## Which edition

Publish only the **Lite** edition on Google Play (built in Version 11 of the plan). The Full edition uses Accessibility to control other apps, reads notifications, sends SMS, reads the call log and answers calls. Google restricts these, and an app that does them is likely to be rejected. Keep Full for your own website or GitHub release.

## Answers to prepare (Lite, with the online AI features)

| Question | Suggested answer | Why |
|---|---|---|
| Does the developer collect user data? | No | The developer has no server and receives nothing |
| Is data shared with third parties? | Check the current definition. The text, audio and pictures you send to Gemini and Groq with the user's own keys go to those services | Be careful and honest: if in doubt, declare it |
| Data types touched by features | Audio (voice), text messages (chat), photos (AI pictures, optional) | Sent only when the user uses the feature |
| Purpose | App functionality | |
| Is it optional? | Yes | The user adds the key and chooses to use it |
| Encrypted in transit? | Yes | HTTPS / secure WebSocket |
| Can users request deletion? | Data stays on the phone; Settings > Privacy and data deletes it | |

## Also needed

- A web page with the privacy policy (host `docs/PRIVACY_POLICY.md`) and its link in `AppInfo.PRIVACY_POLICY_URL`.
- The in-app text is in Settings > Privacy and data, and a first-run notice.
- Declare any permission that Play restricts. After Version 11 the Lite edition removes the restricted ones.
