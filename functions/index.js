const crypto = require("crypto");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const {
  getFirestore,
  FieldPath,
  FieldValue,
  Timestamp,
} = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const db = () => getFirestore();

const USERNAME_REGEX = /^[a-z0-9._]{3,24}$/;
const NOTIFICATION_TYPES = ["like", "comment", "follow", "follow_request", "mention"];
const NOTIFICATION_COOLDOWNS_MS = {
  like: 10 * 60 * 1000,
  comment: 30 * 1000,
  follow: 10 * 60 * 1000,
  follow_request: 10 * 60 * 1000,
  mention: 30 * 1000,
};

// ---------------------------------------------------------------------------
// Validation and shared helpers
// ---------------------------------------------------------------------------

function requireAuth(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  return request.auth.uid;
}

function dataObject(request) {
  return request.data && typeof request.data === "object" && !Array.isArray(request.data)
    ? request.data
    : {};
}

function requireId(value, field, maxLength = 200) {
  if (
    typeof value !== "string" ||
    value.length === 0 ||
    value.length > maxLength ||
    value.includes("/") ||
    value === "." ||
    value === ".."
  ) {
    throw new HttpsError("invalid-argument", `Invalid ${field}.`);
  }
  return value;
}

function requireBoolean(value, field) {
  if (typeof value !== "boolean") {
    throw new HttpsError("invalid-argument", `Invalid ${field}.`);
  }
  return value;
}

function requireText(value, field, minLength, maxLength, trim = true) {
  if (typeof value !== "string") {
    throw new HttpsError("invalid-argument", `Invalid ${field}.`);
  }
  const text = trim ? value.trim() : value;
  if (text.length < minLength || text.length > maxLength) {
    throw new HttpsError("invalid-argument", `Invalid ${field}.`);
  }
  return text;
}

function normalizeUsername(raw) {
  if (typeof raw !== "string") {
    throw new HttpsError("invalid-argument", "Choose a valid username.");
  }
  const username = raw.trim().toLowerCase();
  if (
    !USERNAME_REGEX.test(username) ||
    username.startsWith(".") ||
    username.endsWith(".") ||
    username.includes("..")
  ) {
    throw new HttpsError("invalid-argument", "Choose a valid username.");
  }
  return username;
}

function validateDisplayName(raw) {
  const displayName = requireText(raw, "display name", 2, 60);
  return displayName;
}

function validateBio(raw) {
  if (typeof raw !== "string") {
    throw new HttpsError("invalid-argument", "Invalid bio.");
  }
  if (raw.trim().length > 160) {
    throw new HttpsError("invalid-argument", "Bio is too long.");
  }
  return raw.trim();
}

function validateAvatarUrl(raw) {
  if (typeof raw !== "string") {
    throw new HttpsError("invalid-argument", "Invalid avatar URL.");
  }
  const avatarUrl = raw.trim();
  if (avatarUrl.length > 2048) {
    throw new HttpsError("invalid-argument", "Invalid avatar URL.");
  }
  if (avatarUrl.length > 0 && !/^https:\/\//i.test(avatarUrl)) {
    throw new HttpsError("invalid-argument", "Invalid avatar URL.");
  }
  return avatarUrl;
}

async function followAccepted(reader, followerId, followingId) {
  const snap = await reader
    .collection("follows")
    .doc(`${followerId}_${followingId}`)
    .get();
  return snap.exists && snap.get("status") === "accepted";
}

async function userHasAccessToPost(reader, uid, post, author) {
  if (!author) return false;
  if (post.authorId === uid) return true;
  if (await followAccepted(reader, uid, post.authorId)) return true;
  return author.privateAccount !== true && post.visibility === "public";
}

async function txReadAccessiblePost(tx, firestore, uid, postId) {
  const postRef = firestore.collection("posts").doc(postId);
  const postSnap = await tx.get(postRef);
  if (!postSnap.exists) {
    throw new HttpsError("not-found", "This post is no longer available.");
  }
  const post = postSnap.data() || {};
  if (post.authorId !== uid) {
    const authorSnap = await tx.get(
      firestore.collection("users").doc(post.authorId),
    );
    const author = authorSnap.exists ? authorSnap.data() : null;
    let allowed = author != null &&
      author.privateAccount !== true &&
      post.visibility === "public";
    if (!allowed) {
      const followSnap = await tx.get(
        firestore
          .collection("follows")
          .doc(`${uid}_${post.authorId}`),
      );
      allowed = followSnap.exists && followSnap.get("status") === "accepted";
    }
    if (!allowed) {
      throw new HttpsError(
        "permission-denied",
        "You don't have permission to view this post.",
      );
    }
  }
  return { postRef, postSnap, post };
}

