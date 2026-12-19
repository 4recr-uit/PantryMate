# Gemini recipes: Firebase setup

## What is implemented

- Real accounts use Firebase AI Logic with the Gemini Developer API. The model
  name is `gemini-3.8-flash`, in `GeminiRecipeRepo.MODEL`.
- Recipes are in English, default to **1 serving**, and support **1-12 servings**.
  **Allow extra ingredients** is on by default.
- Only shared ingredients and the signed-in user's personal, unexpired stock are
  sent. The request includes food names, quantities, units and days until expiry.
  It does not include account emails, member names, Firebase UIDs or kitchen IDs.
- Ingredients are grouped by name and compatible unit. Opaque keys connect AI
  ingredient names to the actual pantry names, including names entered in Vietnamese.
  New ingredients use the nonempty key `NEW`; that option is excluded from the
  response schema when extra ingredients are disabled.
- A structured JSON schema and local validation check quantities, units, recipe
  structure and servings. No-extra mode hides any recipe whose required quantities
  are not available. AI instructions ask for all food and seasoning ingredients;
  generated cooking instructions should still be reviewed by the user.
- Ranking and missing quantities use Kotlin. Moving missing quantities to Shopping
  reads the latest inventory and shopping list together in a Firestore transaction.
- AI is called only by **Generate recipes** or **Retry**. Opening the screen,
  changing options, receiving inventory updates and returning from details do not
  call AI. Inventory changes only recalculate the existing results locally.
- Results live in the ViewModel for the current kitchen/session. After process
  death, changing kitchen, changing options or signing out, generate recipes again.
- Demo mode uses scaled sample recipes and makes no AI request.

## 1. Verify the Firebase Android app configuration

Select the Firebase project used by PantryMate. Under **Project settings → Your
apps**, select the Android app with package **com.pantrymate**.

Download its `google-services.json` to:

```text
E:\AndroidProject\PantryMate\app\google-services.json
```

This file was absent from the current checkout when this feature was implemented.
An incremental build may still have old generated configuration; a clean build
needs the real project file. No Gemini secret key belongs in Kotlin, Gradle or
`google-services.json`.

## 2. Enable Firebase AI Logic

Open **Firebase Console → AI Logic → Get started**, choose **Gemini Developer
API**, and complete the guided API/service setup for the same project. The
workflow provisions the required access; do not paste a Gemini secret key into
the app. Check the current model list if the configured model is unavailable.

Current Firebase setup enforces App Check for AI Logic. Configure the debug
provider below before testing a local build.

## 3. Register App Check for local development

The debug build includes `firebase-appcheck-debug` and installs its provider in
`PantryMateApp` before using Firebase services. The release build instead installs
Play Integrity and does not include the debug provider.

1. In **Firebase Console → Security → App Check → Apps**, select/register the
   **com.pantrymate** Android app. If registration asks for a SHA-256 certificate
   fingerprint, get the appropriate fingerprint from Android Studio or run:

   ```powershell
   .\gradlew.bat signingReport
   ```

2. Run the **debug** app in Android Studio, sign in with a verified email, open
   Recipes and tap **Generate recipes**.
3. In **Logcat**, filter by **DebugAppCheckProvider**. The Firebase SDK logs a line
   asking you to add a debug secret/token to the Firebase Console allow list.
4. In **App Check → Apps → com.pantrymate → ⋮ → Manage debug tokens**, add that
   token with a device label, such as `Local emulator`.
5. Restart the app and try again. Register each emulator/device's token separately.
   Reinstalling or clearing app data may create a new token.
6. Under **App Check → APIs**, check that **Firebase AI Logic** is enforced.
   Keep enforcement enabled; registering the local token enables development access.

Keep debug tokens private and out of Git. The app does not hard-code a token.
Existing Firestore/Auth App Check enforcement settings need not be changed for
this feature. If those services are already enforced, their requests also need a
registered app/token.

## 4. Quotas and billing

Check the selected model's availability and the project's Gemini usage limits.
Firebase AI Logic itself has no additional service charge, but model usage follows
the selected provider's pricing. A Spark project can use eligible free quotas;
linking billing changes Gemini Developer API usage to paid pricing. Billing
budgets/alerts should not be treated as automatic spending cutoffs.

The app requests at most three recipes per explicit action, uses LOW thinking for
lower latency, and has a 120-second client timeout. **Cancel generation** stops the
client from waiting and discards late results; a request already received by the
provider may still finish and count toward usage. There are no automatic AI retries. Local button guards prevent
duplicate taps, but do not replace server-side quotas or App Check.

## 5. Release builds

Before distributing a release APK, finish **App Check → Play Integrity** setup
with the release signing certificate's SHA-256. Configure the provider for how the
app will be distributed; Firebase's default Play-recognition requirements may
reject a release APK installed outside Google Play. Follow the official guidance
for outside-Play distribution if sharing a release APK directly.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Service not ready / 403 / App Check error | AI Logic guided setup completed; correct project file; this device's debug token registered |
| 404 / unavailable model | Model availability for the selected provider; `GeminiRecipeRepo.MODEL` |
| Request limit / 429 | Project/model quota and billing status; wait before retrying |
| No recipes with extra ingredients off | There may be insufficient stock or no complete recipe that passes validation |
| Recipe lost after restarting the process | Results are session-only; generate again |

No new Firestore collections, fields or Rules changes are needed for this feature.
Build validation does not test the live model, email account, App Check or billing
configuration. Those steps remain for testing on the configured project/device.

## Official references

- [Firebase AI Logic setup](https://firebase.google.com/docs/ai-logic/get-started?platform=android)
- [JSON structured output](https://firebase.google.com/docs/ai-logic/generate-structured-output?platform=android)
- [Supported Gemini models](https://firebase.google.com/docs/ai-logic/models)
- [App Check debug provider](https://firebase.google.com/docs/app-check/android/debug-provider)
- [Play Integrity provider](https://firebase.google.com/docs/app-check/android/play-integrity-provider)
- [Pricing](https://firebase.google.com/docs/ai-logic/pricing)
