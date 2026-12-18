/* eslint-disable no-console */
/**
 * Cloud Functions integration tests for Pulse.
 *
 * Runs against the local Firebase Emulator Suite (Auth, Firestore, Functions):
 *   cd rules-tests && npm run test:functions
 */
const fs = require("fs");
const path = require("path");
const assert = require("assert");
const {
  initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");
const {
  doc,
  setDoc,
  getDoc,
  updateDoc,
  deleteDoc,
  collection,
  getDocs,
  query,
  where,
  limit,
  writeBatch,
} = require("firebase/firestore");
const { initializeApp } = require("firebase/app");
const {
  getAuth,
  connectAuthEmulator,
  createUserWithEmailAndPassword,
  signOut,
} = require("firebase/auth");
const {
  getFunctions,
  connectFunctionsEmulator,
  httpsCallable,
} = require("firebase/functions");

const projectId = "demo-pulse";
const runId = Date.now().toString(36);
let passed = 0;
let failed = 0;
const failures = [];

async function test(name, fn) {
  try {
    await fn();
    passed += 1;
    console.log(`  PASS  ${name}`);
  } catch (error) {
    failed += 1;
    failures.push({ name, error });
    console.log(`  FAIL  ${name}\n        ${error.message}`);
  }
}

function hostPort(envName, fallback) {
  const raw = process.env[envName] || fallback;
  const cleaned = raw.replace(/^https?:\/\//, "");
  const [host, port] = cleaned.split(":");
  return { host, port: Number(port) };
}

async function expectFailure(promise, codePart) {
  let error = null;
  try {
    await promise;
  } catch (caught) {
    error = caught;
  }
  assert.ok(error, "expected callable to reject");
  const code = String(error.code || "");
  assert.ok(
    code.includes(codePart),
    `expected ${codePart}, got ${code}: ${error.message}`,
  );
  return error;
}

async function waitFor(predicate, timeoutMs = 10000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    if (await predicate()) return true;
    await new Promise((resolve) => setTimeout(resolve, 300));
  }
  return false;
}

async function main() {
  const root = path.resolve(__dirname, "..");
  const firestore = hostPort("FIRESTORE_EMULATOR_HOST", "127.0.0.1:8080");
  const testEnv = await initializeTestEnvironment({
    projectId,
    firestore: {
      host: firestore.host,
      port: firestore.port,
      rules: fs.readFileSync(path.join(root, "firestore.rules"), "utf8"),
    },
  });
  await testEnv.clearFirestore();

  const appConfig = {
    apiKey: "demo-key",
    authDomain: `${projectId}.firebaseapp.com`,
    projectId,
  };

  async function createUser(label) {
    const app = initializeApp(appConfig, `pulse-fn-${label}-${runId}`);
    const auth = getAuth(app);
    connectAuthEmulator(auth, "http://127.0.0.1:9099", {
      disableWarnings: true,
    });
    const email = `${label}-${runId}@pulse.test`;
    await createUserWithEmailAndPassword(auth, email, "Password123!");
    const uid = auth.currentUser.uid;
    const functions = getFunctions(app);
    connectFunctionsEmulator(functions, "127.0.0.1", 5001);
    const call = async (name, data = {}) => {
      const result = await httpsCallable(functions, name)(data);
      return result.data;
    };
    return { label, app, auth, uid, call };
  }

  async function adminGet(pathString) {
    let result = null;
    await testEnv.withSecurityRulesDisabled(async (context) => {
      result = await getDoc(doc(context.firestore(), pathString));
    });
    return result;
  }

  async function adminSet(pathString, data) {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await setDoc(doc(context.firestore(), pathString), data);
    });
  }

  async function adminUpdate(pathString, data) {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await updateDoc(doc(context.firestore(), pathString), data);
    });
  }

  async function adminDelete(pathString) {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await deleteDoc(doc(context.firestore(), pathString));
    });
  }

  async function adminQuery(collectionName, field, value) {
    let docs = [];
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const snap = await getDocs(
        query(
          collection(context.firestore(), collectionName),
          where(field, "==", value),
          limit(50),
        ),
      );
      docs = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    });
    return docs;
  }

  const userA = await createUser("a");
  const userB = await createUser("b");
  const userC = await createUser("c");
  const userD = await createUser("d");

  console.log("\nProfile and username registration");

  await test("registerProfile creates profile and username reservation atomically", async () => {
    const result = await userA.call("registerProfile", {
      displayName: "Alice Adams",
      username: "  Alice  ",
    });
    assert.strictEqual(result.username, "alice");
    const profile = await adminGet(`users/${userA.uid}`);
    assert.ok(profile.exists());
    assert.strictEqual(profile.get("username"), "alice");
    assert.strictEqual(profile.get("isVerified"), false);
    assert.strictEqual(profile.get("privateAccount"), false);
    const reservation = await adminGet("usernames/alice");
    assert.ok(reservation.exists());
    assert.strictEqual(reservation.get("uid"), userA.uid);
  });

  await test("registerProfile rejects duplicate username without orphan documents", async () => {
    await expectFailure(
      userB.call("registerProfile", {
        displayName: "Bob Brown",
        username: "alice",
      }),
      "already-exists",
    );
    const bobProfile = await adminGet(`users/${userB.uid}`);
    assert.strictEqual(bobProfile.exists(), false);
    const reservation = await adminGet("usernames/alice");
    assert.strictEqual(reservation.get("uid"), userA.uid);
  });

  await test("registerProfile validates inputs and rejects profile overwrite", async () => {
    await expectFailure(
      userB.call("registerProfile", { displayName: "B", username: "bob" }),
      "invalid-argument",
    );
    await expectFailure(
      userB.call("registerProfile", { displayName: "Bob Brown", username: "a" }),
      "invalid-argument",
    );
    await expectFailure(
      userA.call("registerProfile", {
        displayName: "Alice Again",
        username: "alice2",
      }),
      "already-exists",
    );
    const result = await userB.call("registerProfile", {
      displayName: "Bob Brown",
      username: "bob",
    });
    assert.strictEqual(result.username, "bob");
  });

  await adminSet(`users/${userC.uid}`, {
    username: "carol", usernameLower: "carol",
    displayName: "Carol Clark", displayNameLower: "carol clark",
    bio: "", avatarUrl: "", privateAccount: true,
    activityNotifications: true, darkTheme: false, isVerified: false,
  });
  await adminSet("usernames/carol", { uid: userC.uid, username: "carol" });
  await adminSet(`users/${userD.uid}`, {
    username: "dave", usernameLower: "dave",
    displayName: "Dave Diaz", displayNameLower: "dave diaz",
    bio: "", avatarUrl: "", privateAccount: false,
    activityNotifications: true, darkTheme: false, isVerified: false,
  });
  await adminSet("usernames/dave", { uid: userD.uid, username: "dave" });
  const userE = await createUser("e");
  await adminSet(`users/${userE.uid}`, {
    username: "eve", usernameLower: "eve",
    displayName: "Eve Evans", displayNameLower: "eve evans",
    bio: "", avatarUrl: "", privateAccount: false,
    activityNotifications: false, darkTheme: false, isVerified: false,
  });
  await adminSet("usernames/eve", { uid: userE.uid, username: "eve" });

  await test("updateProfile renames atomically and preserves reservations on conflict", async () => {
    const renamed = await userA.call("updateProfile", {
      displayName: "Alice A.",
      username: "alice_new",
      bio: "New bio",
      avatarUrl: "https://example.com/a.jpg",
    });
    assert.strictEqual(renamed.username, "alice_new");
    assert.strictEqual((await adminGet("usernames/alice_new")).get("uid"), userA.uid);
    assert.strictEqual((await adminGet("usernames/alice")).exists(), false);

    await expectFailure(
      userA.call("updateProfile", {
        displayName: "Alice B.",
        username: "bob",
        bio: "should not stick",
        avatarUrl: "https://example.com/a.jpg",
      }),
      "already-exists",
    );
    const profile = await adminGet(`users/${userA.uid}`);
    assert.strictEqual(profile.get("username"), "alice_new");
    assert.strictEqual(profile.get("displayName"), "Alice A.");
    assert.strictEqual((await adminGet("usernames/alice_new")).get("uid"), userA.uid);
    assert.strictEqual((await adminGet("usernames/bob")).get("uid"), userB.uid);
  });

  console.log("\nPrivate-account settings and post reconciliation");

  await test("updateSettings reconciles more than 500 posts and respects ordering", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const db = context.firestore();
      for (let offset = 0; offset < 505; offset += 400) {
        const batch = writeBatch(db);
        for (let i = offset; i < Math.min(offset + 400, 505); i += 1) {
          batch.set(doc(db, `posts/carolBulk_${i}`), {
            authorId: userC.uid,
            mediaUrl: "https://example.com/bulk.jpg",
            mediaType: "image",
            caption: `bulk ${i}`,
            visibility: "private",
            likeCount: 0,
            commentCount: 0,
          });
        }
        await batch.commit();
      }
    });

    await userC.call("updateSettings", {
      privateAccount: false,
      activityNotifications: true,
      darkTheme: true,
    });
    let carol = await adminGet(`users/${userC.uid}`);
    assert.strictEqual(carol.get("privateAccount"), false);
    assert.strictEqual(carol.get("darkTheme"), true);
    let posts = await adminQuery("posts", "authorId", userC.uid);
    assert.strictEqual(posts.length, 50, "sanity query window");
    let allPublic = false;
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const snap = await getDocs(
        query(
          collection(context.firestore(), "posts"),
          where("authorId", "==", userC.uid),
          limit(600),
        ),
      );
      allPublic = snap.size === 505 &&
        snap.docs.every((d) => d.get("visibility") === "public");
    });
    assert.strictEqual(allPublic, true, "all 505 posts must be public");

    await userC.call("updateSettings", {
      privateAccount: true,
      activityNotifications: true,
      darkTheme: false,
    });
    carol = await adminGet(`users/${userC.uid}`);
    assert.strictEqual(carol.get("privateAccount"), true);
    let allPrivate = false;
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const snap = await getDocs(
        query(
          collection(context.firestore(), "posts"),
          where("authorId", "==", userC.uid),
          limit(600),
        ),
      );
      allPrivate = snap.size === 505 &&
        snap.docs.every((d) => d.get("visibility") === "private");
    });
    assert.strictEqual(allPrivate, true, "all 505 posts must be private");
  });

  await test("getExplorePostIds hides stale public posts from private accounts", async () => {
    await adminSet("posts/explorePublicImage", {
      authorId: userD.uid,
      mediaUrl: "https://example.com/public.jpg",
      mediaType: "image",
      caption: "public",
      visibility: "public",
      likeCount: 0,
      commentCount: 0,
    });
    await adminSet("posts/explorePublicVideo", {
      authorId: userD.uid,
      mediaUrl: "https://example.com/public.mp4",
      mediaType: "video",
      caption: "video",
      visibility: "public",
      likeCount: 0,
      commentCount: 0,
    });
    await adminSet("posts/exploreCarolStale", {
      authorId: userC.uid,
      mediaUrl: "https://example.com/stale.jpg",
      mediaType: "image",
      caption: "stale",
      visibility: "public",
      likeCount: 0,
      commentCount: 0,
    });

    const explore = await userB.call("getExplorePostIds", { kind: "explore" });
    assert.ok(explore.ids.includes("explorePublicImage"));
    assert.ok(!explore.ids.includes("exploreCarolStale"));
    const reels = await userB.call("getExplorePostIds", { kind: "reels" });
    assert.ok(reels.ids.includes("explorePublicVideo"));
    assert.ok(!reels.ids.includes("explorePublicImage"));
    await expectFailure(
      userB.call("getExplorePostIds", { kind: "bogus" }),
      "invalid-argument",
    );
  });

  console.log("\nLikes, comments, and notifications");

  await adminSet("posts/alicePost", {
    authorId: userA.uid,
    mediaUrl: "https://example.com/post.jpg",
    mediaType: "image",
    caption: "hello",
    visibility: "public",
    likeCount: 0,
    commentCount: 0,
  });

  await test("toggleLike atomically updates markers/count and notifies once", async () => {
    const first = await userB.call("toggleLike", { postId: "alicePost" });
    assert.strictEqual(first.liked, true);
    assert.strictEqual(first.likeCount, 1);
    const post = await adminGet("posts/alicePost");
    assert.strictEqual(post.get("likeCount"), 1);
    assert.strictEqual((await adminGet(`posts/alicePost/likes/${userB.uid}`)).exists(), true);
    assert.strictEqual((await adminGet(`users/${userB.uid}/likes/alicePost`)).exists(), true);
    let notifications = await adminQuery(
      `users/${userA.uid}/notifications`,
      "type",
      "like",
    );
    assert.strictEqual(notifications.length, 1);
    assert.strictEqual(notifications[0].actorId, userB.uid);

    // Like -> unlike -> like quickly must not produce a duplicate push.
    const second = await userB.call("toggleLike", { postId: "alicePost" });
    assert.strictEqual(second.liked, false);
    assert.strictEqual(second.likeCount, 0);
    assert.strictEqual((await adminGet(`posts/alicePost/likes/${userB.uid}`)).exists(), false);
    const third = await userB.call("toggleLike", { postId: "alicePost" });
    assert.strictEqual(third.liked, true);
    assert.strictEqual(third.likeCount, 1);
    notifications = await adminQuery(
      `users/${userA.uid}/notifications`,
      "type",
      "like",
    );
    assert.strictEqual(notifications.length, 1, "throttled like must not spam");
  });

  await test("respects activityNotifications=false when creating notifications", async () => {
    await adminSet("posts/evePost", {
      authorId: userE.uid,
      mediaUrl: "https://example.com/eve.jpg",
      mediaType: "image",
      caption: "eve",
      visibility: "public",
      likeCount: 0,
      commentCount: 0,
    });
    const like = await userB.call("toggleLike", { postId: "evePost" });
    assert.strictEqual(like.liked, true);
    let notificationCount = -1;
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const snap = await getDocs(
        collection(context.firestore(), `users/${userE.uid}/notifications`),
      );
      notificationCount = snap.size;
    });
    assert.strictEqual(notificationCount, 0);
  });

  await test("private post likes/comments are denied to non-followers and allowed to followers", async () => {
    await adminSet(`posts/${userC.uid}_private`, {
      authorId: userC.uid,
      mediaUrl: "https://example.com/private.jpg",
      mediaType: "image",
      caption: "private",
      visibility: "private",
      likeCount: 0,
      commentCount: 0,
    });
    await expectFailure(
      userD.call("toggleLike", { postId: `${userC.uid}_private` }),
      "permission-denied",
    );
    await expectFailure(
      userD.call("createComment", {
        postId: `${userC.uid}_private`,
        text: "should fail",
      }),
      "permission-denied",
    );
    await adminSet(`follows/${userA.uid}_${userC.uid}`, {
      followerId: userA.uid,
      followingId: userC.uid,
      status: "accepted",
    });
    const liked = await userA.call("toggleLike", { postId: `${userC.uid}_private` });
    assert.strictEqual(liked.liked, true);
    const comment = await userA.call("createComment", {
      postId: `${userC.uid}_private`,
      text: "follower comment",
    });
    assert.strictEqual(comment.commentCount, 1);
  });

  await test("createComment validates parents and deleteComment enforces ownership", async () => {
    await adminSet("posts/otherPost", {
      authorId: userD.uid,
      mediaUrl: "https://example.com/other.jpg",
      mediaType: "image",
      caption: "other",
      visibility: "public",
      likeCount: 0,
      commentCount: 0,
    });
    const first = await userB.call("createComment", {
      postId: "alicePost",
      text: "top level",
    });
    assert.strictEqual(first.commentCount, 1);
    await adminSet("posts/otherPost/comments/otherComment", {
      authorId: userD.uid,
      text: "other",
    });
    await expectFailure(
      userB.call("createComment", {
        postId: "alicePost",
        text: "bad reply",
        parentId: "otherComment",
      }),
      "failed-precondition",
    );
    const reply = await userB.call("createComment", {
      postId: "alicePost",
      text: "reply",
      parentId: first.commentId,
    });
    assert.strictEqual(reply.commentCount, 2);
    await expectFailure(
      userD.call("deleteComment", {
        postId: "alicePost",
        commentId: first.commentId,
      }),
      "permission-denied",
    );
    const removed = await userB.call("deleteComment", {
      postId: "alicePost",
      commentId: first.commentId,
    });
    assert.strictEqual(removed.commentCount, 0);
    assert.strictEqual(removed.removedIds.length, 2);
    assert.strictEqual(removed.latestCommentText, "");
  });

  await test("sendActivityPush trigger deletes invalid or disabled notifications", async () => {
    await adminSet(`users/${userA.uid}/notifications/invalidType`, {
      actorId: userB.uid,
      type: "bogus",
      text: "bad",
      read: false,
      handled: false,
    });
    await adminSet(`users/${userE.uid}/notifications/disabledRecipient`, {
      actorId: userB.uid,
      type: "like",
      text: "should be removed",
      read: false,
      handled: false,
    });
    const invalidRemoved = await waitFor(async () => {
      const snap = await adminGet(`users/${userA.uid}/notifications/invalidType`);
      return !snap.exists();
    });
    const disabledRemoved = await waitFor(async () => {
      const snap = await adminGet(`users/${userE.uid}/notifications/disabledRecipient`);
      return !snap.exists();
    });
    assert.strictEqual(invalidRemoved, true, "invalid notification should be deleted");
    assert.strictEqual(disabledRemoved, true, "disabled recipient notification should be deleted");
  });

  await test("deletePost requires ownership and cleans subcollections", async () => {
    await adminSet("posts/deleteMe", {
      authorId: userD.uid,
      mediaUrl: "https://example.com/delete.jpg",
      mediaType: "image",
      caption: "delete",
      visibility: "public",
      likeCount: 0,
      commentCount: 0,
    });
    await adminSet("posts/deleteMe/comments/c1", {
      authorId: userA.uid,
      text: "comment",
    });
    await adminSet(`posts/deleteMe/likes/${userA.uid}`, { createdAt: null });
    await adminSet(`users/${userA.uid}/likes/deleteMe`, { createdAt: null });
    await expectFailure(
      userA.call("deletePost", { postId: "deleteMe" }),
      "permission-denied",
    );
    const result = await userD.call("deletePost", { postId: "deleteMe" });
    assert.strictEqual(result.deleted, true);
    assert.strictEqual((await adminGet("posts/deleteMe")).exists(), false);
    assert.strictEqual((await adminGet("posts/deleteMe/comments/c1")).exists(), false);
    assert.strictEqual((await adminGet(`posts/deleteMe/likes/${userA.uid}`)).exists(), false);
    assert.strictEqual((await adminGet(`users/${userA.uid}/likes/deleteMe`)).exists(), false);
  });

  console.log("\nFollows and connections");

  await test("toggleFollow enforces privacy and respondFollowRequest is recipient-only", async () => {
    const publicFollow = await userB.call("toggleFollow", { userId: userD.uid });
    assert.strictEqual(publicFollow.status, "accepted");
    const edge = await adminGet(`follows/${userB.uid}_${userD.uid}`);
    assert.strictEqual(edge.get("status"), "accepted");
    await expectFailure(
      userB.call("toggleFollow", { userId: userB.uid }),
      "invalid-argument",
    );

    // Dave removes the accepted edge, then Carol's pending request is tested.
    await userB.call("toggleFollow", { userId: userD.uid });
    const pending = await userD.call("toggleFollow", { userId: userC.uid });
    assert.strictEqual(pending.status, "pending");
    const pendingEdge = await adminGet(`follows/${userD.uid}_${userC.uid}`);
    assert.strictEqual(pendingEdge.get("status"), "pending");
    const carolNotifs = await adminQuery(
      `users/${userC.uid}/notifications`,
      "type",
      "follow_request",
    );
    assert.strictEqual(carolNotifs.length, 1);

    // A non-recipient cannot accept Dave's request to Carol.
    let nonRecipientRejected = false;
    try {
      const response = await userA.call("respondFollowRequest", {
        actorId: userD.uid,
        accept: true,
        notificationId: carolNotifs[0].id,
      });
      nonRecipientRejected = response.status !== "accepted";
    } catch (error) {
      nonRecipientRejected = String(error.code || error.message).includes("permission-denied");
    }
    assert.strictEqual(nonRecipientRejected, true);
    assert.strictEqual(
      (await adminGet(`follows/${userD.uid}_${userC.uid}`)).get("status"),
      "pending",
    );
    const accepted = await userC.call("respondFollowRequest", {
      actorId: userD.uid,
      accept: true,
      notificationId: carolNotifs[0].id,
    });
    assert.strictEqual(accepted.status, "accepted");
    assert.strictEqual(
      (await adminGet(`follows/${userD.uid}_${userC.uid}`)).get("status"),
      "accepted",
    );
  });

  await test("getConnections gates private graphs and returns accepted lists only", async () => {
    await adminSet(`follows/${userB.uid}_${userC.uid}`, {
      followerId: userB.uid,
      followingId: userC.uid,
      status: "pending",
    });
    await expectFailure(
      userB.call("getConnections", { userId: userC.uid, kind: "followers" }),
      "permission-denied",
    );
    const followerCounts = await userA.call("getConnections", {
      userId: userC.uid,
      kind: "counts",
    });
    assert.ok(followerCounts.followers >= 1);
    const followers = await userA.call("getConnections", {
      userId: userC.uid,
      kind: "followers",
    });
    assert.ok(followers.ids.includes(userA.uid));
    assert.ok(followers.ids.includes(userD.uid));
    assert.ok(!followers.ids.includes(userB.uid), "pending request must not count");
    const own = await userC.call("getConnections", {
      userId: userC.uid,
      kind: "following",
    });
    assert.ok(Array.isArray(own.ids));
    await expectFailure(
      userB.call("getConnections", { userId: userC.uid, kind: "bogus" }),
      "invalid-argument",
    );
  });

  console.log("\nChats and messages");

  await test("chat creation and messaging enforce deterministic ids and unread counters", async () => {
    const created = await userA.call("getOrCreateChat", { peerId: userB.uid });
    const chatId = [userA.uid, userB.uid].sort().join("_");
    assert.strictEqual(created.chatId, chatId);
    await expectFailure(
      userA.call("getOrCreateChat", { peerId: userA.uid }),
      "invalid-argument",
    );
    await expectFailure(
      userA.call("getOrCreateChat", { peerId: "missing-peer" }),
      "not-found",
    );

    await expectFailure(
      userA.call("sendMessage", {
        peerId: userB.uid,
        chatId: "wrong_chat_id",
        text: "hi",
      }),
      "invalid-argument",
    );
    const first = await userA.call("sendMessage", {
      peerId: userB.uid,
      chatId,
      text: " hello bob ",
    });
    assert.strictEqual(first.text, "hello bob");
    const second = await userA.call("sendMessage", {
      peerId: userB.uid,
      chatId,
      text: "second",
    });
    assert.ok(second.messageId);
    let chat = await adminGet(`chats/${chatId}`);
    assert.strictEqual(chat.get("lastMessage"), "second");
    assert.strictEqual(chat.get("lastSenderId"), userA.uid);
    assert.strictEqual(chat.get("unread")[userB.uid], 2);
    assert.strictEqual(chat.get("unread")[userA.uid], 0);
    assert.deepStrictEqual(
      [...chat.get("participants")].sort(),
      [userA.uid, userB.uid].sort(),
    );
    const messages = await adminGet(`chats/${chatId}/messages/${second.messageId}`);
    assert.strictEqual(messages.get("senderId"), userA.uid);

    await expectFailure(
      userD.call("sendMessage", {
        peerId: userB.uid,
        chatId,
        text: "intrude",
      }),
      "invalid-argument",
    );
    await expectFailure(
      userD.call("markChatRead", { chatId }),
      "permission-denied",
    );
    await userB.call("markChatRead", { chatId });
    chat = await adminGet(`chats/${chatId}`);
    assert.strictEqual(chat.get("unread")[userB.uid], 0);
    assert.strictEqual(chat.get("unread")[userA.uid], 0);
  });

  console.log("\nDevice token registry");

  await test("push token registration transfers ownership and removal is owner-scoped", async () => {
    const token = `token-${runId}`;
    await userA.call("registerPushToken", { token });
    let tokenDoc = await adminGet(`deviceTokens/${token}`);
    assert.strictEqual(tokenDoc.get("uid"), userA.uid);
    await userB.call("registerPushToken", { token });
    tokenDoc = await adminGet(`deviceTokens/${token}`);
    assert.strictEqual(tokenDoc.get("uid"), userB.uid);
    const denied = await userA.call("unregisterPushToken", { token });
    assert.strictEqual(denied.removed, false);
    assert.ok((await adminGet(`deviceTokens/${token}`)).exists());
    const removed = await userB.call("unregisterPushToken", { token });
    assert.strictEqual(removed.removed, true);
    assert.strictEqual((await adminGet(`deviceTokens/${token}`)).exists(), false);
    await expectFailure(
      userA.call("registerPushToken", { token: "" }),
      "invalid-argument",
    );
  });

  await Promise.all([userA, userB, userC, userD, userE].map((u) => signOut(u.auth).catch(() => null)));
  await testEnv.cleanup();
  console.log(`\n${passed} passed, ${failed} failed`);
  if (failed > 0) {
    failures.forEach(({ name, error }) => console.error(`- ${name}: ${error.message}`));
    process.exit(1);
  }
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