async function createActivityNotification(
  firestore,
  { recipientId, actorId, type, text, postId, commentId, targetKey },
) {
  if (!recipientId || recipientId === actorId) return null;
  if (!NOTIFICATION_TYPES.includes(type)) return null;

  const recipientSnap = await firestore
    .collection("users")
    .doc(recipientId)
    .get();
  if (!recipientSnap.exists) return null;
  if (recipientSnap.get("activityNotifications") === false) return null;

  const cooldown =
    NOTIFICATION_COOLDOWNS_MS[type] ?? NOTIFICATION_COOLDOWNS_MS.mention;
  const throttleKey = crypto
    .createHash("sha256")
    .update(`${recipientId}|${actorId}|${type}|${targetKey || postId || commentId || ""}`)
    .digest("hex");
  const throttleRef = firestore.collection("rateLimits").doc(throttleKey);
  const now = Date.now();

  const allowed = await firestore.runTransaction(async (tx) => {
    const throttleSnap = await tx.get(throttleRef);
    if (throttleSnap.exists) {
      const expiresAt = throttleSnap.get("expiresAt");
      if (expiresAt instanceof Timestamp && expiresAt.toMillis() > now) {
        return false;
      }
    }
    tx.set(throttleRef, {
      expiresAt: Timestamp.fromMillis(now + cooldown),
      updatedAt: FieldValue.serverTimestamp(),
    });
    return true;
  });
  if (!allowed) return null;

  const payload = {
    actorId,
    type,
    text: String(text || "").slice(0, 300),
    read: false,
    handled: false,
    createdAt: FieldValue.serverTimestamp(),
  };
  if (postId) payload.postId = postId;
  if (commentId) payload.commentId = commentId;

  const notificationRef = firestore
    .collection("users")
    .doc(recipientId)
    .collection("notifications")
    .doc();
  await notificationRef.set(payload);
  return notificationRef.id;
}

function commentPreview(text) {
  return text.length > 80 ? `${text.slice(0, 77)}…` : text;
}

async function syncAuthorPostVisibility(firestore, uid, visibility) {
  // Default Firestore query order is document ID, so startAfter(lastDoc)
  // walks every author post without any 500-post cap and without loops.
  let lastDoc = null;
  for (;;) {
    let query = firestore
      .collection("posts")
      .where("authorId", "==", uid)
      .limit(400);
    if (lastDoc) query = query.startAfter(lastDoc);
    const snap = await query.get();
    if (snap.empty) break;

    const batch = firestore.batch();
    let writes = 0;
    snap.docs.forEach((doc) => {
      if (doc.get("visibility") !== visibility) {
        batch.update(doc.ref, { visibility });
        writes += 1;
      }
    });
    if (writes > 0) await batch.commit();

    lastDoc = snap.docs[snap.docs.length - 1];
    if (snap.size < 400) break;
  }
}

async function deleteQueryInBatches(firestore, collectionRef, onDelete) {
  for (;;) {
    const snap = await collectionRef.limit(400).get();
    if (snap.empty) break;
    const batch = firestore.batch();
    snap.docs.forEach((doc) => {
      if (onDelete) onDelete(batch, doc);
      else batch.delete(doc.ref);
    });
    await batch.commit();
    if (snap.size < 400) break;
  }
}

function chatIdFor(uidA, uidB) {
  return [uidA, uidB].sort().join("_");
}

function sessionParticipants(uid, peerId) {
  return [uid, peerId].sort();
}

// ---------------------------------------------------------------------------
// Profile and username registration (server-authoritative)
// ---------------------------------------------------------------------------

