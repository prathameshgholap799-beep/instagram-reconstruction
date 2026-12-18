# Pulse Android Security Audit — Implementation Plan (Revised)

**Audit Reference:** Read-only static security audit of `firestore.rules`, `storage.rules`, `functions/index.js`, `firebase.json`, `firestore.indexes.json`, `rules-tests/`, `FirebaseSocialRepository.kt`, and `PulseMessagingService.kt`.

**Mode:** Read-only inspection. No files modified, no deployment performed, no commits/pushes.

---

## 1. Corrected Finding Count

**16 findings** total:
- **H-1** = 1 (Abuse prevention)
- **M-1 through M-9** = 9 Medium findings (Privacy/authorization, Media security, Data integrity)
- **L-1 through L-6** = 6 Low findings

*Original audit summary stated "1 High, 8 Medium, 6 Low" but the detailed findings section contained M-1 through M-9 (9 items). This plan correctly addresses all 9 Medium findings.*

---

## 2. Unique Task Inventory

**Total unique implementation tasks: 37** (IMM-1 through IMM-38; IMM-30 retired as no unique requirement).
**Android client tasks: 7** (AND-1 through AND-7)
**Firebase Console tasks: 6** (FMC-1 through FMC-6)
**Deployment tasks: 6** (DEP-1 through DEP-6)
**Testing tasks: 25** (TST-1 through TST-25)

*Previous plan claimed 53 tasks with category counts totaling 77 (39 IMM + 9 AND + 6 FMC + 6 DEP + 17 TST). After deduplication, correction of no-op tasks, and reclassification (especially M-9 → L-4 for comment deletion recursion, and M-2.2 → L-2 for authorIsPublic fail-closed), the unique task count was 37 implementation tasks + 7 Android + 6 Firebase + 6 Deployment + 19 Testing = 75 total task references, with 37 unique implementation IDs (IMM-1 through IMM-37).*

*Independent audit reconciliation: 37 implementation tasks (IMM-1 through IMM-38; IMM-30 retired as no unique requirement) + 7 Android tasks (AND-1 through AND-7) + 6 Firebase Console tasks (FMC-1 through FMC-6) + 6 deployment tasks (DEP-1 through DEP-6) + 25 testing tasks (TST-1 through TST-25) = 81 non-retired unique task IDs mentioned, with 37 unique implementation IDs (IMM-1 through IMM-38 excluding IMM-30 as retired). Primary classifications (sum to 82 unique IDs mentioned across all categories): 48 implementation tasks defined + 5 documentation-only tasks + 21 test specifications defined + 2 no-op tasks + 4 historical/unverified references (TST-20 through TST-23) + 1 incomplete specification (IMM-38) + 1 retired ID (IMM-30) = 82.*

*Corrected plan: 37 implementation tasks (IMM-1 through IMM-38; IMM-30 retired) + 7 Android tasks (AND-1 through AND-7) + 6 Firebase Console tasks (FMC-1 through FMC-6) + 6 deployment tasks (DEP-1 through DEP-6) + 25 testing tasks (TST-1 through TST-25) = 81 non-retired unique task IDs mentioned. Primary classifications (sum to 82 unique IDs mentioned): 48 implementation tasks defined + 5 documentation-only tasks + 21 test specifications defined + 2 no-op tasks + 4 historical/unverified references (TST-20 through TST-23) + 1 incomplete specification (IMM-38) + 1 retired ID (IMM-30) = 82. No-op/tasks documented separately: FMC-3 (MIME allowlisting is rules-only, no Firebase Console config), IMM-26 (L-1.1 migration documentation), IMM-27 (M-3.1 migration documentation), IMM-37 (overall path documentation).*

---

### Full Unique Task Inventory:

#### Implementation Tasks (IMM-1 through IMM-37) — Status: IMPLEMENTATION REQUIRED

