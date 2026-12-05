# CLAUDE.md: FocusGuard (personal app blocker + usage analytics)

## What this project is
A personal replacement for AppBlock, for Guillaume (and later his wife).
Two parts:
1. **Blocker**: limits or blocks apps AND websites based on simple rules.
2. **Analytics**: tracks phone usage, classifies it (distracting / neutral / productive) and produces weekly and monthly reviews with suggestions.

Target device first: **OnePlus phone, OxygenOS (Android)**. iPhone support is out of scope for now.
Distribution: personal use only, installed directly (APK via Android Studio / ADB), not the Play Store.

## Guiding principles
- **Very simple to use.** Few screens, few settings. Creating a rule should take under 30 seconds.
- **Blocking runs 100% on the phone.** It must work offline. The cloud is only for analytics and reviews.
- **Privacy first.** Only send aggregated usage (app/domain, minutes, opens per day) to the backend. Never send page content, messages or screenshots.
- **Hard to cheat, but not impossible.** Optional "strict mode" (no editing rules while a limit is active, or a 60 s wait before disabling).

## Part 1: Blocker

### Rule model
A **Rule** applies to a **Target Group** and has one or more **Conditions**.

- **Target Group**: a named set that combines apps and websites, e.g.
  - "Instagram" = app `com.instagram.android` + domains `instagram.com`, `*.instagram.com`
  - "Adult content" = a domain blocklist (import a public blocklist, updatable) + any matching apps
  - "Social" = topic group (Instagram, TikTok, Facebook, X, Reddit…)
  - Usage in the app and in the browser counts toward the **same** budget.
- **Conditions** (combinable):
  - `DAILY_BUDGET`: e.g. 5 min per day total
  - `OPEN_LIMIT`: e.g. max 3 opens per day
  - `SESSION_LIMIT`: e.g. max 10 min per session, then a cooldown (e.g. 30 min)
  - `SCHEDULE`: blocked during time windows (e.g. 22:00–07:00, or work hours Mon–Fri)
  - `ALWAYS`: always blocked (e.g. adult content)
- Budgets reset at local midnight (Europe/Amsterdam by default, use device timezone).

### Android implementation
- **Language/UI**: Kotlin, Jetpack Compose, Material 3. Min SDK 29, target the latest stable SDK.
- **Foreground app detection**: `AccessibilityService` (window state change events) as the primary source. `UsageStatsManager` as a backup and for history.
- **Browser URL detection**: the same `AccessibilityService` reads the address bar of Chrome (`com.android.chrome`, view id `url_bar`) and other common browsers (Samsung Internet, Firefox, Brave, Edge). Keep a per-browser config of address-bar view IDs.
- **Blocking action**: a full-screen block overlay (`TYPE_ACCESSIBILITY_OVERLAY`) showing why it is blocked and when it unlocks, plus a "Go home" button (`GLOBAL_ACTION_HOME`). For browsers, also navigate back.
- **Time tracking**: count foreground seconds per Target Group in a local Room database. Show a small warning 1 minute before a budget runs out.
- **Background reliability**: a foreground service with a persistent notification. Use WorkManager for daily resets and data upload.
- **Optional extra layer**: Android Private DNS with a filtering DNS (e.g. NextDNS) for adult content, as a backup to the accessibility blocking. Document this as a setting, do not implement a VPN in v1.

### OnePlus / OxygenOS specifics (important)
OxygenOS kills background apps aggressively. The onboarding must guide the user through:
1. Enabling the Accessibility Service.
2. Allowing "Restricted settings" first (Android blocks accessibility for sideloaded apps until the user allows it in App info → ⋮ → Allow restricted settings).
3. Usage access permission.
4. Battery: set to **Unrestricted** / disable battery optimization.
5. Allowing auto-launch and locking the app in Recents.
6. Notification permission (for the foreground service).
Include an "Authorization check" screen (formerly "Health check", opened from Settings → Global) that shows which permissions are missing.

