const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const HOST_UID = "host_alice";
const PLAYER2_UID = "player_bob";
const PLAYER3_UID = "player_carol";
const ROOM_CODE = "ARENA6";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function baseRoom(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    referenceCode: ROOM_CODE,
    hostUid: HOST_UID,
    gameType: "LUDO",
    maxPlayers: 2,
    status: "WAITING",
    adminTestEnabled: false,
    extraRollOnSix: true,
    memberUids: [HOST_UID],
    connectedUids: [HOST_UID],
    players: [
      { uid: HOST_UID, name: "Alice", color: "RED", seatIndex: 0, isBot: false },
    ],
    gameState: { positions: {}, consecutiveSixes: 0 },
    currentTurnIndex: 0,
    lastDice: 0,
    lastDiceRollerUid: "",
    turnNonce: 0,
    completedTurns: 0,
    completedRounds: 0,
    matchNumber: 1,
    pendingTestRolls: {},
    winnerUid: "",
    winnerName: "",
    lastActionLog: "Room created",
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read or write rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(unauthDb.collection("rooms").get());
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).set(baseRoom()));
});

test("Host can create valid room, rejects extra fields and future timestamps", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).set(baseRoom()));

  // Extra ghost field rejected
  await assertFails(
    hostDb.collection("rooms").doc("GHOST1").set(
      baseRoom({ referenceCode: "GHOST1", ghostField: true })
    )
  );

  // Future timestamp rejected
  await assertFails(
    hostDb.collection("rooms").doc("FUTUR1").set(
      baseRoom({ referenceCode: "FUTUR1", updatedAt: new Date(Date.now() + 120000) })
    )
  );
});

test("Join room allows second player up to capacity and blocks full rooms", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).set(baseRoom({ maxPlayers: 2 })));

  const p2Db = testEnv.authenticatedContext(PLAYER2_UID).firestore();
  await assertSucceeds(
    p2Db.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [HOST_UID, PLAYER2_UID],
      connectedUids: [HOST_UID, PLAYER2_UID],
      players: [
        { uid: HOST_UID, name: "Alice", color: "RED", seatIndex: 0, isBot: false },
        { uid: PLAYER2_UID, name: "Bob", color: "BLUE", seatIndex: 3, isBot: false },
      ],
      lastActionLog: "Bob joined",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Third player cannot join a full 2-player room
  const p3Db = testEnv.authenticatedContext(PLAYER3_UID).firestore();
  await assertFails(
    p3Db.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [HOST_UID, PLAYER2_UID, PLAYER3_UID],
      connectedUids: [HOST_UID, PLAYER2_UID, PLAYER3_UID],
      players: [
        { uid: HOST_UID, name: "Alice", color: "RED", seatIndex: 0, isBot: false },
        { uid: PLAYER2_UID, name: "Bob", color: "BLUE", seatIndex: 3, isBot: false },
        { uid: PLAYER3_UID, name: "Carol", color: "GREEN", seatIndex: 1, isBot: false },
      ],
      lastActionLog: "Carol tried",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("List query must filter by memberUids", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).set(baseRoom()));

  // Matches Kotlin query
  await assertSucceeds(
    hostDb.collection("rooms").where("memberUids", "array-contains", HOST_UID).get()
  );

  // Unfiltered list denied
  await assertFails(hostDb.collection("rooms").get());
});

