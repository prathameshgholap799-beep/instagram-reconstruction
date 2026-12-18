# Pulse — Firebase-backed Android social app

Pulse (`com.pulse.app`) is a Kotlin/Jetpack Compose social app for sharing photos and short videos. The original clean-room demo (in-memory sample data) has been replaced with a production-style architecture backed by the user's own Firebase project:

- **Firebase Authentication** — email/password registration and sign-in, session restore, secure sign-out.
- **Cloud Firestore** — profiles, posts, likes, comments/replies, follows, stories, notifications, chats/messages, search, and private-account visibility.
- **Cloud Storage** — post images/videos, story images/videos, and profile photos with per-user paths.
- **Cloud Functions for Firebase (v2)** — server-authoritative callables for privileged mutations/counters/privacy checks, plus a Firestore trigger that sends FCM push notifications for in-app activity notifications.
- **Firestore + Storage Security Rules** — default-deny, defense-in-depth validation on every collection and storage path, privacy-gated reads, and no direct client writes to server-managed data.

The app uses original "Pulse" branding and procedural gradient artwork. No Instagram logos, assets, private APIs, credentials, or copied content are included. There are no hardcoded users/posts and no demo/mock data paths in the production code.

---

## 1. Current architecture

```
app/src/main/java/com/pulse/app/
  MainActivity.kt                 Compose entry point; notification permission launcher
  PulseApplication.kt             Coil ImageLoader (incl. video frames), FCM notification channel
  PulseViewModel.kt               ViewModel wrapper over the repository (non-suspend + suspend actions)
  model/Models.kt                 Domain models + SocialState (auth, users, posts, comments,
                                  stories, activity, chats/messages, settings, upload status)
  data/SocialRepository.kt        Repository interface (abstraction/swap point) + state keys
  data/FirebaseSocialRepository.kt Real Firebase Auth/Firestore/Storage/Functions/Messaging client
  notifications/PulseMessagingService.kt  FCM service (server-side token registration / foreground notification)
  ui/PulseApp.kt                  Theme root, auth gating, bottom navigation, detail back stack, Snackbar
  ui/theme/Theme.kt               Light/dark Material 3 palette and typography
  ui/components/                  Coil Avatar, VerifiedBadge, TopBar, EmptyState, media/video player,
                                  FollowButton, UserListRow, UploadProgressRow, section loading/error
  ui/screens/                     Auth, Home, Explore, Create, Reels, Profile, Connections, PostDetail,
                                  Activity, DirectScreens (inbox + chat), Settings/EditProfile,
                                  StoryViewer
app/src/test/java/com/pulse/app/
  ModelsAndStateTest.kt, ValidatorsTest.kt, TimeFormatTest.kt   JVM unit tests
functions/
  index.js                        Cloud Functions v2 callables + sendActivityPush trigger
  package.json                    Node.js 22, firebase-admin, firebase-functions
firestore.rules                   Firestore Security Rules (default deny)
storage.rules                     Cloud Storage Security Rules (default deny, cross-service privacy checks)
firebase.json                     Firebase CLI config (Firestore, Storage, Functions, emulators)
firestore.indexes.json            Index config (single-field indexes only; no composites required)
rules-tests/                      Automated Security Rules and Cloud Functions emulator tests
```

State flows unidirectionally: UI calls `PulseViewModel` → `SocialRepository` (`FirebaseSocialRepository`) → Firebase SDKs/Cloud Functions → `StateFlow<SocialState>` → Compose UI. UI screens never talk to Firebase directly. Privileged/security-sensitive mutations (profiles/usernames, privacy settings, follows, likes/comments, post deletion, explore/reels listing, chat metadata/messaging, push-token registry) go through Cloud Functions.

### Firestore data model