exports.registerProfile = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const displayName = validateDisplayName(data.displayName);
  const username = normalizeUsername(data.username);
  const firestore = db();

  const userRef = firestore.collection("users").doc(uid);
  const usernameRef = firestore.collection("usernames").doc(username);

  await firestore.runTransaction(async (tx) => {
    const existingUser = await tx.get(userRef);
    if (existingUser.exists) {
      throw new HttpsError("already-exists", "Profile already exists.");
    }
    const existingUsername = await tx.get(usernameRef);
    if (existingUsername.exists) {
      throw new HttpsError(
        "already-exists",
        "That username is already taken. Try another.",
      );
    }
    const now = FieldValue.serverTimestamp();
    tx.set(usernameRef, {
      uid,
      username,
      createdAt: now,
    });
    tx.set(userRef, {
      username,
      usernameLower: username,
      displayName,
      displayNameLower: displayName.toLowerCase(),
      bio: "",
      avatarUrl: "",
      privateAccount: false,
      activityNotifications: true,
      darkTheme: false,
      isVerified: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  return { uid, username, displayName };
});

exports.updateProfile = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const displayName = validateDisplayName(data.displayName);
  const username = normalizeUsername(data.username);
  const bio = validateBio(data.bio);
  const avatarUrl = validateAvatarUrl(data.avatarUrl);
  const firestore = db();

  const userRef = firestore.collection("users").doc(uid);
  const result = await firestore.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "Profile is not available.");
    }
    const oldUsername = String(userSnap.get("username") || "");
    const updates = {
      displayName,
      displayNameLower: displayName.toLowerCase(),
      bio,
      avatarUrl,
      updatedAt: FieldValue.serverTimestamp(),
    };

    if (username !== oldUsername) {
      const newUsernameRef = firestore.collection("usernames").doc(username);
      const oldUsernameRef = firestore.collection("usernames").doc(oldUsername);
      const newUsernameSnap = await tx.get(newUsernameRef);
      if (newUsernameSnap.exists) {
        throw new HttpsError(
          "already-exists",
          "That username is already taken. Try another.",
        );
      }
      const oldUsernameSnap = await tx.get(oldUsernameRef);
      if (oldUsernameSnap.exists) tx.delete(oldUsernameRef);
      tx.set(newUsernameRef, {
        uid,
        username,
        createdAt: FieldValue.serverTimestamp(),
      });
      updates.username = username;
      updates.usernameLower = username;
    }

    tx.update(userRef, updates);
    return { username, displayName, bio, avatarUrl };
  });

  return result;
});

// ---------------------------------------------------------------------------
// Settings and private-account visibility synchronization
// ---------------------------------------------------------------------------

exports.updateSettings = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const privateAccount = requireBoolean(data.privateAccount, "privateAccount");
  const activityNotifications = requireBoolean(
    data.activityNotifications,
    "activityNotifications",
  );
  const darkTheme = requireBoolean(data.darkTheme, "darkTheme");
  const firestore = db();
  const userRef = firestore.collection("users").doc(uid);
  const userSnap = await userRef.get();
  if (!userSnap.exists) {
    throw new HttpsError("not-found", "Profile is not available.");
  }

  const settingsUpdate = {
    activityNotifications,
    darkTheme,
    updatedAt: FieldValue.serverTimestamp(),
  };

  if (privateAccount) {
    // Lock reads via the author privacy flag first; then reconcile all posts.
    await userRef.update({ ...settingsUpdate, privateAccount: true });
    await syncAuthorPostVisibility(firestore, uid, "private");
  } else {
    // Publish post visibility while the account is still private (rules still
    // deny non-followers), then flip the account public last.
    await syncAuthorPostVisibility(firestore, uid, "public");
    await userRef.update({ ...settingsUpdate, privateAccount: false });
  }

  return { privateAccount, activityNotifications, darkTheme };
});

// ---------------------------------------------------------------------------
// Likes, comments, and post deletion
// ---------------------------------------------------------------------------

exports.toggleLike = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const postId = requireId(data.postId, "postId");
  const firestore = db();
  const postRef = firestore.collection("posts").doc(postId);
  const likeRef = postRef.collection("likes").doc(uid);
  const userLikeRef = firestore
    .collection("users")
    .doc(uid)
    .collection("likes")
    .doc(postId);

  // H-1: Per-UID rate limit check
  const rateLimited = await checkRateLimit(firestore, uid, "like");
  if (!rateLimited) {
    throw new HttpsError("resource-exhausted", "Rate limit exceeded. Try again later.");
  }

  const result = await firestore.runTransaction(async (tx) => {
    const { post } = await txReadAccessiblePost(tx, firestore, uid, postId);
    const likeSnap = await tx.get(likeRef);
    const currentCount = Math.max(0, Number(post.likeCount) || 0);
    const now = FieldValue.serverTimestamp();

    if (likeSnap.exists) {
      tx.delete(likeRef);
      tx.delete(userLikeRef);
      const nextCount = Math.max(0, currentCount - 1);
      tx.update(postRef, { likeCount: nextCount });
      return { liked: false, likeCount: nextCount, authorId: post.authorId };
    }

    tx.set(likeRef, { createdAt: now });
    tx.set(userLikeRef, { createdAt: now });
    const nextCount = currentCount + 1;
    tx.update(postRef, { likeCount: nextCount });
    return { liked: true, likeCount: nextCount, authorId: post.authorId };
  });

  if (result.liked) {
    await createActivityNotification(firestore, {
      recipientId: result.authorId,
      actorId: uid,
      type: "like",
      text: "liked your post.",
      postId,
      targetKey: postId,
    });
  }

  return { liked: result.liked, likeCount: result.likeCount };
});