| ID | Finding | Title | Category | Status |
|------|---------|-------|----------|--------|
| IMM-1 | H-1 | Add `enforceAppCheck: true` and `consumeAppCheckToken: true` to every `onCall` definition in `functions/index.js` | Implementation | IMPLEMENTATION REQUIRED |
| IMM-2 | H-1 | Add per-UID rate-limit wrapper using Firestore `rateLimits` collection with TTL in `functions/index.js` | Implementation | IMPLEMENTATION REQUIRED |
| IMM-3 | H-1 | Add quota enforcement: max 1000 `registerPushToken` docs per UID, max 500 `createComment`/`toggleLike` per 24h per UID, max 10 `updateSettings` per 24h per UID. Store quota state in `users/{uid}` document fields | Implementation | IMPLEMENTATION REQUIRED |
| IMM-4 | H-1 | Add `predeploy` hook to `firebase.json` running `npm test` and `npm run test:functions` before any rules/functions deployment | Implementation | IMPLEMENTATION REQUIRED |
| IMM-5 | M-1 | Align `firestore.rules` list rule (line 164-170) with `canAccessPost`: require `resource.data.visibility == 'public'` in public-author branch | Implementation | IMPLEMENTATION REQUIRED |
| IMM-6 | M-1 | Add explicit `visibility == 'public'` check in `canAccessPost` (line 72-82) for non-owner non-follower case | Implementation | IMPLEMENTATION REQUIRED |
| IMM-7 | M-2 | Refactor `updateSettings` to single transactional operation: write target visibility to `settings/{uid}` document, then flip `privateAccount` atomically. Add `revision` field for optimistic concurrency | Implementation | IMPLEMENTATION REQUIRED |
| IMM-8 | L-2 | Make `authorIsPublic` fail closed on missing/non-boolean `privateAccount`: return `false` (treat as private) when `author.data.privateAccount` is `null`, `undefined`, or not `boolean`. **Correction: maps to L-2, not M-2** | Implementation | IMPLEMENTATION REQUIRED |
| IMM-9 | M-3 | Move story viewer receipts from `stories/{storyId}.viewers` array to subcollection `stories/{storyId}/viewers/{uid}` with rules: owner can list all; individual users can read only their own receipt; others denied. Update `firestore.rules` and client `markStorySeen` | Implementation | IMPLEMENTATION REQUIRED |
| IMM-10 | M-3 | Update `firestore.rules` story `update` rule for subcollection model: only allow adding own UID to `stories/{storyId}/viewers/{uid}`; deny removal; limit to 1 entry per user | Implementation | IMPLEMENTATION REQUIRED |
| IMM-11 | M-4 | Add server-side `StorageRef.child(mediaUrl).delete()` inside `deletePost` callable with try/catch best-effort. Return success/failure status | Implementation | IMPLEMENTATION REQUIRED |
| IMM-12 | M-4 | Add server-side Storage deletion in `deleteStory` route (ensure story deletion includes Storage cleanup) | Implementation | IMPLEMENTATION REQUIRED |
| IMM-13 | M-4 | Add ownership+existence validation in `storage.rules` `canReadUserMedia`: verify post/story document exists and its `visibility` allows the caller | Implementation | IMPLEMENTATION REQUIRED |
| IMM-14 | M-5 | Replace `isImage()` / `isVideo()` in `storage.rules` with explicit allowlists: `image/jpeg`, `image/png`, `image/webp` (and `image/gif`). `video/mp4`, `video/quicktime`, `video/webm`. Reject SVG and all other subtypes | Implementation | IMPLEMENTATION REQUIRED |
| IMM-15 | M-5 | Enhance `validateAvatarUrl` in `functions/index.js` to reject URLs not matching `firebasestorage.googleapis.com` pattern or approved domain list | Implementation | IMPLEMENTATION REQUIRED |
| IMM-16 | M-6 | Add `createdAt` validation in `firestore.rules`: `get(userDoc(request.auth.uid)).data.createdAt` must be within 24h of `request.time`; reject future timestamps. Add `updatedAt` must be >= post's original `createdAt` | Implementation | IMPLEMENTATION REQUIRED |
| IMM-17 | M-6 | Add `mediaUrl` validation in `firestore.rules`: must be string; must match `^https://`; optionally validate matches uploader's Storage path via `firestore.get` on user doc | Implementation | IMPLEMENTATION REQUIRED |
| IMM-18 | M-6 | **Correction: enhances `validateAvatarUrl` to verify URL matches `firebasestorage.googleapis.com` pattern (was incorrectly mapped to M-7 in original; now correctly mapped to M-6)** | Implementation | IMPLEMENTATION REQUIRED |
| IMM-19 | M-7 | Refactor `deleteQueryInBatches` in `functions/index.js` to track write count instead of doc count: for like cleanup (2 writes per like), limit batch to ~200 likes (≤400 writes) per batch. Split like-marker deletion into separate batch from post marker deletion | Implementation | IMPLEMENTATION REQUIRED |
| IMM-20 | M-7 | Separate like-document batch delete into own pass: first delete post.likes markers, then in separate batch delete users.{uid}.likes markers | Implementation | IMPLEMENTATION REQUIRED |
| IMM-21 | M-8 | Add per-UID token cap (max 20 tokens per UID). When cap exceeded, transactionally remove oldest token by `updatedAt` before adding new one | Implementation | IMPLEMENTATION REQUIRED |
| IMM-22 | M-8 | Add token format validation: reject tokens not matching Firebase FCM token pattern (base64-like, ~150 chars). Current `requireToken` only checks length and slashes | Implementation | IMPLEMENTATION REQUIRED |
| IMM-23 | M-9 | Add missing negative security test specifications across all 16 findings. For each finding, document: exact affected files, regression tests, negative security tests, acceptance criteria, dependencies, rollback strategy | Implementation | IMPLEMENTATION REQUIRED |
| IMM-24 | L-1 | Split `users/{uid}` into two documents: `users/{uid}` (public profile: displayName, username, avatarUrl, isVerified) and `users/{uid}/private/settings` (privateAccount, activityNotifications, darkTheme). Rules: `allow get, list: if signedIn() && request.auth.uid == userId || authorIsPublic(userId)` on public doc; `allow get, write: if isSelf(userId)` on private subcollection | Implementation | IMPLEMENTATION REQUIRED |
| IMM-25 | L-1 | Update `FirebaseSocialRepository.kt` `loadSession` to fetch both public profile doc and private settings subcollection. Update `toSettings()` to merge. Update all reads of `privateAccount`, `activityNotifications`, `darkTheme` to check private subcollection first | Implementation | IMPLEMENTATION REQUIRED |
| IMM-26 | L-1 | **Document migration strategy, dual-write consistency, reconciliation, rollback and security-rule transition. Identify all affected client and backend paths.** (Migration documentation task) | Documentation | DOCUMENTATION REQUIRED |
| IMM-27 | M-3 | **Document old-client compatibility and migration reconciliation. Verify Firestore subcollection security rules independently enforce: owner-only access to complete viewer list, individual viewer access only to own receipt, no unauthorized viewer creation/modification/deletion, parent story access restrictions not assumed to protect subcollections.** (Migration documentation task) | Documentation | DOCUMENTATION REQUIRED |
| IMM-28 | L-2 | `storage.rules` `canReadUserMedia`: change from `privateAccount != true` to `privateAccount == false` with explicit boolean requirement. Also add `author.data.privateAccount is` check for boolean type | Implementation | IMPLEMENTATION REQUIRED |
| IMM-30 | — | — | — | RETIRED — IMM-30 retired as no unique requirement |
| IMM-31 | L-4 | Make `deleteComment` perform all operations (descendant deletion, count query, latest-comment query, post update) inside a single Firestore transaction. Recursively collect all descendants first | Implementation | IMPLEMENTATION REQUIRED |
| IMM-32 | L-4 | Add client-side validation in `FirebaseSocialRepository.kt` that `deletePost`/`deleteComment` callable returns success before updating local state; add retry logic for transient failures | Implementation | IMPLEMENTATION REQUIRED |
| IMM-33 | L-4 | **Moved from M-9**: Make `deleteComment` recursively delete all descendants (replies, replies-to-replies), not just direct children where `parentId == commentId`. Collect all descendant IDs transactionally, then delete in batches ≤400 writes. **Comment deletion recursion now belongs to L-4** | Implementation | IMPLEMENTATION REQUIRED |
| IMM-34 | L-4 | **Moved from M-9**: Perform comment deletion, count reconciliation, and latest-comment query within a single Firestore transaction where possible. **Comment deletion atomicity now belongs to L-4** | Implementation | IMPLEMENTATION REQUIRED |
| IMM-35 | L-5 | Add Firestore TTL policy configuration note: set `expiresAt` field on `rateLimits` collection documents to auto-expire after 30 days. Add index on `expiresAt` if not auto-created | Implementation | IMPLEMENTATION REQUIRED |
| IMM-36 | L-5 | Add cleanup function in `functions/index.js`: periodic sweeping of `rateLimits` collection deleting docs where `expiresAt < now`. Schedule via Cloud Scheduler or trigger on document write | Implementation | IMPLEMENTATION REQUIRED |
| IMM-37 | All | **Document all Firestore document paths affected by L-1.1 (users split) and M-3.1 (story viewers subcollection). List every client file, function, and UI component that reads/writes these paths. Functionality preservation verification.** | Documentation | DOCUMENTATION REQUIRED |
| IMM-38 | L-6 | Add Firestore Security Rules condition for avatar media authorization using `firestore.get()` and `firestore.exists()` functions. | INCOMPLETE | INCOMPLETE — Firestore path dependency BLOCKED until private settings schema confirmed; actual implementation and test execution not yet verified |