test("Admin test dice rules restrict pendingTestRolls to host in test rooms only", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const p2Db = testEnv.authenticatedContext(PLAYER2_UID).firestore();

  // Competitive room (adminTestEnabled: false)
  await assertSucceeds(hostDb.collection("rooms").doc("COMP01").set(baseRoom({
    referenceCode: "COMP01",
    adminTestEnabled: false,
  })));
  await assertSucceeds(
    p2Db.collection("rooms").doc("COMP01").update({
      memberUids: [HOST_UID, PLAYER2_UID],
      connectedUids: [HOST_UID, PLAYER2_UID],
      players: [
        { uid: HOST_UID, name: "Alice", color: "RED", seatIndex: 0, isBot: false },
        { uid: PLAYER2_UID, name: "Bob", color: "BLUE", seatIndex: 3, isBot: false },
      ],
      lastActionLog: "Bob joined",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    hostDb.collection("rooms").doc("COMP01").update({
      status: "PLAYING",
      lastActionLog: "Match started",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  // Even host cannot set pendingTestRolls in competitive room
  await assertFails(
    hostDb.collection("rooms").doc("COMP01").update({
      pendingTestRolls: { RED: 6 },
      lastActionLog: "Attempted cheat",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Custom/Test room (adminTestEnabled: true)
  await assertSucceeds(hostDb.collection("rooms").doc("TEST01").set(baseRoom({
    referenceCode: "TEST01",
    adminTestEnabled: true,
  })));
  await assertSucceeds(
    p2Db.collection("rooms").doc("TEST01").update({
      memberUids: [HOST_UID, PLAYER2_UID],
      connectedUids: [HOST_UID, PLAYER2_UID],
      players: [
        { uid: HOST_UID, name: "Alice", color: "RED", seatIndex: 0, isBot: false },
        { uid: PLAYER2_UID, name: "Bob", color: "BLUE", seatIndex: 3, isBot: false },
      ],
      lastActionLog: "Bob joined",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    hostDb.collection("rooms").doc("TEST01").update({
      status: "PLAYING",
      lastActionLog: "Test match started",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  // Host CAN set pendingTestRolls in custom/test room
  await assertSucceeds(
    hostDb.collection("rooms").doc("TEST01").update({
      pendingTestRolls: { BLUE: 6 },
      lastActionLog: "Test roll set",
      updatedAt: new Date(Date.now() - 800),
    })
  );
  // Non-host CANNOT inject a new key into pendingTestRolls
  await assertFails(
    p2Db.collection("rooms").doc("TEST01").update({
      pendingTestRolls: { BLUE: 6, RED: 1 },
      turnNonce: 1,
      lastDice: 6,
      lastDiceRollerUid: PLAYER2_UID,
      updatedAt: new Date(Date.now() - 700),
    })
  );
});

test("Finished match locks gameplay updates until host triggers new match reset", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const p2Db = testEnv.authenticatedContext(PLAYER2_UID).firestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("rooms").doc("DONE01").set(baseRoom({
      referenceCode: "DONE01",
      adminTestEnabled: true,
      status: "FINISHED",
      memberUids: [HOST_UID, PLAYER2_UID],
      connectedUids: [HOST_UID, PLAYER2_UID],
      players: [
        { uid: HOST_UID, name: "Alice", color: "RED", seatIndex: 0, isBot: false },
        { uid: PLAYER2_UID, name: "Bob", color: "BLUE", seatIndex: 3, isBot: false },
      ],
      winnerUid: HOST_UID,
      winnerName: "Alice",
    }));
  });

  // Player cannot continue rolling after finish
  await assertFails(
    p2Db.collection("rooms").doc("DONE01").update({
      lastDice: 4,
      turnNonce: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Host CAN reset match cleanly (increments matchNumber, clears pendingTestRolls & winner)
  await assertSucceeds(
    hostDb.collection("rooms").doc("DONE01").update({
      status: "PLAYING",
      matchNumber: 2,
      turnNonce: 0,
      completedTurns: 0,
      completedRounds: 0,
      currentTurnIndex: 0,
      lastDice: 0,
      lastDiceRollerUid: "",
      pendingTestRolls: {},
      winnerUid: "",
      winnerName: "",
      lastActionLog: "New match started",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Only host can delete room", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const p2Db = testEnv.authenticatedContext(PLAYER2_UID).firestore();
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).set(baseRoom()));
  await assertFails(p2Db.collection("rooms").doc(ROOM_CODE).delete());
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_CODE).delete());
});