| Path | Purpose | Key fields |
| --- | --- | --- |
| `users/{uid}` | Profile + settings (server-managed writes) | `username`, `usernameLower`, `displayName`, `displayNameLower`, `bio`, `avatarUrl`, `privateAccount`, `activityNotifications`, `darkTheme`, `isVerified`, `createdAt`, `updatedAt` |
| `users/{uid}/tokens/{fcmToken}` | Legacy token path; server-only | `platform`, `updatedAt` |
| `users/{uid}/likes/{postId}` | Posts liked by user (server-managed) | `createdAt` |
| `users/{uid}/saved/{postId}` | Posts saved by user (owner-only writes) | `postId`, `savedAt` |
| `users/{uid}/notifications/{id}` | In-app activity inbox (server-created) | `actorId`, `type` (`like`/`comment`/`follow`/`follow_request`/`mention`), `text`, `read`, `handled`, optional `postId`/`commentId`, `createdAt` |
| `usernames/{username}` | Case-insensitive username reservation; server-only | `uid`, `username`, `createdAt` |
| `deviceTokens/{token}` | Server-only FCM token registry | `uid`, `platform`, `updatedAt` |
| `rateLimits/{hash}` | Server-only notification throttle/deduplication records | `expiresAt`, `updatedAt` |
| `posts/{postId}` | Photo/video posts | `authorId`, `mediaUrl`, `mediaType` (`image`/`video`), `caption`, optional `location`, `visibility` (`public`/`private`), `likeCount`, `commentCount`, latest-comment preview fields, `createdAt`, `updatedAt` |
| `posts/{postId}/likes/{uid}` | Post like markers; server-only writes | `createdAt` |
| `posts/{postId}/comments/{id}` | Comments + replies (`parentId`); server-only writes | `authorId`, `text`, optional `parentId`, `createdAt` |
| `follows/{followerId}_{followingId}` | Follow graph / pending requests; server-only writes | `followerId`, `followingId`, `status` (`accepted`/`pending`), `createdAt` |
| `stories/{storyId}` | 24-hour stories (client filters to last 24h) | `userId`, `mediaUrl`, `mediaType`, `caption`, `viewers` (uids), `createdAt` |
| `chats/{chatId}` | Direct conversation (`chatId` = sorted uids joined by `_`); server-managed writes | `participants` (2 uids), `unread` (map uid→count), `lastMessage`, `lastSenderId`, `updatedAt` |
| `chats/{chatId}/messages/{id}` | Direct messages; server-only writes | `senderId`, `text`, `createdAt` |

Storage paths:

| Path | Allowed content | Limit | Read policy |
| --- | --- | --- | --- |
| `avatars/{uid}/{file}` | `image/*` | 15 MB | Any signed-in user |
| `posts/{uid}/{file}` | `image/*` | 15 MB | Owner, public account, or accepted follower (author doc lookup) |
| `posts/{uid}/{file}` | `video/*` | 100 MB | Same as above |
| `stories/{uid}/{file}` | `image/*` | 15 MB | Same as above |
| `stories/{uid}/{file}` | `video/*` | 60 MB | Same as above |

---

## 2. Features

