const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_001";
const OWNER_EMAIL = "owner@dukaan.in";
const STAFF_UID = "staff_002";
const STAFF_EMAIL = "staff@dukaan.in";
const STRANGER_UID = "stranger_999";
const STRANGER_EMAIL = "stranger@other.in";
const SHOP_ID = "shop_001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

function makeShopPayload(overrides = {}) {
  const ts = pastDate(5000);
  return {
    ownerId: OWNER_UID,
    ownerEmail: OWNER_EMAIL,
    shopName: "Shri Ganesh Kirana",
    address: "Main Bazaar, Jaipur",
    phone: "9876543210",
    gstNumber: "",
    logoBase64: "",
    nextBillNumber: 1,
    whatsappAutoEnabled: false,
    whatsappPhoneNumberId: "",
    whatsappAccessToken: "",
    allowedEmails: [OWNER_EMAIL, STAFF_EMAIL],
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeItemPayload(overrides = {}) {
  const ts = pastDate(4000);
  return {
    shopId: SHOP_ID,
    ownerId: OWNER_UID,
    allowedEmails: [OWNER_EMAIL, STAFF_EMAIL],
    name: "Basmati Rice",
    category: "Grains",
    barcode: "8901234567890",
    purchasePrice: 80.0,
    sellingPrice: 110.0,
    quantity: 50.0,
    unit: "kg",
    lowStockAlert: 10.0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeCustomerPayload(overrides = {}) {
  const ts = pastDate(4000);
  return {
    shopId: SHOP_ID,
    ownerId: OWNER_UID,
    allowedEmails: [OWNER_EMAIL, STAFF_EMAIL],
    name: "Ramesh Verma",
    whatsappNumber: "9811122233",
    udhaarBalance: 250.0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeBillPayload(overrides = {}) {
  const ts = pastDate(3000);
  return {
    shopId: SHOP_ID,
    ownerId: OWNER_UID,
    allowedEmails: [OWNER_EMAIL, STAFF_EMAIL],
    billNumber: "INV-0001",
    billSequence: 1,
    customerId: "cust_001",
    customerName: "Ramesh Verma",
    customerWhatsapp: "9811122233",
    createdByUid: STAFF_UID,
    createdByName: "Staff Raju",
    items: [
      {
        itemId: "item_001",
        name: "Basmati Rice",
        unit: "kg",
        quantity: 2.0,
        sellingPrice: 110.0,
        purchasePrice: 80.0,
        lineTotal: 220.0,
      },
    ],
    subtotal: 220.0,
    discount: 10.0,
    totalAmount: 210.0,
    paidAmount: 100.0,
    pendingAmount: 110.0,
    totalProfit: 50.0,
    paymentStatus: "PARTIAL",
    dateKey: "2026-12-17",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("shops").where("allowedEmails", "array-contains", OWNER_EMAIL).get());
  await assertFails(unauthDb.collection("shops").doc(SHOP_ID).set(makeShopPayload()));
});

test("Spoofed unverified email cannot read or create shops", async () => {
  const spoofDb = testEnv
    .authenticatedContext(STAFF_UID, { email: STAFF_EMAIL, email_verified: false })
    .firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc(SHOP_ID).set(makeShopPayload());
  });

  await assertFails(
    spoofDb.collection("shops").where("allowedEmails", "array-contains", STAFF_EMAIL).get()
  );
  await assertFails(spoofDb.collection("shops").doc(SHOP_ID).get());
});

test("Owner can create shop, add item, and update settings; Stranger is denied", async () => {
  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: "Owner@Dukaan.in", email_verified: true })
    .firestore();
  const strangerDb = testEnv
    .authenticatedContext(STRANGER_UID, { email: STRANGER_EMAIL, email_verified: true })
    .firestore();

  await assertSucceeds(ownerDb.collection("shops").doc(SHOP_ID).set(makeShopPayload()));
  await assertSucceeds(
    ownerDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_001").set(makeItemPayload())
  );

  // Reject ghost fields and @DocumentId `id` key
  await assertFails(
    ownerDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("items")
      .doc("item_bad")
      .set(makeItemPayload({ id: "item_bad" }))
  );

  // Stranger cannot query owner's shop or read shop/items directly
  await assertFails(
    strangerDb.collection("shops").where("allowedEmails", "array-contains", OWNER_EMAIL).get()
  );
  await assertFails(strangerDb.collection("shops").doc(SHOP_ID).get());
  await assertFails(
    strangerDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("items")
      .where("allowedEmails", "array-contains", OWNER_EMAIL)
      .get()
  );
  // Stranger querying their own email returns empty (0 docs) without exposing owner's shop
  const strangerShops = await assertSucceeds(
    strangerDb.collection("shops").where("allowedEmails", "array-contains", STRANGER_EMAIL).get()
  );
  if (strangerShops.size !== 0) throw new Error("Expected 0 shops for stranger");
  // Unfiltered query rejected
  await assertFails(strangerDb.collection("shops").get());
});

test("Staff role: can read stock, create bill, decrement stock, and manage udhaar; cannot edit prices or delete items", async () => {
  const ownerDb = testEnv
    .authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true })
    .firestore();
  const staffDb = testEnv
    .authenticatedContext(STAFF_UID, { email: "Staff@Dukaan.in", email_verified: true })
    .firestore();

  await assertSucceeds(ownerDb.collection("shops").doc(SHOP_ID).set(makeShopPayload()));
  await assertSucceeds(
    ownerDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_001").set(makeItemPayload())
  );

  // Staff lists shop & items using aligned whereArrayContains query
  await assertSucceeds(
    staffDb.collection("shops").where("allowedEmails", "array-contains", STAFF_EMAIL).get()
  );
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("items")
      .where("allowedEmails", "array-contains", STAFF_EMAIL)
      .get()
  );

  // Staff CANNOT create or delete items or modify sellingPrice
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_002").set(makeItemPayload())
  );
  await assertFails(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("items")
      .doc("item_001")
      .update({ sellingPrice: 1.0, updatedAt: pastDate(500) })
  );
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_001").delete()
  );

  // Staff CAN decrement stock quantity during billing
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("items")
      .doc("item_001")
      .update({ quantity: 48.0, updatedAt: pastDate(500) })
  );

  // Staff CANNOT increase stock quantity via billing update
  await assertFails(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("items")
      .doc("item_001")
      .update({ quantity: 100.0, updatedAt: pastDate(400) })
  );

  // Staff CAN create customer, create bill, and increment nextBillNumber
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("customers")
      .doc("cust_001")
      .set(makeCustomerPayload())
  );
  await assertSucceeds(
    staffDb
      .collection("shops")
      .doc(SHOP_ID)
      .collection("bills")
      .doc("bill_001")
      .set(makeBillPayload())
  );
  await assertSucceeds(
    staffDb.collection("shops").doc(SHOP_ID).update({
      nextBillNumber: 2,
      updatedAt: pastDate(300),
    })
  );

  // Staff CANNOT change shopName or allowedEmails
  await assertFails(
    staffDb.collection("shops").doc(SHOP_ID).update({
      shopName: "Hijacked Shop",
      updatedAt: pastDate(200),
    })
  );
});