exports.createComment = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const postId = requireId(data.postId, "postId");
  const text = requireText(data.text, "comment", 1, 1000);
  let parentId = null;
  if (data.parentId !== undefined && data.parentId !== null && data.parentId !== "") {
    parentId = requireId(data.parentId, "parentId");
  }
  const firestore = db();
  // H-1: Per-UID rate limit check
  const rateLimited = await checkRateLimit(firestore, uid, "comment");
  if (!rateLimited) {
    throw new HttpsError("resource-exhausted", "Rate limit exceeded. Try again later.");
  }
  const postRef = firestore.collection("posts").doc(postId);
  const commentRef = postRef.collection("comments").doc();

  const result = await firestore.runTransaction(async (tx) => {
    const { post } = await txReadAccessiblePost(tx, firestore, uid, postId);

    if (parentId) {
      const parentSnap = await tx.get(postRef.collection("comments").doc(parentId));
      if (!parentSnap.exists) {
        throw new HttpsError(
          "failed-precondition",
          "The comment you replied to is no longer available.",
        );
      }
    }

    const comment = {
      authorId: uid,
      text,
      createdAt: FieldValue.serverTimestamp(),
    };
    if (parentId) comment.parentId = parentId;
    tx.set(commentRef, comment);

    const commentCount = Math.max(0, Number(post.commentCount) || 0) + 1;
    tx.update(postRef, {
      commentCount,
      latestCommentText: text,
      latestCommentAuthorId: uid,
    });
    return { commentCount, latestCommentText: text, latestCommentAuthorId: uid, authorId: post.authorId };
  });

  await createActivityNotification(firestore, {
    recipientId: result.authorId,
    actorId: uid,
    type: "comment",
    text: `commented: “${commentPreview(text)}”`,
    postId,
    commentId: commentRef.id,
    targetKey: postId,
  });

  return {
    commentId: commentRef.id,
    commentCount: result.commentCount,
    latestCommentText: result.latestCommentText,
    latestCommentAuthorId: result.latestCommentAuthorId,
  };
});

exports.deleteComment = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const postId = requireId(data.postId, "postId");
  const commentId = requireId(data.commentId, "commentId");
  const firestore = db();
  const postRef = firestore.collection("posts").doc(postId);
  const commentRef = postRef.collection("comments").doc(commentId);

  const [postSnap, commentSnap] = await Promise.all([
    postRef.get(),
    commentRef.get(),
  ]);
  if (!postSnap.exists) {
    throw new HttpsError("not-found", "This post is no longer available.");
  }
  if (!commentSnap.exists) {
    throw new HttpsError("not-found", "This comment is no longer available.");
  }
  const post = postSnap.data() || {};
  const target = commentSnap.data() || {};
  const allowed = target.authorId === uid || post.authorId === uid;
  if (!allowed) {
    throw new HttpsError(
      "permission-denied",
      "You can only delete your own comments.",
    );
  }

  const repliesSnap = await postRef
    .collection("comments")
    .where("parentId", "==", commentId)
    .get();
  const removedIds = [commentId, ...repliesSnap.docs.map((doc) => doc.id)];
  const toDelete = [commentRef, ...repliesSnap.docs.map((doc) => doc.ref)];

  for (let i = 0; i < toDelete.length; i += 400) {
    const batch = firestore.batch();
    toDelete.slice(i, i + 400).forEach((ref) => batch.delete(ref));
    await batch.commit();
  }

  const countSnap = await postRef.collection("comments").count().get();
  const commentCount = countSnap.data().count;
  const latestSnap = await postRef
    .collection("comments")
    .orderBy("createdAt", "desc")
    .limit(1)
    .get();
  const latest = latestSnap.empty ? null : latestSnap.docs[0].data() || {};
  const latestCommentText = latest && typeof latest.text === "string" ? latest.text : "";
  const latestCommentAuthorId =
    latest && typeof latest.authorId === "string" ? latest.authorId : "";

  await postRef.update({
    commentCount,
    latestCommentText,
    latestCommentAuthorId,
  });

  return {
    removedIds,
    commentCount,
    latestCommentText,
    latestCommentAuthorId,
  };
});

