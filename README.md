# Hydration Reminder

A small native Android app that estimates a daily water-drinking target from age, height and weight, divides it into glasses (300 ml by default), and schedules reminders during a configurable daily window.

- Kotlin, with no third-party runtime libraries
- Android 5.0+ (minimum API 21)
- Notification channel: **Drink reminders**
- The notification's **I drank it** action records a glass
- Remaining reminders are skipped once the target is reached; the schedule resumes the next day

## Build with GitHub Actions

The workflow in [\`.github/workflows/build.yml\`](.github/workflows/build.yml) runs automatically for pull requests targeting \`main\` and pushes to \`main\`. It uses JDK 17, Gradle 8.7 and Android SDK 34, then runs the unit-test task and builds the debug APK.

To start a build manually, open **Actions → Android CI → Run workflow**.

After a successful run:

1. Open the workflow run in **Actions**.
2. Download the **HydrationReminder-apk** artifact.
3. On pushes to \`main\`, the workflow also publishes the APK in a GitHub Release named \`build-N\`.

Pull-request builds validate the app and upload an artifact; they do not publish releases.

## Build locally

Install JDK 17, Android SDK platform 34, Android build-tools 34.0.0 and Gradle 8.7. Then run:

\`\`\`bash
gradle assembleDebug
\`\`\`

The APK is written to:

\`\`\`
app/build/outputs/apk/debug/app-debug.apk
\`\`\`

## Signing note

The repository includes a fixed **debug-only** keystore so personal debug APK builds can be installed as updates over earlier builds. It is not a production signing key and must not be used to publish a production release.

## Disclaimer

**Development status and validation.** Hydration Reminder is an experimental utility, not a clinically validated hydration assessment or medical device. Its estimated daily target is a simplified calculation based on user-entered age, height, and weight. It does not account for all individual circumstances, medications, medical conditions, activity, climate, diet, pregnancy, or clinician-directed fluid restrictions. Reminder delivery also depends on Android notification, battery, and background-execution behaviour and is not guaranteed.

**Health and device safety.** This app does not provide medical advice, diagnosis, or treatment. Do not use its estimate as a prescription or as a substitute for advice from a qualified healthcare professional. Individual fluid needs differ, and more water is not always safer. People with medical conditions or prescribed fluid limits should follow their clinician's guidance. Check notification permissions and schedules rather than assuming a reminder will arrive.

**No warranty or liability.** This software is provided “AS IS”, without warranties or guarantees of any kind. To the fullest extent permitted by applicable law, the author and contributors disclaim responsibility and liability for loss or damage arising from installation, use, misuse, failure, inaccurate estimates, missed notifications, or inability to operate, including health effects, device damage, data loss, or damage to other products. Nothing in this notice excludes liability that cannot lawfully be excluded.

**Reuse and licensing.** Reuse, modification, and redistribution must comply with the repository's `LICENSE` and all applicable third-party licenses and notices. Retain required copyright and attribution notices; public availability does not waive license obligations.

## License

Original project-authored source code and materials are licensed under **GNU GPL-2.0-or-later**; see `LICENSE`. Third-party dependencies and files carrying their own license or attribution notices remain under their respective terms.
