# Study Buddy

A friendly AI study companion for Android: a chat-first tutor (Google's Gemma 4, with Gemini as backup, through a Supabase Edge Function), eight study tools, and **Focus Guard**, which tracks screen time and gently locks distracting apps.

Kotlin · Jetpack Compose · Material 3 · MVVM · Hilt · Room · DataStore · WorkManager · CameraX · Supabase (AI function, sign-in, cloud backup, downloads) · min SDK 26

> **Build status:** this project was written in an environment that could not download the Android SDK or Google's Maven repository, so `./gradlew assembleDebug` has **not been run yet**. The pure-Kotlin logic (focus rules, usage maths, planner, PIN hashing, streaks, LaTeX, dates) was compiled and its 19 unit tests pass. Please run the first build in Android Studio or with the included GitHub Actions workflow and report any errors.

---

## 1. Set up Supabase (free plan is enough)

Buddy's AI, sign-in and cloud backup run on [Supabase](https://supabase.com). The Gemini API key is stored on Supabase, never in the apps.

1. Create a project at <https://supabase.com/dashboard> (free plan). Its **project ref** is the id in `https://<ref>.supabase.co`.
2. Create a **personal access token** at <https://supabase.com/dashboard/account/tokens>.
3. Get a free **Gemini API key** at <https://aistudio.google.com/apikey>.
4. In the GitHub repo, open **Settings → Secrets and variables → Actions** and add:
   `SUPABASE_ACCESS_TOKEN`, `SUPABASE_PROJECT_REF`, `GEMINI_API_KEY`.
5. Run the **Supabase backend** workflow (Actions tab → Run workflow), then re-run **Build APK** and **Build Windows app**.

The backend workflow (`.github/workflows/supabase.yml`) creates the tables (`supabase/migrations/`), turns on guest sign-ins, stores the Gemini key and deploys the `ask-buddy` function (`supabase/functions/ask-buddy/`). It allows 300 questions per user per day (`BUDDY_DAILY_LIMIT`). Buddy answers with Gemma 4 (`gemma-4-26b-a4b-it`) and switches to Gemini 2.5 Flash when Gemma is busy; both use the same Gemini API key. To change the order, set the `BUDDY_MODELS` secret on Supabase (e.g. `gemma-4-31b-it,gemini-2.5-flash`). Optional: in Supabase → Authentication, change the email templates and the Site URL used in confirmation emails.

Without the secrets, the apps still run, but Buddy replies "Buddy isn't connected yet". The model is set in `supabase/functions/ask-buddy/index.ts` (`MODEL = "gemini-2.5-flash"`).

**Accounts and backup:** with no account the app signs in as a guest, so Buddy works right away. In **Settings → Account & backup** the learner can create an email account to back up chats, flashcards, exams and plans, and restore them on another phone or on Windows (same format, `desktop/src/shared/backup.mjs` ↔ `cloud/BackupSnapshot.kt`). App-usage and Focus Guard data are never backed up.

**Downloads:** each build also puts the APK (`StudyBuddy.apk`) and the Claude extension in the public `downloads` bucket:
`https://<ref>.supabase.co/storage/v1/object/public/downloads/StudyBuddy.apk`. The Windows .exe files (over 100 MB) stay on GitHub because Supabase's free plan allows 50 MB per file.

## 2. Build the APK

**Android Studio** (recommended): open the `StudyBuddy` folder, let Gradle sync (it downloads the SDK pieces it needs), then use **Build → Build APK(s)**.

**Command line** (needs an Android SDK; set `ANDROID_HOME` or create `local.properties` with `sdk.dir=...`):

```bash
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests
```

**GitHub Actions:** push the folder to a GitHub repo. `.github/workflows/build.yml` builds the APK and runs the tests; the APK appears under the run's **Artifacts**. Add your real `google-services.json` as a repository secret called `GOOGLE_SERVICES_JSON` to bake it in.

Versions are in `gradle/libs.versions.toml` (AGP 8.11, Kotlin 2.2, Compose BOM 2025.07). If your Android Studio is older, lower `agp` to whatever it supports.

---

## 3. What was built, phase by phase, and how to test it

### Phase 1: setup, design system, navigation, onboarding, home
- `ui/theme`: every colour token from the spec (light and dark), Lora and Inter fonts bundled (OFL), radii (cards 20, input 24, buttons 16, pills), 8dp spacing, 300ms motion.
- `ui/components`: logo tile (open book in a sage tile), bordered cards, press-scale buttons, pill chips, typing dots, settings rows, ring progress, bar chart, usage bars.
- `navigation`: one NavHost with 300ms fade and slide transitions.
- `onboarding`: 3 intro pages, then language cards (English, தமிழ், हिन्दी, Español), then name and level, then one permission per screen (Usage access, Display over other apps, Notifications), each with a button to the right settings page.
- **Home:** the top bar (menu, logo, new chat), the mint Focus Guard pill, a time-of-day greeting in Lora 30sp, a 2×2 grid of suggestion cards, and the rounded input box (+, camera, mic, send).

**Test:** do a fresh install and walk through onboarding. Pick Tamil and check that the UI switches language. Check the permission screens show "Allowed" after you come back from Settings. On the home screen, tapping a suggestion card fills the input.

### Phase 2: Gemini and Ask Buddy
- `ai/`: the Study Buddy system instruction (verbatim) plus the learner's name, level and language on every call. Replies stream word by word. Errors become friendly messages.
- `chat/`: chats are saved in Room. Gemini gives each new chat a short title ("Photosynthesis basics"). User messages are cream-grey bubbles on the right; Buddy replies have no bubble, just a book avatar, Markdown (bold, lists, headings, code) and maths turned into Unicode ($x^2$ → x², \frac, \sqrt, Greek letters).
- Quick chips: Give me a hint, Explain simpler, Give an example, Quiz me. You can also use voice input, attach a photo or PDF with +, take a photo with the CameraX camera, stop a reply mid-stream, retry after an error, and copy a reply.
- History drawer: search, New chat, Today / Yesterday / Earlier groups, long-press to delete, and links to Tools, Focus Guard, Reports and Settings.

**Test:** ask "Explain fractions" and watch the reply stream in. Try the chips. Attach a photo of a maths problem. Turn on airplane mode and check you get the "offline" card with a retry button.

### Phase 3: study tools (`tools/`)
| Tool | What to try |
|---|---|
| Problem Solver | Type or photograph a problem. Choose full step-by-step solution, or hints one at a time ("Another hint", "Show solution"). |
| Quiz Maker | Topic, difficulty and 5/10/15 questions. One question at a time, Check answer, explanation, final score ring. Results are saved. |
| Flashcards | From a topic or pasted notes. 3D flip, "Know it" / "Still learning", decks saved, "Study the ones I'm learning", reset. |
| Summariser | Paste text, pick a PDF or image, or scan a page. Gives a Summary, Key points and a Remember tip. **Make flashcards from this** opens Flashcards pre-filled. |
| Study Planner | Add exams and dates, choose free time per day, then **Make my timetable**. The timetable is built on the phone (sooner exams get more time; the day before an exam covers only that subject). Tick tasks off; daily reminder notifications. |
| Exam Prep | Subject and how many days are left. Gives important topics, a revision plan, tips and common mistakes. **Practice test** opens a quiz on that subject. |
| Writing Helper | Brainstorm, Outline, Fix grammar, Improve clarity, plus copy. |
| Study Tips | Offline tips in 4 groups, plus "Ask Buddy for more". |

### Phase 4: Focus Guard (`focusguard/`)
- `usage/`: per-app foreground time from `UsageStatsManager` events (computed on the phone), and the installed-app picker with real icons.
- `FocusRules`: the pure, unit-tested decision logic. It handles per-app limits, the optional whole-phone limit, the study-time schedule (including windows that cross midnight), breaks after continuous use, and PIN unlocks.
- `service/FocusGuardService`: a `specialUse` foreground service that checks every 3 seconds. Two minutes with the screen off counts as a natural break.
- `overlay/`: the full-screen lock using `TYPE_APPLICATION_OVERLAY`. It has a mint background, the "Focus Guard" pill, a Lora title, a countdown ring, a rotating "Break idea" card, and buttons for Open Study Buddy, Go to home screen and "Parent unlock with PIN".
- Pomodoro (25/5) with a ring and Start/Pause/Reset/Skip. Notifications still arrive if the app is closed (WorkManager), and finished sessions count as study time.
- Parent PIN: salted SHA-256 with 10,000 rounds; the PIN itself is never stored. It's needed to turn Focus Guard off, loosen limits or breaks, change the study schedule, or unlock early (15 minutes).
- `boot/BootReceiver`: restarts monitoring (and reminders) after a reboot or app update.
- `FocusGuardInfoScreen`: a plain-language explanation of each permission, for Google Play's permission review.

**Test:** turn Focus Guard on, add YouTube with a 5-minute limit, then use YouTube for 5 minutes; the lock screen should appear. Set the break to "Every 30 min" and check a break appears after 30 minutes of continuous use. Set a PIN and check that turning Focus Guard off asks for it. Reboot the phone and check the "Focus Guard is on" notification comes back.

### Phase 5: settings, weekly report, languages
- Settings exactly as in the spec: a profile card (initial avatar, "Class 8 · 5-day study streak", Edit); STUDY (Language, Level, Daily goal); APPEARANCE (Light / Dark / System segmented control); FOCUS GUARD (switch, App limits, Break reminder, Parent PIN); MORE (Study reminders, Privacy & data, About). Rows are 52dp. Privacy & data includes **Delete all my data**.
- Weekly report: rounded bars (study time in sage, screen time in warm grey) plus cards for total study, best day, streak, most-used distracting app, and time per distracting app.
- Languages: English (complete); Tamil, Hindi and Spanish for all the main screens (about 150 strings each, including the lock screen and break tips). Anything untranslated falls back to English. **Please have native speakers review the translations.**

### Phase 6: polish and tests
- Animations: 300ms screen transitions, press-scale, flip card, animated bars and rings, typing dots, fading content.
- Errors: friendly cards with retry (offline, busy, not configured, blocked), safe JSON parsing that skips bad quiz questions, file size checks, and camera permission handling.
- Accessibility: tap targets of at least 44dp, content descriptions on icon buttons, chart summary for screen readers.
- Unit tests (`app/src/test`): `FocusRulesTest`, `UsageMathTest`, `PlanGeneratorTest`, `ParsersTest`, `UtilTest`.

---

## 4. Privacy and Google Play notes
- Chats, flashcards, quizzes, plans, limits and usage data live in the on-device Room and DataStore. Usage data is never uploaded. What the learner sends to Buddy (text, and any photo or PDF they attach) goes through the Study Buddy Supabase function to Gemini. Chats, flashcards, exams and plans are uploaded only if the learner signs in and backs up.
- Play Console declarations you will need: **Usage access** (Digital wellbeing / parental control), **foreground service type `specialUse`** (the subtype text is in the manifest), and the **Display over other apps** justification. The Focus Guard info screen is your in-app prominent disclosure.
- Limitation: a determined user can still revoke permissions in Android Settings. Making it fully tamper-proof would need Device Admin or Accessibility, which is not used here.

## 5. Project structure
```
app/src/main/java/com/studybuddy/app/
  ai/            Buddy AI service (Supabase function), system prompt, error mapping
  cloud/         Supabase sign-in, cloud backup, daily backup worker
  camera/        CameraX capture dialog
  chat/          home + chat screen, history drawer, input box, voice
  core/          Room db, DataStore settings, DI, notifications, study-time tracker, workers, utils
  focusguard/    rules, usage, service, overlay, PIN, Pomodoro, boot, UI
  navigation/    routes and NavHost
  onboarding/    intro, language, profile, permission steps
  reports/       weekly report
  settings/      settings screen, languages, levels
  tools/         hub + problemsolver, quiz, flashcards, summariser, planner, examprep, writing, tips
  ui/            theme tokens and shared components
```