exports.deletePost = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const postId = requireId(data.postId, "postId");
  const firestore = db();
  const postRef = firestore.collection("posts").doc(postId);
  const postSnap = await postRef.get();
  if (!postSnap.exists) {
    throw new HttpsError("not-found", "This post is no longer available.");
  }
  const post = postSnap.data() || {};
  if (post.authorId !== uid) {
    throw new HttpsError("permission-denied", "You can only delete your own posts.");
  }

  await deleteQueryInBatches(firestore, postRef.collection("comments"));
  await deleteQueryInBatches(
    firestore,
    postRef.collection("likes"),
    (batch, likeDoc) => {
      batch.delete(likeDoc.ref);
      batch.delete(
        firestore
          .collection("users")
          .doc(likeDoc.id)
          .collection("likes")
          .doc(postId),
      );
    },
  );

  const batch = firestore.batch();
  batch.delete(postRef);
  batch.delete(
    firestore.collection("users").doc(uid).collection("likes").doc(postId),
  );
  batch.delete(
    firestore.collection("users").doc(uid).collection("saved").doc(postId),
  );
  await batch.commit();

  return { deleted: true, mediaUrl: String(post.mediaUrl || "") };
});

// ---------------------------------------------------------------------------
// Privacy-gated explore/reels listing (Cloud Functions filter by author state)
// ---------------------------------------------------------------------------

function timestampMillis(value) {
  if (value instanceof Timestamp) return value.toMillis();
  if (value && typeof value.toMillis === "function") return value.toMillis();
  return 0;
}

exports.getExplorePostIds = onCall(async (request) => {
  requireAuth(request);
  const data = dataObject(request);
  const kind = data.kind;
  if (!["explore", "reels"].includes(kind)) {
    throw new HttpsError("invalid-argument", "Invalid post list.");
  }
  const firestore = db();
  const snap = await firestore
    .collection("posts")
    .where("visibility", "==", "public")
    .limit(kind === "reels" ? 300 : 120)
    .get();

  const authorIds = [
    ...new Set(
      snap.docs
        .map((doc) => doc.get("authorId"))
        .filter((id) => typeof id === "string" && id.length > 0),
    ),
  ];
  const authorRefs = authorIds.map((id) =>
    firestore.collection("users").doc(id),
  );
  const authorSnaps = authorRefs.length
    ? await firestore.getAll(...authorRefs)
    : [];
  const publicAuthors = new Set();
  authorSnaps.forEach((doc) => {
    if (doc.exists && doc.get("privateAccount") !== true) {
      publicAuthors.add(doc.id);
    }
  });

  const docs = snap.docs
    .filter((doc) => publicAuthors.has(doc.get("authorId")))
    .filter((doc) => kind !== "reels" || doc.get("mediaType") === "video")
    .sort((a, b) => timestampMillis(b.get("createdAt")) - timestampMillis(a.get("createdAt")));

  return {
    ids: docs.slice(0, kind === "reels" ? 24 : 36).map((doc) => doc.id),
  };
});

// ---------------------------------------------------------------------------
// Follows and privacy-gated connections
// ---------------------------------------------------------------------------

exports.toggleFollow = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const targetId = requireId(data.userId, "userId");
  if (targetId === uid) {
    throw new HttpsError("invalid-argument", "You cannot follow yourself.");
  }
  const firestore = db();
  // H-1: Per-UID rate limit check
  const rateLimited = await checkRateLimit(firestore, uid, "follow");
  if (!rateLimited) {
    throw new HttpsError("resource-exhausted", "Rate limit exceeded. Try again later.");
  }
  const targetRef = firestore.collection("users").doc(targetId);
  const followRef = firestore.collection("follows").doc(`${uid}_${targetId}`);

  const result = await firestore.runTransaction(async (tx) => {
    const targetSnap = await tx.get(targetRef);
    if (!targetSnap.exists) {
      throw new HttpsError("not-found", "This account is no longer available.");
    }
    const targetPrivate = targetSnap.get("privateAccount") === true;
    const followSnap = await tx.get(followRef);

    if (followSnap.exists) {
      tx.delete(followRef);
      return { status: "none", targetPrivate };
    }

    const status = targetPrivate ? "pending" : "accepted";
    tx.set(followRef, {
      followerId: uid,
      followingId: targetId,
      status,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { status, targetPrivate };
  });

  if (result.status === "accepted") {
    await createActivityNotification(firestore, {
      recipientId: targetId,
      actorId: uid,
      type: "follow",
      text: "started following you.",
      targetKey: "follow",
    });
  } else if (result.status === "pending") {
    await createActivityNotification(firestore, {
      recipientId: targetId,
      actorId: uid,
      type: "follow_request",
      text: "requested to follow you.",
      targetKey: "follow_request",
    });
  }

  return result;
});