## Part 2: Analytics and reviews

### On the phone
- Collect daily aggregates per app and per domain: minutes, opens, sessions, time of day.
- Simple in-app dashboard: today, this week, top 5 apps, distracting vs productive split.

### Backend (cloud)
- Keep it cheap and simple. Preferred: **Supabase** (Postgres + auth + edge functions), or an **n8n** workflow with a webhook if that is easier for Guillaume to maintain.
- Phone uploads daily aggregates once a day (WorkManager, Wi-Fi or any network).
- **Classification**: each app/domain is classified as `distracting` / `neutral` / `productive` by the Claude API the first time it is seen, stored in a lookup table, and editable by the user (the user's choice always wins).
- **Reviews**:
  - Weekly (Monday morning) and monthly (1st of the month).
  - Content: total screen time, trend vs previous period, top distracting items, time-of-day patterns, 2–3 concrete suggestions (e.g. "Instagram budget 5 → 3 min", "add a 22:00 schedule for YouTube").
  - Suggestions can be applied in one tap in the app (they create or update a Rule).
  - Delivery: in-app screen + optional email.
- Multi-user ready (Guillaume and his wife each have their own account and data), but no shared views in v1.

## Later (not v1)
- Chrome desktop extension (Manifest V3) that syncs the same rules and budgets.
- iPhone version (needs a Mac, Xcode, an Apple Developer account and Apple's Screen Time / FamilyControls APIs; usage data cannot leave the device on iOS).

## Milestones
1. **M1**: Android skeleton, onboarding, permission health check.
2. **M2**: Foreground app detection + `ALWAYS` and `SCHEDULE` blocking of apps.
3. **M3**: Chrome URL detection + combined app/website Target Groups.
4. **M4**: `DAILY_BUDGET`, `OPEN_LIMIT`, `SESSION_LIMIT` with the local database.
5. **M5**: Local analytics dashboard.
6. **M6**: Backend upload, AI classification, weekly/monthly reviews.

Status: M1 done and installed on the OnePlus (2026-11-30). M2 built 2026-11-30: rules in Room (one target group of apps + `ALWAYS` or `SCHEDULE`), pure rule engine with unit tests (`app/src/test`), block overlay from the accessibility service (re-checks every 30 s for schedules). The foreground service with persistent notification is deferred to M4 (needed for reliable time counting).
M3 built 2026-11-30: websites in target groups (Room v2 migration adds `domains`), address-bar IDs per browser in `web/Browsers.kt`, picking a known app adds its site (`web/KnownSites.kt`), block screen "App/Website blocked by FocusGuard" + rule name, "Go back" for websites. Address bar read right away (150 ms throttle + trailing read) for faster blocking.
M3 finished + M4 built 2026-11-30 (Room v3):
- Adult list: StevenBlack `alternates/porn-only/hosts` (~77k domains), downloaded on first use, stored in table `blocklist`, refreshed weekly by the service; a rule opts in with `adultList`. Private DNS / NextDNS tip is an optional card at the bottom of the setup screen.
- Limits: `DAILY_BUDGET`, `OPEN_LIMIT` (the open after the last allowed one is blocked), `SESSION_LIMIT` + cooldown (kept in prefs across restarts). Conditions combine with OR.
- Counting: `rules/VisitCounter` (pure, tested) per rule (app + websites together) and per app/website per hour, saved every 30 s in `usage_slots` (kind rule/app/web), ready for the M5 dashboard. Screen off / locked is not counted; time on the block screen is not counted. Toast 1 minute before a budget or session ends.
- The accessibility service is also a foreground service (`specialUse`) with a persistent notification.
- Fixes after phone tests: presence read from PowerManager/KeyguardManager (not broadcasts), time in ms, 10 s open gap, foreground = focused TYPE_APPLICATION window (`flagRetrieveInteractiveWindows`; OxygenOS system windows send window events that made the counter pause). Live trackers on rule cards (`service/LiveUsage`). If the focused window cannot be read, the last app is kept (window events are only a fallback when the window list is unavailable).
- Background use (2026-11-30, Guillaume's choice): audio playing (media session `STATE_PLAYING`, screen on **or off**) or a picture-in-picture window, for apps where "count background use" is on (`data/BackgroundApps.kt`: default on for YouTube, YouTube ReVanced/RVX, YouTube Music, Spotify, Audible, Pocket Casts, Podcast Addict, Deezer; off for everything else, e.g. Waze/Maps). Never counted for the app that is on screen (no double count). Stored as kinds `bg` (per app) and `rulebg` (per rule); daily budgets count screen + background, opens and sessions count the screen only. A block on a background app pauses that app's own player (`MediaController`); apps without a player are left alone. Needs "Notification access" (`service/MediaListenerService`, empty: notifications are never read), a setup step. Stats show background as a separate line and lighter column parts; "Background apps" screen to change the setting per app.
- Room v5 (2026-11-30): **keywords** per rule (`rules/Keywords.kt`, min 3 chars) matched against app package names, website host and the full address-bar text (address or search words, kept in memory only, never stored); **pause** a rule (`pausedUntil`): 5/10/30 min, 1/2 h, until tomorrow, custom; Resume button. While paused, time is still counted but nothing is blocked.
- Stats privacy (2026-11-30, `data/StatsPrivacy.kt`, prefs): long press an item in Stats → blur name (Modifier.blur, dots before Android 12), hide from stats (left out of totals/charts/list, "Hidden from stats" section to show again), delete its history (DB rows app/web/bg; the service also drops today's in-memory counts via `StatsPrivacy.deleted`). Rule budgets are never affected.
- Room v6 (2026-11-30): rule `position` (order on the Rules screen; `RuleRepository.save` keeps it, new rules go last). Long press a rule card → move up/down, duplicate (placed under the original, "(copy)"), delete (confirm). Rule cards show a state stripe + badge: On green, Paused amber, Blocking now red, Off grey/faded.
M5 built 2026-11-30 (Room v4): Stats tab (bottom bar Rules / Stats). Today / This week: screen time, opens, distracting/neutral/productive split, chart by hour or by day, top 5 with category picker. Pure logic in `stats/` (tested). Categories: user choice (table `categories`) > built-in list (`stats/Categories.kt`) > neutral; M6 adds AI classification for unknown items. Launchers and FocusGuard are left out.
Settings + Stats v2 built 2026-12-01 (Room v7: tables `targets`, `activity_log`):
- Rule badge "On" renamed "Not blocking" (still green).
- Settings screen opens from the gear icon at the top right of Rules and Stats (no extra tab). Three sections: **Rules settings** (Background apps, Private DNS tip), **Stats settings** (background-in-totals switch, screen-time targets, log of blocked / paused / hidden / blurred items, App categories), **Global settings** (Authorization check, notification switches + Android notification settings).
- App categories: every launcher app (manifest `<queries>` LAUNCHER), refreshed when apps are installed/removed (`AppCatalog.changes`). Source shown: Default (neutral, unknown) / Set automatically (built-in list, later AI) / Changed by you; "Back to automatic" removes the hand-made choice. Same `categories` table as the Stats picker, so both sides update each other at once.
- Targets (`stats/Targets.kt`, pure + tested): daily / weekly / monthly, counting all apps, distracting only, or one app. Tracking only, never block. Stats: Today view = daily targets vs today; week/month views = weekly ÷ 7 or monthly ÷ days in month (plus daily targets) vs the daily average. App targets sorted most over first. Hidden items are not counted (same as totals).
- Comparisons (`stats/Comparisons.kt`, pure + tested), like for like: today vs yesterday until the same time, week so far vs the same days last week, month so far vs the same days last month (all of last month if it is shorter). Usage is stored per hour, so the hour in progress is pro-rated on the previous day. Shown as "+25 min (+12%)", green = less, red = more. Week/month views show the daily average.
- Background use is never part of screen time (`tick()` records it only for apps not on screen). Stats show it as "45 min + 20 min background" and leave it out of totals, chart, ranking, comparisons, trends and targets unless Settings → "Add background use to totals" is on (`AppSettings`). Rule daily budgets still count screen + background (unchanged).
- Activity log (30 days): block screen starts (app, or website host, never the address-bar text), background players paused, hide/unhide, blur/unblur. Blurred names stay blurred in the log.
- Notification switches: "1 minute left" warning and "playback paused" message (service reads `AppSettings`).
- Weekly/monthly review settings wait for M6 (a note says so in Settings).
Stats navigation built 2026-12-05: chips Day / Week / Month, then arrows to browse past periods (`stats/Comparisons.kt` → `PeriodNav`, tested). Left = one period back (disabled before the first day counted), right = one step newer, "Back to now" when 2+ back. The whole page follows the period shown (totals, comparison, average, targets, chart, list, hidden items); a past period is compared in full with the one before it. The item trend card (tap an app) stays relative to today.

## Conventions
- Kotlin, MVVM, Hilt for dependency injection, Room, Coroutines/Flow.
- Keep the rule engine as pure Kotlin with unit tests (it is the core logic: test budgets, resets, schedules across midnight, combined app + web usage).
- No analytics SDKs or third-party trackers in the app.
- The UI is in English. Keep wording short and friendly.
- Before adding a new permission or dependency, explain why in the PR or commit.

## Build, sync and install (no Android Studio on this PC)
- Android Studio cannot be installed on Guillaume's computer. **Builds run on GitHub Actions** (`.github/workflows/build.yml`): every push to `main` runs unit tests, builds the debug APK and publishes it as a GitHub Release `build-<n>`. On the phone: repo → Releases → latest → tap the APK.
- No Gradle wrapper in the repo: CI installs Gradle 8.11.1 itself (`gradle/actions/setup-gradle`). Keep the AGP / Kotlin / KSP / Hilt versions in `gradle/libs.versions.toml` compatible with it.
- Signing: one stable key in repo secrets `SIGNING_KEYSTORE_B64` + `SIGNING_PASSWORD`, so each build installs over the previous one (data and permissions kept). If missing, CI creates a key and uploads it as the `signing-key` artifact for 1 day.
- `versionCode` = GitHub run number. Version name and release tag are `0.<run>` / `v0.<run>` (e.g. v0.10). **Never move to v1 until Guillaume says so.**
- Sync with GitHub through the API, **no local git** (folder stays in OneDrive, same as the Studio project). Commands (PowerShell, from the project root):
  - `.\scripts\github.ps1` - status (what differs between this folder and GitHub)
  - `.\scripts\github.ps1 push -Message "..."` - one commit with all local changes (triggers a build). Refuses if GitHub changed since the last sync.
  - `.\scripts\github.ps1 pull` - bring back changes made on GitHub (local copies saved in `.backup\`)
  - `.\scripts\github.ps1 build` - result of the last build + APK link. After a push, check it and read the failing step if it failed.
- Never run `git init` here. `.env` and everything in `.gitignore` is never uploaded.
- Windows + PowerShell 5.1: no `&&`, use `;`.

## Secrets
- All secrets live in `.env` (git-ignored; `.env.example` is the template with empty values). `.claude/settings.json` denies Claude reading `.env`.
- Never print, log, commit or paste a secret value. Never hard-code secrets in Kotlin, Gradle files or docs.
- Server-only keys (`SUPABASE_SERVICE_ROLE_KEY`, `ANTHROPIC_API_KEY`, `RESEND_API_KEY`) never go into the APK: they live in Supabase edge-function secrets. The app only gets the public `SUPABASE_URL` + `SUPABASE_ANON_KEY` (injected into `BuildConfig` from `.env` at build time).
- This folder is inside OneDrive, so `.env` is synced to the cloud. If a secret was pasted in a chat, rotate it when the work is done.
