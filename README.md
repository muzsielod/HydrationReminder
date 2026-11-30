# Hydration Reminder

Android app that works out how much you should drink each day from your age, height and
weight, splits it into glasses (300 ml by default) and reminds you between 9 AM and 9 PM
(both times adjustable).

- Kotlin, no external libraries, Android 5.0+ (API 21)
- Reminders sound through the notification channel "Drink reminders"
- "I drank it" button on the notification logs a glass; reminders stop once the goal is reached

## Build without a PC

1. Create a GitHub repository and upload this zip to it (Add file > Upload files).
2. Add the file `.github/workflows/build.yml` (Add file > Create new file, paste the content).
3. The "Build APK" run starts by itself. When it turns green, open Releases and download
   `HydrationReminder.apk`.

Debug builds share one fixed signing key, so a new build installs over the old one.