exports.respondFollowRequest = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const actorId = requireId(data.actorId, "actorId");
  const accept = requireBoolean(data.accept, "accept");
  const notificationId = data.notificationId
    ? requireId(data.notificationId, "notificationId")
    : null;
  if (actorId === uid) {
    throw new HttpsError("invalid-argument", "Invalid follow request.");
  }
  const firestore = db();
  const followRef = firestore.collection("follows").doc(`${actorId}_${uid}`);
  const notificationRef = notificationId
    ? firestore.collection("users").doc(uid).collection("notifications").doc(notificationId)
    : null;

  const result = await firestore.runTransaction(async (tx) => {
    const followSnap = await tx.get(followRef);
    const notificationSnap = notificationRef ? await tx.get(notificationRef) : null;
    const hasNotification = Boolean(notificationSnap && notificationSnap.exists);

    if (!followSnap.exists || followSnap.get("status") !== "pending") {
      if (hasNotification) {
        tx.update(notificationRef, { handled: true, read: true });
      }
      return { status: "stale" };
    }

    if (accept) {
      tx.update(followRef, { status: "accepted" });
    } else {
      tx.delete(followRef);
    }
    if (hasNotification) {
      tx.update(notificationRef, { handled: true, read: true });
    }
    return { status: accept ? "accepted" : "declined" };
  });

  if (result.status === "accepted") {
    await createActivityNotification(firestore, {
      recipientId: actorId,
      actorId: uid,
      type: "follow",
      text: "accepted your follow request.",
      targetKey: "accepted",
    });
  }

  return result;
});

exports.getConnections = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const targetId = requireId(data.userId, "userId");
  const kind = data.kind;
  if (!["followers", "following", "counts"].includes(kind)) {
    throw new HttpsError("invalid-argument", "Invalid connection list.");
  }
  const firestore = db();
  const targetSnap = await firestore.collection("users").doc(targetId).get();
  if (!targetSnap.exists) {
    throw new HttpsError("not-found", "This profile is no longer available.");
  }
  const targetPrivate = targetSnap.get("privateAccount") === true;
  const allowed =
    uid === targetId ||
    !targetPrivate ||
    (await followAccepted(firestore, uid, targetId));
  if (!allowed) {
    throw new HttpsError(
      "permission-denied",
      "You don't have permission to view this private account's connections.",
    );
  }

  const followersSnap = await firestore
    .collection("follows")
    .where("followingId", "==", targetId)
    .limit(1000)
    .get();
  const followingSnap = await firestore
    .collection("follows")
    .where("followerId", "==", targetId)
    .limit(1000)
    .get();
  const followers = followersSnap.docs
    .filter((doc) => doc.get("status") === "accepted")
    .map((doc) => doc.get("followerId"))
    .filter((id) => typeof id === "string");
  const following = followingSnap.docs
    .filter((doc) => doc.get("status") === "accepted")
    .map((doc) => doc.get("followingId"))
    .filter((id) => typeof id === "string");

  if (kind === "followers") {
    return { ids: [...new Set(followers)] };
  }
  if (kind === "following") {
    return { ids: [...new Set(following)] };
  }
  return { followers: followers.length, following: following.length };
});

// ---------------------------------------------------------------------------
// Chats and direct messages (server-managed metadata/unread)
// ---------------------------------------------------------------------------