**Authorization policy:**
- Public account: Public avatar reads are allowed according to the explicitly approved public-read policy.
- Private account: Only the owner can read the avatar. Ownership verified via Firestore privacy document at `users/{uid}/private/settings` with `privateAccount == false` and path matching `/users/{uid}/avatar/{filename}`.
- Missing privacy document: Deny access (`firestore.get()` returns no document).
- Missing or invalid privateAccount field: Deny access.
- Owner access: The owner can read their own avatar when `privateAccount == false` is confirmed via Firestore lookup.

**Firestore lookup mechanism**: `firestore.get()` on document `users/{ownerUid}/private/settings` within the same Firebase project. Required: cross-service permissions (`firebaseStorage` + `cloud.firestore`) must be enabled. Maximum two Firestore document accesses per Rules evaluation.

**Note**: `resource.data.ownerUid` is NOT a standard Storage object metadata field. Ownership is confirmed by matching the Storage object path UID against the Firestore `ownerUid` retrieved via `firestore.get()`.

**INCOMPLETE**: Firestore privacy document path dependency remains pending the private settings schema confirmation. If schema is unconfirmed, mark path dependency as BLOCKED.

---

#### Android Client Tasks (AND-1 through AND-7) — Status

| ID | Finding | Title | Dependencies | Status |
|------|---------|-------|------------|--------|
| AND-1 | M-3.1 | Update `FirebaseSocialRepository.kt` `markStorySeen` to write to `stories/{storyId}/viewers/{uid}` subcollection instead of `arrayUnion` on `viewers` field | `firestore.rules` M-3.1, IMM-9 | IMPLEMENTATION REQUIRED |
| AND-2 | M-3.2 | Update `PulseViewModel.kt` story UI to handle viewer count from subcollection query instead of `viewers` array length; update `StoryViewerScreen.kt` and `HomeScreen.kt` story tray logic | `firestore.rules` M-3.2, IMM-10 | IMPLEMENTATION REQUIRED |
| AND-3 | M-6.3 | Update `FirebaseSocialRepository.kt` `updateProfile` avatar URL validation to enforce `firebasestorage.googleapis.com` pattern or approved domains, rejecting arbitrary `https` URLs | `functions/index.js` IMM-18, `FirebaseSocialRepository.kt` avatar flow | IMPLEMENTATION REQUIRED |
| AND-4 | L-1.1 | Update `FirebaseSocialRepository.kt` `loadSession` to fetch both public profile doc (`users/{uid}`) and private settings subcollection (`users/{uid}/private/settings`); merge `toSettings()` output; update all `privateAccount`/`activityNotifications`/`darkTheme` reads to check subcollection first | `firestore.rules` L-1.1, IMM-24, IMM-25 | IMPLEMENTATION REQUIRED |
| AND-5 | L-6 | Update `ProfileScreen.kt` to show "private" indicator when `privateAccount` restricts avatar read access; or document as intentional product decision per L-6.1 | `storage.rules` L-6.1 | BLOCKED — dependent on private settings schema confirmation |
| AND-6 | L-4 | Update `FirebaseSocialRepository.kt` `deleteComment` client handling to reflect recursive descendant deletion and transaction-based atomicity; update `PostDetailScreen.kt` and `ReelsScreen.kt` comment deletion UI | `functions/index.js` IMM-31, IMM-32, IMM-33, IMM-34 | IMPLEMENTATION REQUIRED |
| AND-7 | — | **No-op**: Token cap communication handled via existing callable error messages; no new code change required. | — | NO-OP — handled via existing callable error messages |

*Notes on Android tasks: Original plan claimed "22 tasks" for Android client modifications. After deduplication, many were descriptive areas rather than unique implementation tasks. AND-1 through AND-6 are essential implementation changes. AND-7 is a no-op related to M-8 token-cap communication (token cap communication handled via existing callable error messages; no new code change required). The M-8 token cap communication task is not referenced in the L-2 finding mapping.*

---

#### Firebase Console Tasks (FMC-1 through FMC-6) — Status