- **Auth**: sign up (display name, username, email, password validation; profile and username reservation created atomically by `registerProfile`; failed signup cleans up the Auth user), sign in, persisted session restore, sign out (unregisters push tokens and calls `deleteToken()`), friendly auth errors.
- **Home**: real feed from followed/own accounts, stories tray (24h, add story, full-screen story viewer with seen tracking, delete own story), upload progress, post cards with like/unlike, save/unsave, comments sheet with replies + delete, edit caption, delete post, share sheet, activity/messages badges, pull-to-refresh, loading/empty/error states.
- **Explore / Search**: real user search by username and display name, follow/unfollow, public discover grid (IDs from `getExplorePostIds`, filtering out stale public visibility on private accounts), open profiles/posts.
- **Create**: system photo/video picker, preview, caption/location validation, upload progress, publish to Firestore + Storage with cleanup on failure and privacy-matching visibility.
- **Reels**: vertical pager of real video posts (privacy-filtered IDs from `getExplorePostIds`) with ExoPlayer playback, like/save/share/comments, follow, empty/loading/error states.
- **Profile**: real avatar/username/display name/bio, followers/following counts and lists from `getConnections` (privacy-gated), Posts/Reels/Saved tabs, follow/unfollow or pending request state, message button, private-account lock state, edit profile (display name, bio, username via `updateProfile`, avatar upload), settings, connections lists.
- **Post detail**: full media, like/save/share, comments + replies, delete comments (author or post owner via `deleteComment`), edit caption (author-only) and delete post for the author (`deletePost`).
- **Follow requests**: private accounts produce `pending` follows via `toggleFollow`; requests appear in Activity with Accept/Decline via `respondFollowRequest` (recipient-only path derived from caller auth UID); accepting updates the graph and notifies the requester.
- **Activity**: real notifications (likes, comments, follows, follow requests, mentions) created only by server callables with recipient preference checks and throttling; per-item read, mark-all-read, accept/decline, navigation to post/profile.
- **Messages**: real direct conversations keyed by deterministic participant pair (`getOrCreateChat`, `sendMessage`, `markChatRead`), inbox with unread counts, chat thread with send and mark-read.
- **Settings**: private account (server flips privacy and reconciles all author posts' visibility via `updateSettings`), activity notifications preference, dark theme, sign out.
- **Privacy**: private accounts require accepted follow before viewing their posts/stories/media/connections; enforced by Firestore rules, Storage rules (cross-service author/follow lookup), Cloud Functions, and client queries. Rules read the author's *current* privacy flag so stale per-post visibility cannot leak private content.
- **UI/UX**: original Pulse branding, light + dark themes, Material 3, Coil image/video loading, Media3 video playback, responsive layouts, loading/empty/error states, snackbars for action results.

---

## 3. Security Rules and Cloud Functions

### Firestore (`firestore.rules`)

- **Default deny** for anything not explicitly matched (`match /{document=**}`).
- **Auth required** for all app data reads.
- **Usernames (`usernames/{username}`)** are entirely server-only (read/write denied to clients); managed atomically by `registerProfile`/`updateProfile`.
- **Profiles (`users/{uid}`)**:
  - Signed-in clients can read profile docs (search/activity/display), but all direct create/update/delete are denied. Profile and settings mutations go through Cloud Functions. `isVerified` is never client-writable.
  - `users/{uid}/likes`: owner-only reads, no client writes.
  - `users/{uid}/saved`: owner-only reads/writes.
  - `users/{uid}/notifications`: owner-only read/delete; create is denied to all clients; updates are limited to boolean `read`/`handled` only.
  - `users/{uid}/tokens`: entirely server-only (legacy path).
- **Device tokens and throttles**: `deviceTokens/{token}` and `rateLimits/{key}` are entirely server-only.
- **Follows (`follows/{followerId}_{followingId}`)**:
  - Reads only by the follower or following participant (list queries match the participant constraint).
  - All client creates/updates/deletes denied; `toggleFollow` and `respondFollowRequest` callables enforce privacy status, self-follow denial, and recipient-only acceptance.
- **Posts (`posts/{postId}`)**:
  - `get` allowed only when author doc exists and caller is owner, accepted follower, or the author is currently public and post visibility is `public`.
  - `list` requires `authorId` to be present in the query/rule evaluation and author is owner, currently public, or accepted follower; unconstrained list queries fail closed.
  - Author-only create with validated keys/types; counters must start at `0`; `visibility` must match the author's current `privateAccount` setting.
  - Author-only update restricted to `caption`, `location`, and `updatedAt`; author, media, visibility, counters, and latest-comment previews cannot be changed by clients.
  - Delete is denied to clients; deletion goes through `deletePost` (author-only, cleans subcollections and related markers).
  - `likes` and `comments` reads require access to the parent post (non-existent/unreadable post fails closed); all client like/comment writes are denied and go through `toggleLike`/`createComment`/`deleteComment`.
- **Stories (`stories/{storyId}`)**:
  - Reads require owner, public author, or accepted follower (author privacy lookup); list rules require `userId` in the query and enforce the same privacy check.
  - Owner-only create with validated fields and empty `viewers`; owner-only delete.
  - Updates may only touch `viewers`, preserve existing entries, and append at most the caller's own UID once (story-access checked).
- **Chats/messages**:
  - Chat docs readable only by participants (list requires participant constraint).
  - Messages readable only by participants of the parent chat.
  - All client chat/message creates/updates/deletes denied; handled by `getOrCreateChat`, `sendMessage`, and `markChatRead` with deterministic chat IDs and server-managed unread/last-message metadata.

### Storage (`storage.rules`)

- All paths require Firebase Auth.
- **Avatars**: signed-in read; owner-only writes/deletes; `image/*` only; 15 MB max.
- **Posts/stories media**: reads require an existing author profile doc and caller is owner, author is public, or caller is an accepted follower (rules perform cross-service Firestore lookups, failing closed when the author is missing).
- Owner-only writes/deletes with content-type and size limits (post image 15 MB, post video 100 MB, story image 15 MB, story video 60 MB).
- Everything else denied.

### Cloud Functions (`functions/index.js`)

All callables require Firebase Auth and validate typed/bounded inputs. Privileged state changes use Admin SDK access inside transactions/batches:

- **Profiles/settings**: `registerProfile` (atomic username reservation + profile, duplicate rejection, server-forced defaults), `updateProfile` (atomic username rename/old reservation cleanup, duplicate rejection), `updateSettings` (Boolean validation; switches privacy and reconciles every author post in paginated batches—no 500-doc cap—using ordered checkpoints).
- **Likes/comments/posts**: `toggleLike` (transactional marker/counter/user-likes updates, parent privacy check, notifies once), `createComment` (parent post/privacy check, reply parent check, counter/latest preview update), `deleteComment` (comment author or post author only; deletes replies and recomputes count/latest preview), `deletePost` (author-only; deletes post, comments, likes, mirrored user-likes markers), `getExplorePostIds` (server filters `visibility == public` candidates against current author `privateAccount`, so stale public posts from private accounts are hidden).
- **Follows/connections**: `toggleFollow` (self-follow denial, public=accepted/private=pending via transaction), `respondFollowRequest` (only the request recipient's derived edge can transition pending→accepted/declined; non-recipient/no pending is stale no-op, never accepts), `getConnections` (privacy-gated counts/followers/following from accepted edges only).
- **Chats**: `getOrCreateChat` (deterministic `sortedUidA_sortedUidB`, participant validation), `sendMessage` (validates chat ID/participants, message bounds, updates unread/last metadata), `markChatRead` (participant-only, clears own unread, preserves peer unread).
- **Push tokens**: `registerPushToken` (server-only token registry, transfers ownership from prior UID and removes legacy token path), `unregisterPushToken` (owner-scoped removal, no-op/false for non-owner).
- **Activity notifications**: created only by trusted callables (`createActivityNotification`): skips self-notifications, invalid types, missing recipients, and recipients with `activityNotifications == false`; deduplicates/throttles via server-only `rateLimits` docs keyed by recipient/actor/type/target.
- **Push trigger**: `sendActivityPush` (`onDocumentCreated("users/{userId}/notifications/{notificationId}")`) validates the notification and recipient preference, deletes invalid/disabled notification docs, looks up `deviceTokens` by recipient UID, sends multicast FCM on channel `pulse_activity`, and prunes stale token docs. No credentials are shipped in the app.

---

## 4. Firebase setup (required before connecting a real backend)

The app will **not** connect to a backend without your real `app/google-services.json`. Do not commit real credentials.

1. **Create/select your Firebase project** at <https://console.firebase.google.com>.
2. **Add an Android app** with package name **`com.pulse.app`** (required by `applicationId`/`namespace` in `app/build.gradle.kts`).
3. Download the generated **`google-services.json`** and place it at:

   ```
   app/google-services.json
   ```

   The JSON must contain the Android client entry for `package_name: "com.pulse.app"`.
4. Enable **Authentication → Sign-in method → Email/Password**.
5. Create the **Cloud Firestore** database (production mode; choose a region close to you).
6. Enable **Storage** (Firebase console → Storage → Get started). Note the default bucket; the app uses the bucket from `google-services.json`.
7. Enable **Cloud Messaging** (enabled automatically for Android apps). No server key or VAPID key is needed for Android FCM token registration; keep `POST_NOTIFICATIONS` permission granted on Android 13+.
8. **Upgrade to the Blaze pay-as-you-go plan**. Cloud Storage requires Blaze for new projects, and Cloud Functions always requires Blaze. Usage at small scale falls within the free tier.
9. **Deploy rules, Storage rules, indexes, and Cloud Functions only when you explicitly approve deployment.** From this project directory:

   ```powershell
   npx --yes firebase-tools@14.26.0 login
   npx --yes firebase-tools@14.26.0 use <your-firebase-project-id>
   npx --yes firebase-tools@14.26.0 deploy --only firestore:rules,firestore:indexes,storage,functions
   ```

   The functions deployment installs `firebase-admin` and `firebase-functions` in the cloud; `functions/node_modules` is not committed.
10. **Verify in the Firebase console**:
    - Authentication → Users shows accounts created from the app.
    - Firestore has `users`, `usernames`, `deviceTokens`, `posts`, `follows`, `stories`, `chats` collections populated after use.
    - Storage has `avatars/{uid}/...`, `posts/{uid}/...`, `stories/{uid}/...`.
    - Rules tabs show the deployed rules (not "Allow read, write: if true" test mode).
    - Functions shows the callables and `sendActivityPush` trigger deployed.

### Notes on building without your config

The Gradle `google-services` plugin fails with `File google-services.json is missing` until you place the real file. Do not commit or share the config. No Firebase deployment has been performed from this workspace.

---

## 5. Build, test, and run

Prerequisites: JDK 17, Android SDK (platform 37, build-tools 36.0.0), Android device/emulator (API 28+). `local.properties` points at the local SDK; update `sdk.dir` on another machine.

After placing the real `app/google-services.json`:

```powershell
# Compile + JVM unit tests + debug APK
.\gradlew.bat :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug --console=plain

# Install and launch on a connected device/emulator
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.pulse.app/.MainActivity
```

Debug APK output: `app\build\outputs\apk\debug\app-debug.apk`.

### Security Rules tests (local emulators, no real Firebase project needed)

`rules-tests/` contains automated Firestore + Storage Security Rules tests using `@firebase/rules-unit-testing` against the local Firebase Emulator Suite (project id `demo-pulse`). It uses `firebase-tools@14.26.0` as a local dev dependency so JDK 17 is sufficient.

```powershell
cd rules-tests
npm install
npm test
```

These cover default deny, server-only collections, user profile/settings write denial, notification immutability/creation denial, follow read/write constraints, post privacy list/get/create/update/delete rules, like/comment direct-write denial and parent access checks, story privacy/viewer append-only behavior, chat/message participant reads and write denial, storage ownership/type/size limits, and cross-service private media failure cases.

### Cloud Functions tests (local emulators)

`rules-tests/functions.test.js` exercises the callables and trigger through the Functions, Auth, and Firestore emulators:

```powershell
cd rules-tests
npm install # once
npm run test:functions
```

If emulator ports are already in use, stop any running `firebase emulators:exec` session first.

---

## 6. Verification status

What was actually verified in this workspace (no Firebase deployment performed):

- **Gradle build**: `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:assembleDebug` all succeeded.
- **Android JVM unit tests**: 13/13 passed (`ModelsAndStateTest` 4, `ValidatorsTest` 8, `TimeFormatTest` 1).
- **Firestore + Storage Security Rules emulator tests**: **45/45 passed** (`npm test` in `rules-tests`: 35 Firestore tests + 10 Storage tests), including negative security tests for every remediated P0 area (privacy reads, stale visibility, direct privileged writes, forged notifications, server-only tokens/throttles, story viewer append-only, chat write denial, cross-service media privacy and fail-closed missing authors).
- **Cloud Functions emulator tests**: **16/16 passed** (`npm run test:functions` in `rules-tests`), covering atomic registration/rename/rollback behavior, >500-post settings reconciliation, stale-private explore filtering, transactional likes/comments/parent validation, notification preferences and throttling, trigger deletion of invalid/disabled notifications, follow privacy/request controls, privacy-gated connection lists, deterministic chats/unread/mark-read, and push-token ownership transfer/unregistration.
- **Cloud Functions syntax**: `node --check functions/index.js` passes; function dependencies install cleanly.

**Not yet verified (requires explicit deployment approval plus a real Firebase project/device):**

- Live deployment of Security Rules, Storage rules, indexes, and Cloud Functions; live Firebase runtime flows.
- End-to-end real-device flows (auth, uploads, feed/explore/reels, profiles, follow requests, activity, chat, settings).
- Actual FCM push delivery via `sendActivityPush` and notification tap behavior on device.

Recommended real-device QA checklist after deployment:

1. Sign up two accounts (different usernames) and confirm duplicate username rejection and rollback/cleanup behavior.
2. Edit profile display name/bio/username and upload an avatar; verify duplicate rename is rejected cleanly.
3. Publish an image post and a video post; verify feed, explore grid, reel playback, and upload progress.
4. Like/unlike, save/unsave, comment, reply, delete comment (author and post owner), edit caption, delete post.
5. Follow/unfollow public account; toggle private account on second account and verify pending request → Accept/Decline, private post/story/media/connection visibility, and settings reconciliation of older posts.
6. Search users by username and display name; open profiles; check followers/following lists.
7. Activity notifications appear for likes/comments/follows; mark read; FCM push arrives when app is backgrounded (after granting notification permission); notifications respect the activity preference.
8. Send/receive direct messages; unread counts clear on open; non-participant access is denied.
9. Toggle dark theme and private account in Settings; sign out and sign back in; confirm session persists across app restart and push tokens are unregistered/deleted.
10. Re-run rules/function emulator suites locally and consider console Rules Playground spot checks against the real project.

---

## 7. Known limitations

- Feeds, explore, reels, search, activity, and chats use one-shot reads/refreshes rather than realtime snapshot listeners; pull-to-refresh and post-action refreshes update data. This keeps query/index requirements simple and avoids persistent listener costs.
- `getExplorePostIds` inspects a bounded candidate window of recent public-visibility posts (120 for explore, 300 for reels) before filtering by current author privacy and capping results; very large catalogs may not surface older posts until refreshed.
- Settings privacy changes update the author profile and reconcile posts via multiple commits rather than one global transaction. Read rules always check the author's current `privateAccount`, so intermediate states do not expose private content; if a callable fails midway, re-running it reconciles remaining posts.
- Stories are queried and filtered to the last 24 hours client-side; expired story media is not automatically deleted by a scheduled function.
- Expired or orphaned Storage media is not garbage-collected automatically; post/story deletion and avatar replacement perform best-effort owner cleanup.
- `deletePost` deletes likes/comments and the author's own bookmarks/markers; other users' stale `saved` entries for that post remain as harmless owner-only docs that resolve to missing posts on refresh.
- Refreshing saved posts that previously belonged to a now-private/unfollowed account can fail that post's read under Firestore rules; the saved list handles missing/unreadable posts best-effort.
- FCM foreground notifications are displayed through `PulseMessagingService`; background delivery depends on the deployed `sendActivityPush` Cloud Function and valid registered tokens. Multicast lookup is capped at 500 token docs per user.
- Image/video files are uploaded as-is (no client-side compression); sizes must stay within the Storage limits above.

---

## 8. Toolchain

- Gradle 9.6.0 (wrapper included)
- Android Gradle Plugin 9.5.0 with built-in Kotlin (no separate Kotlin Android plugin)
- Kotlin Compose compiler plugin 2.2.10
- Firebase BOM 34.5.0 (Auth, Firestore, Storage, Messaging, Functions) — kept below 35.3.0 because 35.3.0 pulls metadata built with Kotlin 2.4.0 incompatible with the project's Kotlin 2.2.10 compiler
- Google Services plugin 4.6.0
- kotlinx-coroutines-play-services 1.11.0
- Coil 2.7.0 (`coil-compose`, `coil-video`), Media3 ExoPlayer/UI 1.11.1
- Compose BOM 2026.05.01, Material 3, extended Material icons
- `compileSdk` / `targetSdk` 37, `minSdk` 28, Java/Kotlin target 17
- Functions: Node.js 22, `firebase-functions` v2, `firebase-admin`