exports.getOrCreateChat = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const peerId = requireId(data.peerId, "peerId");
  if (peerId === uid) {
    throw new HttpsError("invalid-argument", "You cannot message yourself.");
  }
  const firestore = db();
  const peerSnap = await firestore.collection("users").doc(peerId).get();
  if (!peerSnap.exists) {
    throw new HttpsError("not-found", "This account is no longer available.");
  }
  const chatId = chatIdFor(uid, peerId);
  const chatRef = firestore.collection("chats").doc(chatId);

  await firestore.runTransaction(async (tx) => {
    const chatSnap = await tx.get(chatRef);
    if (!chatSnap.exists) {
      tx.set(chatRef, {
        participants: sessionParticipants(uid, peerId),
        unread: { [uid]: 0, [peerId]: 0 },
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
  });

  return { chatId };
});

exports.sendMessage = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const peerId = requireId(data.peerId, "peerId");
  const chatId = requireId(data.chatId, "chatId");
  const text = requireText(data.text, "message", 1, 2000);
  if (peerId === uid) {
    throw new HttpsError("invalid-argument", "You cannot message yourself.");
  }
  const expectedChatId = chatIdFor(uid, peerId);
  if (chatId !== expectedChatId) {
    throw new HttpsError("invalid-argument", "Invalid conversation.");
  }
  const participants = sessionParticipants(uid, peerId);
  const firestore = db();
  const peerSnap = await firestore.collection("users").doc(peerId).get();
  if (!peerSnap.exists) {
    throw new HttpsError("not-found", "This account is no longer available.");
  }
  const chatRef = firestore.collection("chats").doc(chatId);
  const messageRef = chatRef.collection("messages").doc();

  await firestore.runTransaction(async (tx) => {
    const chatSnap = await tx.get(chatRef);
    let peerUnread = 1;
    if (chatSnap.exists) {
      const existingParticipants = chatSnap.get("participants");
      if (
        !Array.isArray(existingParticipants) ||
        existingParticipants.length !== 2 ||
        !participants.every((id) => existingParticipants.includes(id))
      ) {
        throw new HttpsError("permission-denied", "Invalid conversation.");
      }
      const unread = chatSnap.get("unread");
      const currentPeerUnread =
        unread && typeof unread === "object" && typeof unread[peerId] === "number"
          ? unread[peerId]
          : 0;
      peerUnread = Math.max(0, Math.floor(currentPeerUnread)) + 1;
    }

    tx.set(messageRef, {
      senderId: uid,
      text,
      createdAt: FieldValue.serverTimestamp(),
    });

    const chatData = {
      participants,
      lastMessage: text,
      lastSenderId: uid,
      updatedAt: FieldValue.serverTimestamp(),
      unread: { [uid]: 0, [peerId]: peerUnread },
    };
    if (chatSnap.exists) {
      tx.update(chatRef, chatData);
    } else {
      tx.set(chatRef, chatData);
    }
  });

  return {
    chatId,
    messageId: messageRef.id,
    text,
    createdAt: Date.now(),
  };
});

exports.markChatRead = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const chatId = requireId(data.chatId, "chatId");
  const firestore = db();
  const chatRef = firestore.collection("chats").doc(chatId);

  await firestore.runTransaction(async (tx) => {
    const chatSnap = await tx.get(chatRef);
    if (!chatSnap.exists) {
      throw new HttpsError("not-found", "Conversation is no longer available.");
    }
    const participants = chatSnap.get("participants");
    if (
      !Array.isArray(participants) ||
      participants.length !== 2 ||
      !participants.includes(uid)
    ) {
      throw new HttpsError("permission-denied", "Invalid conversation.");
    }
    const peerId = participants.find((id) => id !== uid);
    if (!peerId) {
      throw new HttpsError("permission-denied", "Invalid conversation.");
    }
    const unread = chatSnap.get("unread");
    const peerUnread =
      unread && typeof unread === "object" && typeof unread[peerId] === "number"
        ? Math.max(0, Math.floor(unread[peerId]))
        : 0;
    tx.update(chatRef, { unread: { [uid]: 0, [peerId]: peerUnread } });
  });

  return { chatId };
});

// ---------------------------------------------------------------------------
// Device token registry and FCM push trigger
// ---------------------------------------------------------------------------

function requireToken(raw) {
  if (typeof raw !== "string") {
    throw new HttpsError("invalid-argument", "Invalid push token.");
  }
  const token = raw.trim();
  if (
    token.length === 0 ||
    token.length > 4096 ||
    token.includes("/") ||
    token === "." ||
    token === ".."
  ) {
    throw new HttpsError("invalid-argument", "Invalid push token.");
  }
  return token;
}

function checkRateLimit(firestore, uid, type) {
  const cooldown = NOTIFICATION_COOLDOWNS_MS[type] ?? NOTIFICATION_COOLDOWNS_MS.mention;
  const throttleKey = crypto
    .createHash("sha256")
    .update(`${uid}|${type}`)
    .digest("hex");
  const throttleRef = firestore.collection("rateLimits").doc(throttleKey);
  const now = Date.now();

  return firestore.runTransaction(async (tx) => {
    const throttleSnap = await tx.get(throttleRef);
    if (throttleSnap.exists) {
      const expiresAt = throttleSnap.get("expiresAt");
      if (expiresAt instanceof Timestamp && expiresAt.toMillis() > now) {
        return false;
      }
    }
    tx.set(throttleRef, {
      expiresAt: Timestamp.fromMillis(now + cooldown),
      uid,
      updatedAt: FieldValue.serverTimestamp(),
    });
    return true;
  });
}

