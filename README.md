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