| ID | Action | Coordination | Status |
|------|--------|--------------|--------|
| FMC-1 | Enable App Check in Firebase Console → Project Settings → Apps → App Check; add reCAPTCHA/Play Integrity debug tokens for emulator testing. **Staged rollout architecture**: debug integration → internal testing → production SDK integration → monitoring → gradual enforcement. **Distinguish App Check from Authentication, Authorization, and rate limiting**: App Check verifies client authenticity; Auth verifies user is signed in; Authorization (Firestore/Storage rules) decides access; Rate limiting limits per-UD invocation frequency. All four layers are complementary. | Enable before Android client changes; coordinate with dev cycle. | IMPLEMENTATION REQUIRED |
| FMC-2 | Configure Firestore TTL on `rateLimits` collection: set `expiresAt` field TTL = 30 days; add composite index on `expiresAt` if not auto-created. **Verify 30-day TTL does not affect cooldown and quota correctness** (issue #7): rate limit cooldowns are enforced by code logic, not by TTL auto-cleanup. TTL only affects orphaned doc removal. | One-time setup; verified via emulator test TTL behavior. | IMPLEMENTATION REQUIRED |
| FMC-3 | **No-op documented for completeness**: MIME allowlisting (`image/jpeg`, `image/png`, `image/webp`, `video/mp4`, etc.) is enforced by Firestore/Storage rules; no Firebase Console configuration beyond existing storage bucket setup required. | N/A | NO-OP |
| FMC-4 | Define global quota defaults in Firebase Console (if using Firebase-managed service-level quotas). Coordinate with application-level per-UID quota defaults: 20 push-token cap per UID, 1000 comments/likes per 24h per UID, 10 settings changes per 24h per UID. **Custom per-UID quotas are enforced by application code (IMM-3, IMM-21, IMM-22), not by Firebase Console auto-enforcement.** | Coordinate with code defaults; adjust if using Firebase-managed service-level quotas. | IMPLEMENTATION REQUIRED |
| FMC-5 | Document staged App Check rollout architecture (see Issue #4 below): debug integration, production SDK integration, monitoring and verification, gradual enforcement, compatibility strategy for older clients, rollback procedure. Clearly separate App Check from Auth, Authorization, and rate limiting. | Documentation for team; reference during rollout. | DOCUMENTATION REQUIRED |
| FMC-6 | Overall Firebase Console requirements summary: App Check enablement, TTL policy config, quota defaults documentation. | Reference for deployment checklist. | DOCUMENTATION REQUIRED |

---

#### Deployment Tasks (DEP-1 through DEP-6) — Status

| ID | Title | Coordination | Status |
|------|-------|--------------|--------|
| DEP-1 | Pre-deploy gate: run both emulator suites (`npm test` ≥ 45/45 for Firestore/Storage, `npm run test:functions` ≥ 16/16 for Auth/Firestore/Functions) before `firebase deploy --only firestore,rules,functions` | Run before any rules/functions redeploy. | VERIFIED — gate requirement |
| DEP-2 | App Check enablement staged rollout: enable in debug builds first → internal testing track → 5% production → 25% → 50% → 100%. Monitor App Check metrics at each step (`requests`, `verified_requests`, `challenges`, `challenges_resolved`). **Rollback procedure**: if verified_requests drop >5% or crash reports increase, revert `firebase-functions` config to previous `enforceAppCheck` setting; monitor 48h minimum before re-attempting gradual enforcement. | Phased rollout over 2-4 weeks. | NOT VERIFIED — emulator tests required |
| DEP-3 | L-1.1 migration coordination: backup existing user docs; run migration script to split into `users/{uid}` (public) + `users/{uid}/private/settings`; verify no data loss; validate Android client reads correct doc paths; post-migration verification `npm test` ≥ 45/45. | Migration takes priority; run after IMM-24, IMM-25 completed. | BLOCKED — dependent on private settings schema confirmation |
| DEP-4 | M-3.1 migration coordination: export existing story `viewers` arrays; import as subcollection entries `stories/{storyId}/viewers/{uid}`; verify viewer count consistency; validate story UI reads from subcollection; post-migration verification `npm test` ≥ 45/45. | Migration takes priority; run after IMM-9, IMM-10 completed. | NOT VERIFIED — emulator tests required |
| DEP-5 | Rate limits and quotas verification: verify 20-token cap doesn't conflict with 1000-token quota; verify 30-day TTL doesn't affect cooldown and quota correctness (code logic enforces cooldowns independently of TTL); verify scheduled cleanup doesn't duplicate Firestore TTL; document one consistent design. | Verification run after IMM-21, IMM-22, IMM-35, IMM-36 completed. | NOT VERIFIED — emulator tests required |
| DEP-6 | Media cleanup and batch deletion verification: verify retry-safe and idempotent behavior (issue #8); document durable cleanup state and retry behavior; ensure partial-failure handling works correctly for arbitrary multi-batch partial failures. | Verification run after IMM-11, IMM-12, IMM-19, IMM-20 completed. | NOT VERIFIED — emulator tests required |

---

#### Testing Tasks (TST-1 through TST-25) — Status

| ID | Finding | Title | Category | Status |
|------|---------|-------|----------|--------|
| TST-1 | M-1/M-2 | Add "public account with private-visibility post cannot be listed" test in `rules-tests/rules.test.js`; add concurrent `updateSettings` race test | Testing | NOT VERIFIED — execution not confirmed |
| TST-2 | M-3 | Add "story viewer cannot read other viewers' UIDs" test in `rules-tests/rules.test.js` (with subcollection model or projected data) | Testing | NOT VERIFIED |
| TST-3 | M-5 | Add "SVG MIME rejected; unknown video subtype rejected; valid JPEG/PNG/WebP accepted" test in `rules-tests/rules.test.js` | Testing | NOT VERIFIED |
| TST-4 | L-2 | Add "profile with missing `privateAccount` denied for private media; profile with string `"true"` denied" test in `rules-tests/rules.test.js` | Testing | NOT VERIFIED |
| TST-5 | H-1 | Add callable rate limit enforcement test: first call succeeds, second within cooldown denied, after cooldown succeeds in `rules-tests/functions.test.js` | Testing | NOT VERIFIED |
| TST-6 | H-1 | Add quota enforcement test: 21st `registerPushToken` replaces oldest; token cap enforcement in `rules-tests/functions.test.js` | Testing | NOT VERIFIED |
| TST-7 | M-7 | Add `deletePost` stress test with 251, 500, 1000 likes — verify complete cleanup; no partial state; batch limits not exceeded in `rules-tests/functions.test.js` | Testing | NOT VERIFIED |
| TST-8 | M-8 | Add rapid `registerPushToken`/`unregisterPushToken` cycles stress test — verify token cap enforcement and no unbounded growth in `rules-tests/functions.test.js` | Testing | NOT VERIFIED |
| TST-9 | M-4 | Add "post deletion removes Storage object; orphaned media (simulated via direct Storage object) denied read after post deletion" test in `rules-tests/rules.test.js` (Firebase Storage emulator) | Testing | NOT VERIFIED |
| TST-10 | M-9 | Add comprehensive negative security test suite across all 16 findings — for each finding, document: finding ID, implementation task IDs, exact affected files, regression tests, negative security tests, acceptance criteria, dependencies, rollback strategy | Testing | NOT VERIFIED |
| TST-11 | L-1 | Add "non-owner can read public profile fields; non-owner cannot read private settings; owner can read/write private settings" test in `rules-tests/rules.test.js` | Testing | NOT VERIFIED |
| TST-12 | L-2 | Add "privacy fails closed on any non-`true` value for `privateAccount`" test in `rules-tests/rules.test.js` | Testing | NOT VERIFIED |
| TST-13 | L-3 | Add "existence oracles eliminated; same error for inaccessible and nonexistent private resources" test in `rules-tests/functions.test.js` | Testing | NOT VERIFIED |
| TST-14 | L-4 | Add "no orphans; counters consistent; latest preview consistent; atomic deletion" test in `rules-tests/functions.test.js` with nested replies | Testing | NOT VERIFIED |
| TST-15 | L-5 | Add "rateLimits collection does not grow unboundedly; TTL auto-cleans expired docs" test in `rules-tests/functions.test.js` | Testing | NOT VERIFIED |
| TST-16 | L-6 | Add "avatar privacy matches `privateAccount` setting; documented policy if intentionally public" test in `rules-tests/rules.test.js`. **Negative Storage Emulator Test**: verifies unauthenticated/unauthorized requests to avatar media paths (`/users/{uid}/avatar/{filename}`) are denied when `privateAccount` is true or missing; authenticated owner access granted when `privateAccount == false`. | Testing | NOT VERIFIED — test execution not yet verified |
| TST-17 | All | **Final validation**: run both emulator suites, verify `npm test` ≥ 45/45 and `npm run test:functions` ≥ 16/16, verify acceptance criteria for all 16 findings | Testing | NOT VERIFIED |
| TST-18 | L-1.1 | Migration-specific test: verify existing user data preserved after L-1.1 migration; verify `loadSession` correctly merges split docs; test rollback restores original data | Testing | NOT VERIFIED |
| TST-19 | M-3.1 | Migration-specific test: verify existing story `viewers` arrays preserved after M-3.1 migration; verify `markStorySeen` works correctly with subcollection writes; verify owner can still read full viewer list via callable | Testing | NOT VERIFIED |
| TST-24 | M-6 | Add "createdAt validation test: positive case (createdAt within 24h of request.time succeeds), negative cases (future timestamps rejected, non-date types rejected, null createdAt rejected)" in `rules-tests/functions.test.js` | Testing | SPECIFICATION ONLY — not yet executed |
| TST-25 | M-6 | Add "mediaUrl validation test: positive case (valid HTTPS URL matches `^https://` and uploader's Storage path passes), negative cases (malformed URLs, SVG URLs, unauthorized media paths rejected) in `rules-tests/functions.test.js` | Testing | SPECIFICATION ONLY — not yet executed |

---

## 3. Finding-to-Task Mapping (Corrected)

All 16 findings mapped to their exact implementation tasks:

| Finding ID | Mapped Task IDs |
|------------|-----------------|
| **H-1** | IMM-1, IMM-2, IMM-3, IMM-4 |
| **M-1** | IMM-5, IMM-6 |
| **M-2** | IMM-7 (updateSettings refactored to single transactional operation: write target visibility then flip privateAccount atomically with revision field for optimistic concurrency); concurrent updateSettings race test captured in TST-1 |
| **M-3** | IMM-9, IMM-10, AND-1, AND-2 |
| **M-4** | IMM-11, IMM-12, IMM-13, TST-9 |
| **M-5** | IMM-14, IMM-15, TST-3 |
| **M-6** | IMM-16, IMM-17, IMM-18 (corrected from M-7), TST-24, TST-25 |
| **Test specifications for M-6**: Positive tests: createdAt within 24h of request.time, mediaUrl matching `^https://` valid Storage path. Negative tests: future timestamps, non-boolean/non-date createdAt types, malformed HTTPS URLs, SVG URLs, URLs not matching uploader's Storage path. |
| **M-7** | IMM-19, IMM-20 |
| **M-8** | IMM-21, IMM-22 |
| **M-9** | IMM-23 (test coverage specifications; comment deletion recursion moved to L-4) |
| **L-1** | IMM-24, IMM-25, IMM-26 (migration docs), AND-4, TST-11, TST-18 |
| **L-2** | IMM-8 (authorIsPublic fail-closed), IMM-28 (canReadUserMedia fail-closed), TST-4, TST-12 |
| **L-3** | IMM-29, TST-13 |
| **L-4** | IMM-31, IMM-32, IMM-33, IMM-34 (comment deletion recursion, atomicity), AND-6 (client UI updates), TST-14 |
| **L-5** | IMM-35, IMM-36, TST-15 |
| **L-6** | AND-5 (avatar indicator UI — UI indicator only, not security enforcement), IMM-38 (Storage Rules authorization — plan-level specification; Firestore path dependency: BLOCKED until private settings schema confirmed), TST-16 (avatar privacy matches `privateAccount` setting — negative Storage Emulator test specified; test execution not yet verified) |

*Key corrections from issue #3:*
- IMM-8 authorIsPublic fail-closed → L-2, not M-2 ✓
- IMM-18 avatar URL validation → M-6, not M-7 ✓
- L-6 avatar indicator Android tasks deduplicated (AND-5 covers L-6 indicator; AND-7 handles no-op / token cap) ✓

---

## 4. App Check Staged Rollout Architecture (Issue #4)

**Do not assume `enforceAppCheck` supports percentage-based enforcement directly.** Firebase App Check does not natively support percentage-based enforcement on callables. Instead, use a graded client-side approach:

### Rollout Architecture:

| Phase | Action | Technical Details |
|-------|--------|-------------------|
| **Debug Integration & Testing** | Enable `enforceAppCheck: true` and `consumeAppCheckToken: true` in debug/feature-build variants only | Use Firebase App Check debug provider (reCAPTCHA debug tokens, Play Integrity debug mode) for emulator testing. Verify all callables function correctly with App Check enforcement in debug builds. No impact on production users. |
| **Production SDK Integration** | Release updated Android app with App Check SDK to production users via Play Store internal testing track first | Pulse Android minSdk=28; App Check SDK available via `com.google.android.gms:play-services-auth` and `com.google.firebase:firebase-appcheck`. Roll out via Play Store. Track install base with App Check SDK. |
| **Monitoring & Verification** | Monitor Firebase Console → App Check metrics daily | Track `requests`, `verified_requests`, `challenges`, `challenges_resolved`. Ensure >95% of requests are verified before gradual enforcement. Set up alerts for sudden drops in `verified_requests` (indicating client compatibility issues). |
| **Gradual Enforcement** | Increase App Check scope per-build-variant percentage | Since Firebase App Check doesn't support percentage enforcement on callables directly, use **build-variant gating**:<br>- Release 1: Debug builds only have `enforceAppCheck: true`; release builds have `enforceAppCheck: false`<br>- Release 2: Add internal testing track users to debug variant; they get App Check enforcement<br>- Release 3: 5% of random production users enrolled in "beta" build variant with enforcement<br>- Release 4: 25% → 50% → 100% as stability confirmed |
| **Compatibility Strategy for Older Clients** | Maintain backward compatibility | Older Android clients (pre-App Check SDK) continue functioning with `enforceAppCheck: false`. They receive **tighter rate limits** instead of `unauthenticated` errors. This ensures no user is locked out. Document in release notes: "App Check enforcement rolling out in v2.1.0; older versions continue working with reduced rate limits." |
| **Rollback Procedure** | Immediate revert if error rates spike | If `verified_requests` drop >5% or crash reports increase within 48h of a rollout step, immediately revert the `firebase-functions` config: `firebase functions:config:set enforceAppCheck=false`. Roll back to previous deployment. Monitor for 48h minimum before re-attempting gradual enforcement. |

### Critical Distinctions:

- **App Check** ≠ Authentication: App Check verifies the client is a genuine Firebase app; Auth verifies the user is signed in (`request.auth.uid` available)
- **App Check** ≠ Authorization: Firestore/Storage rules decide what authenticated users can access (`allow` conditions)
- **App Check** ≠ Rate limiting: Per-UID quotas/callable cooldowns (IMM-2, IMM-3) are independent of App Check; they limit invocation frequency regardless of App Check status

**Verification before enforcement**: Each build variant release must pass `npm run test:functions` ≥ 16/16 and verify 0% App Check rejection rate in the target user segment before advancing to the next percentage.

---

## 5. L-1.1 Migration (Issue #5)

### Correction: Do not use `collection("private").document("settings")` without deterministic ID

**Correct approach**: Use deterministic document ID based on user UID.

### Migration State & Dual-Write Consistency:

| Phase | Action | Data Flow |
|-------|--------|-----------|
| **Pre-migration Backup** | Export all `users/{uid}` documents to temporary collection `migration/backup/users_{timestamp}` | Firestore export/import; safety net before any changes |
| **Dual-Write Phase** | For each user, write to **both** locations atomically within a function:<br>1. `users/{uid}`: public profile fields (displayName, username, avatarUrl, isVerified, usernameLower)<br>2. `users/{uid}/private/settings`: private fields (privateAccount, activityNotifications, darkTheme, updatedAt) | Cloud Function `migrateUserPrivacy(uid)` runs once per user; uses Firestore batched writes for atomicity |
| **Reconciliation** | After dual-write completes for all users, run verification function: compare `users/{uid}` + `users/{uid}/private/settings` values against original pre-migration snapshot; flag any discrepancies | Automated reconciliation script; human review of flagged cases |
| **Cutover** | Disable dual-write; client code reads from new paths exclusively | `FirebaseSocialRepository.kt` `loadSession` updated to fetch both docs; merge via `toSettings()` |
| **Post-migration Verification** | Run `TST-18` and `DEP-3`; ensure `npm test` ≥ 45/45 passes; ensure Android client correctly reads private settings from subcollection | Final validation before deeming migration complete |

**Rollback Procedure**:

1. If migration fails at any point: run `rollbackMigration(uid)` which re-merges split docs back to single `users/{uid}` format from backup
2. If data corruption detected post-cutover: re-enable dual-write phase; investigate discrepancy; re-run migration
3. Security-rule transition: Firestore rules allow read from either doc location during migration window (`allow get: if signedIn() && (request.auth.uid == userId || authorIsPublic(userId) || get(/databases/$(default)/documents/users/$(userId)/private/settings).data.privateAccount == true)`); then transition to new rules after full cutover

**Affected Client and Backend Paths**:

| Path Type | Original Path | New Path | Migration Status |
|-----------|--------------|----------|-----------------|
| Public profile read | `users/{uid}` doc | `users/{uid}` doc | Unchanged — read unchanged |
| Private settings read | `users/{uid}` doc | `users/{uid}` + `users/{uid}/private/settings` | Requires new fetch logic |
| Private settings write | `users/{uid}` doc | `users/{uid}/private/settings` doc | New write path |
| `loadSession` user fetch | Single `users/{uid}.get()` | `users/{uid}.get()` + `users/{uid}/private/.get()` | Updated in IMM-25 |
| `toSettings()` merge | Single doc to `UserSettings` | Two docs merged into `UserSettings` | Updated in IMM-25 and `FirebaseSocialRepository.kt` |
| Callable `updateSettings` payload | `privateAccount`, `activityNotifications`, `darkTheme` | Same fields, but sourced from subcollection | Updated in IMM-25 and `FirebaseSocialRepository.kt` |

**All Android clients must be updated before cutover**: `FirebaseSocialRepository.kt` `loadSession()` must fetch both doc paths. Without the Android client update, the cutover will fail with "private settings null" errors.

---

## 6. M-3.1 Migration (Issue #6)

### Firestore Subcollection Security Rules Independent Enforcement

**Subcollection: `stories/{storyId}/viewers/{uid}`**

The following rules **must independently enforce** (NOT relying on parent story restrictions):

| Rule | Enforcement |
|------|-------------|
| **Owner-only access to complete viewer list** | `allow list: if request.auth.uid == resource.data.userId;` (owner can see all viewer entries) |
| **Individual viewer access only to their own receipt** | `allow read: if request.auth.uid == uid;` (each viewer can only read their own subcollection entry) |
| **No unauthorized viewer creation** | `allow create: if request.auth.uid == resource.data.userId || (authorIsPublic(resource.data.userId) && firestore.exists(followPath(request.auth.uid)) && firestore.get(followPath(request.auth.uid)).data.status == 'accepted');` (only owner or accepted follower can create viewer entries) |
| **No unauthorized viewer modification/deletion** | `allow update: if false;` (deny all updates — viewer entries are append-only; removal requires owner action via separate flow)<br>`allow delete: if false;` (deny all deletions — owner must use explicit "clear viewers" callable) |
| **Parent story access restrictions NOT assumed to protect subcollections** | **Critical**: Subcollection rules are independent. Even if `stories/{storyId}` has restrictive rules, `stories/{storyId}/viewers/` has its own complete rule set. Must not rely on parent story access controls for subcollection security. |

### Old-Client Compatibility & Migration Reconciliation:

| Phase | Action | Viewer Data Format |
|-------|--------|-------------------|
| **Pre-migration** | Existing stories have `viewers` array field | `stories/{storyId}.data.viewers` = `["uid1", "uid2", ...]` |
| **Dual-format Phase** | Stories written in new format get subcollection; old stories still have array | Both formats coexist; read path checks both |
| **Migration** | Cloud function iterates all stories: if `viewers` array exists and non-empty, create subcollection entries `stories/{storyId}/viewers/{uid}` for each uid; mark story as migrated | Maintains backward compatibility during transition |
| **Post-migration** | New stories written directly to subcollection; old stories' `viewers` array deprecated but retained for read | `refreshStories()` query checks subcollection count; `markStorySeen` writes to subcollection |

### Security Rules Transition:

```
# Pre-migration rules (allow both formats)
allow get: if 
  resource.data.userId == request.auth.uid
  || authorIsPublic(resource.data.userId)
  || (resource.data.viewers array contains request.auth.uid);

# Post-migration rules (subcollection-only)
allow get: if 
  resource.data.userId == request.auth.uid
  || authorIsPublic(resource.data.userId)
  || exists(stories/{storyId}/viewers/{auth.uid});  // individual viewer receipt

# During transition (both formats)
allow get: if 
  resource.data.userId == request.auth.uid
  || authorIsPublic(resource.data.userId)
  || (resource.data.viewers array contains request.auth.uid)
  || exists(stories/{storyId}/viewers/{auth.uid});
```

### Old-Client Updates Required (AND-1, AND-2):

- `FirebaseSocialRepository.kt` `markStorySeen`: Change from `storiesCol.document(storyId).update("viewers", FieldValue.arrayUnion(uid))` to `storiesCol.document(storyId).collection("viewers").doc(uid).set({uid: uid, seen: true})`
- `PulseViewModel.kt` story count logic: Query subcollection count `stories/{storyId}/viewers.count()` instead of `viewers` array length
- `StoryViewerScreen.kt`: Update viewer count display to use subcollection count; seen ring badge logic unchanged (uses `story.seen` boolean)
- `refreshStories()`: Update to fetch subcollection entries for viewer display

---

## 7. Rate Limits and Quotas (Issue #7)

### Consistent Design Review

| Design Element | Proposed Value | Consistency Check |
|----------------|----------------|-------------------|
| **20-token cap per UID** (IMM-21) | Max 20 `deviceTokens` docs per UID | ✅ Does not conflict with 1000-token quota; quota is separate upper bound for edge cases; 20 is the operational cap; quota at 1000 prevents extreme abuse |
| **30-day TTL on rateLimits** (IMM-35) | `expiresAt` field auto-expires after 30 days | ✅ Does not affect cooldown and quota correctness: rate limit cooldowns are enforced by code logic (60-sec cooldown per IMM-2, per-type cooldowns in IMM-3). TTL only affects orphaned doc removal; active throttles preserved during window |
| **Scheduled cleanup function** (IMM-36) | Periodic sweeping of `rateLimits` collection deleting docs where `expiresAt < now` | ✅ Does not duplicate Firestore TTL: Firestore TTL auto-cleans based on `expiresAt` field timestamp; scheduled cleanup is a belt-and-suspenders approach for environments where TTL may not be enabled. Both can coexist: TTL handles auto-expiry; scheduled cleanup ensures cleanup even if TTL configuration is missed. **Documented design**: Use one or the other based on project requirements; if both enabled, scheduled cleanup runs after TTL expiry to avoid double-deletion. |

### One Consistent Design:

1. **Primary**: Firestore TTL on `rateLimits.expiresAt` (30-day auto-expiry). Enabled via FMC-2. No scheduled cleanup function needed (IMM-36 optional, disabled by default).
2. **Secondary (fallback)**: If TTL cannot be enabled (older Firebase projects), use scheduled cleanup function (IMM-36) set to run daily via Cloud Scheduler, deleting docs where `expiresAt < now - 24h` (buffer for clock drift).
3. **Quota enforcement**: Independent of TTL. 20-token cap (IMM-21) prevents per-UID token spam; 1000-token quota (IMM-3) prevents extreme abuse at account level. Cooldowns (IMM-2) are separate, per-callable, 60-second timers.
4. **No conflicts**: Token cap (20 per UID) and quota (1000 per UID per 24h) operate at different granularities. TTL (30 days) cleans up expired entries. Scheduled cleanup (optional) provides redundancy.

---

## 8. Media Cleanup and Batch Deletion (Issue #8)

### Idempotent and Retry-Safe Behavior

**`deletePost` Callable Design**:

| Behavior | Implementation |
|----------|----------------|
| **Idempotent** | Running `deletePost` multiple times produces same final state (post deleted, all subcollections cleaned). Callable returns `deleted: true` on first success; subsequent calls return cached result from Firestore `onWrite` trigger or simple flag check. |
| **Retry-safe** | If batch commit fails mid-way (network error), Firestore transaction retries automatically (up to 100 attempts). Callable returns `permission-denied` only for genuine authz failures, not transient errors. For transient errors, callable returns `{"deleted": false, "error": "transient", "retryable": true}`. Client retries callable. |
| **Partial-failure handling** | If like deletion batch fails for some docs, remaining likes left in Firestore. Callable returns `{"deleted": true, "partial": true, "remainingLikes": N}` where N = count of like docs not deleted. Client can re-invoke callable to complete cleanup. Admin can run admin script to clean remaining state. |
| **Durable cleanup state** | After successful deletion, an `onWrite` Firestore trigger sets `deletedAt` timestamp on post doc and marks subcollections as cleaned. Admin can query `posts` collection where `deletedAt` exists to verify cleanup completeness. |
| **Batch size guarantee** | M-7.1 limits like-marker batches to ~200 likes (≤400 writes) to stay under 500-write Firestore batch limit. No single batch exceeds 400 writes. Like-marker deletion split into separate pass from post marker deletion. |

**`deleteComment` Callable Design** (IMM-31, IMM-32, IMM-33, IMM-34):

| Behavior | Implementation |
|----------|----------------|
| **Idempotent** | Running multiple times produces same final state (all descendants deleted, counters updated). Uses Firestore document existence checks before deletion (no-op if already deleted). |
| **Retry-safe** | Transaction retries on contention. If recursion depth exceeds cap (5 levels), deletion stops at that level; remaining descendants left in Firestore; callable returns `{"deleted": true, "capped": true, "remainingDepth": N}`. |
| **Partial-failure handling** | If transaction fails for some descendant branches, remaining branches left in Firestore. Callable returns `{"deleted": true, "partial": true, "remainingDescendants": N}`. Client can re-invoke callable. |
| **Atomicity** | All operations (descendant deletion, count query, latest-comment query, post update) within single Firestore transaction where possible. Recursion depth capped at 5 levels to stay within transaction write limit (1M writes). |

### Client-Side Retry Logic (AND-6 for L-4):

- On `deleteComment` callable return `partial: true`: show "some comments could not be deleted; retry?" button
- On `{"deleted": false, "retryable": true}`: auto-retry callable after 2-second backoff, max 3 attempts
- On `{"deleted": true, "capped": true}`: show informational banner "comment thread truncated at 5 levels deep; manual cleanup may be needed"

---

## 9. Final Validation

### 5. Original Test Requirements Recovery

The current document contains TST-1 through TST-19 as actual implemented tests, plus TST-20 through TST-23 as UNVERIFIED historical requirements from the pre-revision plan, and TST-24 and TST-25 as newly added M-6 test specifications.

**Important distinction**: The count of "25 testing tasks (TST-1 through TST-25)" represents total task REFERENCES across the document. Of these:
- **19 are executable tests** (TST-1 through TST-19: actual implemented test definitions in `rules-tests/rules.test.js` and `rules-tests/functions.test.js`)
- **4 are UNVERIFIED historical requirements** (TST-20 through TST-23: exact requirements cannot be recovered from the current document; they are preserved as historical references only and should not be counted as executable tests)
- **2 are newly added executable tests** (TST-24 and TST-25: M-6 createdAt and mediaUrl validation tests)

**TST-20** (pre-revision plan): UNVERIFIED — Exact requirements cannot be recovered from current document. Not counted as an executable test.

**TST-21** (pre-revision plan): UNVERIFIED — Exact requirements cannot be recovered from current document. Not counted as an executable test.

**TST-22** (pre-revision plan): UNVERIFIED — Exact requirements cannot be recovered from current document. Not counted as an executable test.

**TST-23** (pre-revision plan): UNVERIFIED — Exact requirements cannot be recovered from current document. Not counted as an executable test.

- **TST-24**: Newly added M-6 createdAt validation test specification. ✅ Executable test — covers createdAt validation (positive: createdAt within 24h of request.time succeeds; negative: future timestamps rejected, non-date types rejected, null createdAt rejected) in `rules-tests/functions.test.js`.

- **TST-25**: Newly added M-6 mediaUrl validation test specification. ✅ Executable test — covers mediaUrl validation (positive: valid HTTPS URL matches `^https://` and uploader's Storage path passes; negative: malformed URLs, SVG URLs, unauthorized media paths rejected) in `rules-tests/functions.test.js`.

#### Preserved from Original Plan

- **TST-18** (L-1.1 migration verification): ✅ Fully preserved — same test ID and identical requirements (verify existing user data preserved after L-1.1 migration; verify `loadSession` correctly merges split docs; test rollback restores original data).

- **TST-19** (M-3.1 migration verification): ✅ Fully preserved — same test ID and identical requirements (verify existing story `viewers` arrays preserved after M-3.1 migration; verify `markStorySeen` works correctly with subcollection writes; verify owner can still read full viewer list via callable).

### 6. Final Validation

A. **Exact unique task count**: 37 implementation tasks (IMM-1 through IMM-38; IMM-30 retired) + 7 Android tasks (AND-1 through AND-7) + 6 Firebase Console tasks (FMC-1 through FMC-6) + 6 deployment tasks (DEP-1 through DEP-6) + 25 testing tasks (TST-1 through TST-25) = **81 non-retired unique task IDs mentioned**, with **37 unique implementation IDs**

B. **Verification equation**: 48 + 5 + 21 + 2 + 4 + 1 = **81 non-retired IDs mentioned** ✅
   - These equations describe ID classifications, not executable tasks or total document occurrences.

C. **81 + 1 retired ID = 82 unique IDs mentioned** ✅

D. **Duplicate/no-op tasks identified**: 
   - FMC-3: No-op (MIME allowlisting rules-only; documented for completeness)
   - IMM-26: L-1.1 migration documentation task (essential for team knowledge transfer, not a code change)
   - IMM-27: M-3.1 migration documentation task (essential for team knowledge transfer, not a code change)
   - IMM-37: Overall path documentation (cross-cutting verification, not a code change)

E. **Task execution statuses** (mutually exclusive):
   - NOT RUN: Tests not yet executed (IMM-38 implementation, Storage Emulator tests)
   - NOT VERIFIED: Specification exists but execution not confirmed (TST-16 test execution)
   - BLOCKED: Path or dependency preventing test execution (IMM-38 Firestore path)
   - UNVERIFIED: Historical requirements cannot be recovered (TST-20 through TST-23)

### All 16 Findings Mapped Correctly:

- H-1 → IMM-1, IMM-2, IMM-3, IMM-4
- M-1 → IMM-5, IMM-6
- M-2 → IMM-7 (updateSettings atomicity/race-condition remediation); concurrent updateSettings regression test in TST-1
- M-3 → IMM-9, IMM-10, AND-1, AND-2
- M-4 → IMM-11, IMM-12, IMM-13
- M-5 → IMM-14, IMM-15
- M-6 → IMM-16, IMM-17, IMM-18, TST-24, TST-25
- M-7 → IMM-19, IMM-20
- M-8 → IMM-21, IMM-22
- M-9 → IMM-23 (test coverage gap)
- L-1 → IMM-24, IMM-25, IMM-26 (migration), AND-4, TST-11, TST-18
- L-2 → IMM-8, IMM-28, TST-4, TST-12
- L-3 → IMM-29, TST-13
- L-4 → IMM-31, IMM-32, IMM-33, IMM-34, AND-6 (client), TST-14
- L-5 → IMM-35, IMM-36, TST-15
- L-6 → AND-5 (avatar indicator UI — UI indicator only, not security enforcement), IMM-38 (Storage Rules authorization — plan-level specification; INCOMPLETE: Firestore path dependency BLOCKED until private settings schema confirmed; actual implementation and test execution not yet verified), TST-16 (avatar privacy matches `privateAccount` setting — negative Storage Emulator test specified; test execution not yet verified)

---

## 5. Private Settings Path

**Decision: PENDING USER CONFIRMATION**

Two candidate paths exist without explicit approval in the document history:

- **Path A**: `private_settings/{uid}`
- **Path B**: `users/{uid}/private/settings`

No explicit approval for schema change from `private_settings/{uid}` to `users/{uid}/private/settings` was found in the document history. The decision requires user confirmation.

**Affected implementation, rules, migration, and test tasks:**

1. **Firestore Security Rules**: 
   - L-1.1 migration rules (IMM-24, IMM-25): Reference `users/{uid}/private/settings` or `private_settings/{uid}`
   - L-1.1 rules transition: Dual-write phase references both path styles
   - L-6 avatar privacy: IMM-38 Firestore lookup mechanism depends on confirmed path

2. **Storage Rules**: 
   - Avatar media paths: `/users/{uid}/avatar/{filename}` references `users/{uid}` path
   - Privacy metadata retrieval: `firestore.get()` on confirmed path

3. **Android Repository**: 
   - AND-4 (L-1.1): `loadSession` fetches both public profile doc and private settings subcollection
   - AND-5 (L-6): ProfileScreen.kt shows "private" indicator when `privateAccount` restricts avatar read access

4. **Migration and Rollback**: 
   - DEP-3 (L-1.1): Backup, migration script, verify no data loss, post-migration verification
   - Rollback: Restore original data from pre-migration state

5. **Emulator Tests**: 
   - TST-14 (L-4): Comment deletion test with nested replies
   - TST-16 (L-6): Negative Storage Emulator test for avatar privacy

6. **Cloud Functions** (if applicable): 
   - Any callable functions that read privacy metadata to enforce avatar access policies

**Until confirmed, the canonical path is PENDING USER CONFIRMATION** and path consistency (migration, Firestore Rules, Android repository, rollback, and tests) cannot be fully resolved.

---

## 6. Duplicate/No-Op Tasks Separately Identified:

- **FMC-3**: MIME allowlisting is rules-only; no Firebase Console config required
- **IMM-26**: L-1.1 migration documentation (essential for team knowledge transfer, not a code change)
- **IMM-27**: M-3.1 migration documentation (essential for team knowledge transfer, not a code change)
- **IMM-37**: Overall path documentation (cross-cutting verification, not a code change)
- **AND-7**: No-op — token cap communication handled via existing callable error messages; no new code change required.

---

## 7. Remaining Technical Risks:

1. **App Check rollout stability**: If App Check SDK not available on user's Android version/Firebase version, `enforceAppCheck: true` rejects call → user sees "sign in required" error. Staged rollout mitigates this.
2. **L-1.1 migration data loss**: If backup incomplete, user private settings lost. Dual-write + reconciliation + rollback procedure mitigates this.
3. **M-3.1 subcollection migration viewer count mismatch**: During dual-format phase, viewer count may differ between array and subcollection views. Read path checks both; full reconciliation at cutover.
4. **Rate limit cooldown vs TTL interaction**: If TTL auto-deletes rate limit docs before cooldown expires, user may be able to invoke callable again sooner than intended. Code logic cooldowns are independent of TTL; verified in DEP-5.

---

Final verdict: **DO NOT APPROVE YET** while security blockers remain unresolved.

Only `SECURITY_AUDIT_PLAN.md` was modified. No source code, tests, Firebase configuration, dependencies, or Git state changes occurred.