exports.registerPushToken = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const token = requireToken(data.token);
  const firestore = db();
  const tokenRef = firestore.collection("deviceTokens").doc(token);

  await firestore.runTransaction(async (tx) => {
    const tokenSnap = await tx.get(tokenRef);
    const oldUid = tokenSnap.exists ? tokenSnap.get("uid") : null;
    let legacyRef = null;
    if (oldUid && oldUid !== uid) {
      legacyRef = firestore
        .collection("users")
        .doc(oldUid)
        .collection("tokens")
        .doc(token);
      const legacySnap = await tx.get(legacyRef);
      if (legacySnap.exists) tx.delete(legacyRef);
    }
    tx.set(
      tokenRef,
      {
        uid,
        platform: "android",
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );
  });

  return { registered: true };
});

exports.unregisterPushToken = onCall(
  { enforceAppCheck: true, consumeAppCheckToken: true },
  async (request) => {
  const uid = requireAuth(request);
  const data = dataObject(request);
  const token = requireToken(data.token);
  const firestore = db();
  const tokenRef = firestore.collection("deviceTokens").doc(token);

  const removed = await firestore.runTransaction(async (tx) => {
    const tokenSnap = await tx.get(tokenRef);
    if (!tokenSnap.exists || tokenSnap.get("uid") !== uid) {
      return false;
    }
    tx.delete(tokenRef);
    return true;
  });

  return { removed };
});

/**
 * Sends a FCM push whenever an in-app activity notification is created at
 * users/{userId}/notifications/{notificationId}. Client creation is denied by
 * Firestore rules; notifications are produced by trusted callables.
 */
exports.sendActivityPush = onDocumentCreated(
  "users/{userId}/notifications/{notificationId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) return;

    const notification = snapshot.data() || {};
    const { userId, notificationId } = event.params;
    const firestore = db();

    const recipientSnap = await firestore.collection("users").doc(userId).get();
    const validNotification =
      typeof notification.actorId === "string" &&
      notification.actorId.length > 0 &&
      typeof notification.type === "string" &&
      NOTIFICATION_TYPES.includes(notification.type) &&
      typeof notification.text === "string" &&
      notification.text.length <= 300;

    if (
      !recipientSnap.exists ||
      recipientSnap.get("activityNotifications") === false ||
      !validNotification
    ) {
      await snapshot.ref.delete().catch(() => undefined);
      return;
    }

    const tokenSnap = await firestore
      .collection("deviceTokens")
      .where("uid", "==", userId)
      .limit(500)
      .get();
    const tokenDocs = tokenSnap.docs;
    const tokens = tokenDocs.map((doc) => doc.id).filter(Boolean);
    if (tokens.length === 0) return;

    let actorUsername = "Someone";
    try {
      const actor = await firestore
        .collection("users")
        .doc(notification.actorId)
        .get();
      actorUsername = actor.get("username") || actorUsername;
    } catch (_) {
      // Best effort: fall back to a generic actor name.
    }

    const text = String(notification.text || "interacted with you.").slice(0, 160);
    const body = `${actorUsername} ${text}`.slice(0, 180);

    const message = {
      notification: { title: "Pulse", body },
      data: {
        title: "Pulse",
        body,
        type: String(notification.type || ""),
        postId: String(notification.postId || ""),
        commentId: String(notification.commentId || ""),
        notificationId: String(notificationId || ""),
        actorId: String(notification.actorId || ""),
      },
      tokens,
      android: {
        priority: "high",
        notification: {
          channelId: "pulse_activity",
          color: "#5B5BFF",
          icon: "ic_stat_pulse",
        },
      },
    };

    const response = await getMessaging().sendEachForMulticast(message);

    const staleDocRefs = [];
    response.responses.forEach((result, index) => {
      if (result.success) return;
      const code = (result.error && result.error.code) || "";
      if (
        code.includes("registration-token-not-registered") ||
        code.includes("invalid-argument") ||
        code.includes("mismatched-credential")
      ) {
        staleDocRefs.push(tokenDocs[index].ref);
      }
    });

    await Promise.all(
      staleDocRefs.map((ref) => ref.delete().catch(() => undefined)),
    );
  },
);
