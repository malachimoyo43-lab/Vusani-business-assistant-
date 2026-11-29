const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SELLER_UID = "seller_alice_123";
const BUYER_UID = "buyer_bob_456";
const OTHER_UID = "other_charlie_789";
const ADMIN_EMAIL = "malachimoyo43@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("listings").where("approvalStatus", "==", "APPROVED").get());
  await assertFails(unauthDb.collection("orders").where("buyerId", "==", BUYER_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(SELLER_UID).set({
      userId: SELLER_UID,
      displayName: "Anon",
      username: "anon",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    sellerDb.collection("users").doc(SELLER_UID).set({
      userId: SELLER_UID,
      displayName: "Alice Moyo",
      username: "alicemoyo",
      businessName: "Vusani Crafts",
      businessDescription: "Handcrafted woven baskets",
      businessCategory: "Crafts",
      location: "Harare, Zimbabwe",
      websiteOrSocial: "@vusanicrafts",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    sellerDb.collection("users").doc(SELLER_UID).update({
      businessName: "Vusani Artisans",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    sellerDb.collection("users").doc(SELLER_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user update rejected
  await assertFails(
    buyerDb.collection("users").doc(SELLER_UID).update({
      businessName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Marketplace listing creation, approval moderation, seller isolation, and reviews", async () => {
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const adminDb = testEnv.authenticatedContext("admin_uid_1", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  const now = new Date(Date.now() - 5000);

  // Seller cannot self-approve on create
  await assertFails(
    sellerDb.collection("listings").doc("listing_1").set({
      sellerId: SELLER_UID,
      sellerName: "Alice",
      title: "Woven Basket",
      description: "Eco-friendly handwoven basket.",
      category: "Crafts",
      listingType: "PRODUCT",
      price: 25.0,
      currency: "USD",
      imagePayloads: [],
      approvalStatus: "APPROVED",
      averageRating: 0,
      reviewCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid PENDING listing create succeeds
  await assertSucceeds(
    sellerDb.collection("listings").doc("listing_1").set({
      sellerId: SELLER_UID,
      sellerName: "Alice",
      sellerBusinessName: "Vusani Crafts",
      title: "Woven Basket",
      description: "Eco-friendly handwoven basket.",
      category: "Crafts",
      listingType: "PRODUCT",
      price: 25.0,
      currency: "USD",
      imagePayloads: ["data:image/jpeg;base64,/9j/4AAQ"],
      approvalStatus: "PENDING",
      averageRating: 0,
      reviewCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Buyer cannot read or list unapproved listing
  await assertFails(buyerDb.collection("listings").doc("listing_1").get());
  // Seller can list own listings
  await assertSucceeds(sellerDb.collection("listings").where("sellerId", "==", SELLER_UID).get());

  // Spoofed unverified admin email cannot approve
  await assertFails(
    spoofAdminDb.collection("listings").doc("listing_1").update({
      approvalStatus: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin can approve
  await assertSucceeds(
    adminDb.collection("listings").doc("listing_1").update({
      approvalStatus: "APPROVED",
      moderationNote: "Verified listing",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Buyer can now list APPROVED listings and submit a review
  await assertSucceeds(buyerDb.collection("listings").where("approvalStatus", "==", "APPROVED").get());
  await assertSucceeds(
    buyerDb.collection("listings").doc("listing_1").collection("reviews").doc("rev_1").set({
      listingId: "listing_1",
      reviewerId: BUYER_UID,
      reviewerName: "Bob",
      rating: 5,
      comment: "Great craftsmanship!",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Orders are private to buyer, seller, and admin", async () => {
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const now = new Date(Date.now() - 10000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("listings").doc("listing_1").set({
      sellerId: SELLER_UID,
      sellerName: "Alice",
      title: "Solar Lamp",
      description: "Portable solar desk lamp.",
      category: "Products",
      listingType: "PRODUCT",
      price: 30.0,
      currency: "USD",
      imagePayloads: [],
      approvalStatus: "APPROVED",
      averageRating: 0,
      reviewCount: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertSucceeds(
    buyerDb.collection("orders").doc("order_1").set({
      listingId: "listing_1",
      listingTitle: "Solar Lamp",
      sellerId: SELLER_UID,
      sellerName: "Alice",
      buyerId: BUYER_UID,
      buyerName: "Bob",
      quantity: 2,
      unitPrice: 30.0,
      totalAmount: 60.0,
      currency: "USD",
      note: "Deliver to downtown",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Third party cannot read or list private order
  await assertFails(otherDb.collection("orders").doc("order_1").get());
  await assertFails(otherDb.collection("orders").where("buyerId", "==", BUYER_UID).get());

  // Seller and buyer scoped queries succeed
  await assertSucceeds(sellerDb.collection("orders").where("sellerId", "==", SELLER_UID).get());
  await assertSucceeds(buyerDb.collection("orders").where("buyerId", "==", BUYER_UID).get());

  // Seller updates status to CONFIRMED then COMPLETED; afterwards terminal lock blocks edits
  await assertSucceeds(
    sellerDb.collection("orders").doc("order_1").update({
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    sellerDb.collection("orders").doc("order_1").update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Vusani Connect conversations and messages are restricted to participants", async () => {
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    buyerDb.collection("conversations").doc("conv_1").set({
      participantIds: [BUYER_UID, SELLER_UID],
      participantNames: { [BUYER_UID]: "Bob", [SELLER_UID]: "Alice" },
      listingId: "listing_1",
      listingTitle: "Solar Lamp",
      lastMessage: "Is this available?",
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Scoped message list query on empty subcollection succeeds for participant
  await assertSucceeds(
    sellerDb.collection("conversations").doc("conv_1").collection("messages")
      .where("participantIds", "array-contains", SELLER_UID)
      .get()
  );

  // Message create succeeds for participant
  await assertSucceeds(
    buyerDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_1").set({
      conversationId: "conv_1",
      senderId: BUYER_UID,
      senderName: "Bob",
      participantIds: [BUYER_UID, SELLER_UID],
      text: "Is this available?",
      createdAt: now,
    })
  );

  // Non-participant cannot read conversation or send message
  await assertFails(otherDb.collection("conversations").doc("conv_1").get());
  await assertFails(
    otherDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_2").set({
      conversationId: "conv_1",
      senderId: OTHER_UID,
      senderName: "Charlie",
      participantIds: [BUYER_UID, SELLER_UID],
      text: "Intruder",
      createdAt: now,
    })
  );
});

test("User Business Ideas and Business Plans are strictly owner-scoped", async () => {
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    sellerDb.collection("users").doc(SELLER_UID).collection("businessIdeas").doc("idea_1").set({
      userId: SELLER_UID,
      interests: "Agriculture, solar drying",
      country: "Zimbabwe",
      budget: "$500 USD",
      ideasJson: "[{\"title\":\"Solar Dried Fruits\"}]",
      createdAt: now,
    })
  );

  await assertSucceeds(
    sellerDb.collection("users").doc(SELLER_UID).collection("businessPlans").doc("plan_1").set({
      userId: SELLER_UID,
      businessName: "SunHarvest",
      description: "Solar dried organic mango snacks",
      industry: "Agribusiness",
      country: "Zimbabwe",
      currency: "USD",
      budget: "$500",
      targetMarket: "Urban health-conscious consumers",
      planJson: "{\"sections\":[]}",
      createdAt: now,
    })
  );

  await assertSucceeds(sellerDb.collection("users").doc(SELLER_UID).collection("businessIdeas").get());
  await assertSucceeds(sellerDb.collection("users").doc(SELLER_UID).collection("businessPlans").get());
  await assertFails(buyerDb.collection("users").doc(SELLER_UID).collection("businessIdeas").get());
  await assertFails(buyerDb.collection("users").doc(SELLER_UID).collection("businessPlans").get());
});
