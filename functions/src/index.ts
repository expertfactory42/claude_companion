import * as functions from "firebase-functions";
import * as admin from "firebase-admin";

admin.initializeApp();
const db = admin.firestore();

// Legacy collections (kept for backward compat during migration)
const VALID_COLLECTIONS: Record<string, string[]> = {
  people: ["name", "context", "followUps", "lastTouched", "tags", "importance", "urgency"],
  projects: ["name", "status", "nextAction", "notes", "tags", "importance", "urgency"],
  ideas: ["title", "oneLiner", "notes", "tags", "importance", "urgency"],
  admin: ["name", "dueDate", "status", "notes", "importance", "urgency"],
  dev_notes: ["issue", "context", "severity"],
};

const REQUIRED_FIELDS: Record<string, string[]> = {
  people: ["name"],
  projects: ["name"],
  ideas: ["title"],
  admin: ["name"],
  dev_notes: ["issue"],
};

// Default spheres seeded on migration
const DEFAULT_SPHERES = [
  {name: "People", order: 0, type: "sphere", personFields: ["firstName", "lastName", "birthday", "address", "notes"]},
  {name: "Health", order: 1, type: "sphere"},
  {name: "Work", order: 2, type: "sphere"},
  {name: "Ideas", order: 3, type: "sphere"},
  {name: "Projects", order: 4, type: "sphere"},
  {name: "Leisure", order: 5, type: "sphere"},
  {name: "Assets", order: 6, type: "sphere"},
];

// Find sphere by name (case-insensitive)
async function findSphereByName(name: string): Promise<{id: string; data: admin.firestore.DocumentData} | null> {
  const snapshot = await db.collection("spheres").get();
  for (const doc of snapshot.docs) {
    if ((doc.data().name || "").toLowerCase() === name.toLowerCase()) {
      return {id: doc.id, data: doc.data()};
    }
  }
  return null;
}

// Action handlers
async function handleCreateTask(data: Record<string, unknown>): Promise<{success: boolean; message: string; document_id?: string}> {
  const name = data.name as string;
  if (!name) return {success: false, message: "Missing required field: name"};

  const sphereName = (data.sphere as string) || "";
  let sphereId = data.sphereId as string || "";

  if (!sphereId && sphereName) {
    const sphere = await findSphereByName(sphereName);
    if (sphere) {
      sphereId = sphere.id;
    } else {
      return {success: false, message: `Sphere not found: ${sphereName}`};
    }
  }

  const taskData: Record<string, unknown> = {
    name,
    status: (data.status as string) || "todo",
    notes: data.notes || null,
    importance: data.importance || 0,
    urgency: data.urgency || 0,
    toDoDate: data.toDoDate || null,
    doneByDate: data.doneByDate || null,
    sphereId,
    parentTaskId: data.parentTaskId || null,
    recurring: data.recurring || false,
    recurrenceInterval: data.recurrenceInterval || null,
    lastTouched: admin.firestore.FieldValue.serverTimestamp(),
  };

  const ref = await db.collection("tasks").add(taskData);
  return {success: true, message: `Task created in ${sphereName || "sphere"}`, document_id: ref.id};
}

async function handleCreatePerson(data: Record<string, unknown>): Promise<{success: boolean; message: string; document_id?: string}> {
  const name = data.name as string;
  if (!name) return {success: false, message: "Missing required field: name"};

  // Find People sphere
  const peopleSphere = await findSphereByName("People");
  if (!peopleSphere) return {success: false, message: "People sphere not found"};

  const personData: Record<string, unknown> = {};
  // Split name into first/last if possible
  const parts = name.trim().split(/\s+/);
  personData.firstName = parts[0] || "";
  personData.lastName = parts.slice(1).join(" ") || "";
  if (data.birthday) personData.birthday = data.birthday;
  if (data.address) personData.address = data.address;
  if (data.notes) personData.notes = data.notes;
  if (data.context) personData.notes = data.context;
  if (data.relationships) personData.relationships = data.relationships;

  // Copy any extra fields
  const reserved = ["name", "birthday", "address", "notes", "context", "relationships", "sphere", "sphereId", "importance", "urgency"];
  for (const [key, val] of Object.entries(data)) {
    if (!reserved.includes(key) && val !== undefined) {
      personData[key] = val;
    }
  }

  const sphereData: Record<string, unknown> = {
    name,
    goals: "",
    parentId: peopleSphere.id,
    type: "person",
    order: 0,
    personData,
    lastTouched: admin.firestore.FieldValue.serverTimestamp(),
  };

  const ref = await db.collection("spheres").add(sphereData);
  return {success: true, message: `Person created: ${name}`, document_id: ref.id};
}

async function handleUpdateEntry(data: Record<string, unknown>): Promise<{success: boolean; message: string}> {
  const id = data.id as string;
  const collection = (data.collection as string) || "tasks";
  if (!id) return {success: false, message: "Missing required field: id"};

  const fields: Record<string, unknown> = {};
  const reserved = ["id", "collection", "sphere"];
  for (const [key, val] of Object.entries(data)) {
    if (!reserved.includes(key)) {
      fields[key] = val;
    }
  }

  // Resolve sphere name to sphereId for task moves
  const sphereName = data.sphere as string | undefined;
  if (sphereName && collection === "tasks") {
    const sphere = await findSphereByName(sphereName);
    if (!sphere) return {success: false, message: `Sphere not found: ${sphereName}`};
    fields.sphereId = sphere.id;
  }

  fields.lastTouched = admin.firestore.FieldValue.serverTimestamp();

  await db.collection(collection).doc(id).update(fields);
  return {success: true, message: sphereName ? `Moved to ${sphereName}` : "Entry updated"};
}

async function handleCreateSphere(data: Record<string, unknown>): Promise<{success: boolean; message: string; document_id?: string}> {
  const name = data.name as string;
  if (!name) return {success: false, message: "Missing required field: name"};

  // Resolve parentSphere name to parentId
  let parentId: string | null = (data.parentId as string) || null;
  const parentSphereName = data.parentSphere as string | undefined;
  if (!parentId && parentSphereName) {
    const parent = await findSphereByName(parentSphereName);
    if (!parent) return {success: false, message: `Parent sphere not found: ${parentSphereName}`};
    parentId = parent.id;
  }

  const sphereData: Record<string, unknown> = {
    name,
    goals: data.goals || "",
    parentId,
    type: data.type || "sphere",
    order: data.order || 99,
    lastTouched: admin.firestore.FieldValue.serverTimestamp(),
  };

  const ref = await db.collection("spheres").add(sphereData);
  return {success: true, message: `Sphere created: ${name}`, document_id: ref.id};
}

async function handleAddPersonField(data: Record<string, unknown>): Promise<{success: boolean; message: string}> {
  const fieldName = data.fieldName as string;
  if (!fieldName) return {success: false, message: "Missing required field: fieldName"};

  const peopleSphere = await findSphereByName("People");
  if (!peopleSphere) return {success: false, message: "People sphere not found"};

  await db.collection("spheres").doc(peopleSphere.id).update({
    personFields: admin.firestore.FieldValue.arrayUnion(fieldName),
  });

  return {success: true, message: `Added person field: ${fieldName}`};
}

// Main endpoint — supports both legacy send_data and new action-based routing
export const sendData = functions.https.onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({success: false, message: "Method not allowed"});
    return;
  }

  try {
    const body = req.body;
    functions.logger.info("Received request", {body: JSON.stringify(body)});

    // New action-based routing
    const action = body.action as string | undefined;
    if (action) {
      const data = (body.data && typeof body.data === "object") ? body.data : body;
      let result;

      switch (action) {
      case "create_task":
        result = await handleCreateTask(data);
        break;
      case "create_person":
        result = await handleCreatePerson(data);
        break;
      case "update_entry":
        result = await handleUpdateEntry(data);
        break;
      case "create_sphere":
        result = await handleCreateSphere(data);
        break;
      case "add_person_field":
        result = await handleAddPersonField(data);
        break;
      case "reparent_sphere": {
        const childName = data.name as string;
        const parentName = data.parentSphere as string;
        if (!childName || !parentName) {
          result = {success: false, message: "Need name and parentSphere"};
          break;
        }
        const child = await findSphereByName(childName);
        const parent = await findSphereByName(parentName);
        if (!child) { result = {success: false, message: `Child not found: ${childName}`}; break; }
        if (!parent) { result = {success: false, message: `Parent not found: ${parentName}`}; break; }
        await db.collection("spheres").doc(child.id).update({parentId: parent.id});
        result = {success: true, message: `Moved ${childName} under ${parentName}`};
        break;
      }
      default:
        result = {success: false, message: `Unknown action: ${action}`};
      }

      res.status(result.success ? 200 : 400).json(result);
      return;
    }

    // Legacy send_data path
    const collection = body.collection;
    if (!collection) {
      res.status(400).json({
        success: false,
        message: "Missing required field: collection",
        received: Object.keys(body),
      });
      return;
    }

    const allowedFields = VALID_COLLECTIONS[collection];
    if (!allowedFields) {
      res.status(400).json({
        success: false,
        message: `Invalid collection: ${collection}. ` +
          `Valid: ${Object.keys(VALID_COLLECTIONS).join(", ")}`,
      });
      return;
    }

    const data = body.data && typeof body.data === "object" ? body.data : body;

    const required = REQUIRED_FIELDS[collection] || [];
    for (const field of required) {
      if (!data[field]) {
        res.status(400).json({
          success: false,
          message: `Missing required field for ${collection}: ${field}`,
          received_keys: Object.keys(data),
        });
        return;
      }
    }

    const filtered: Record<string, unknown> = {};
    for (const key of allowedFields) {
      if (data[key] !== undefined) {
        filtered[key] = data[key];
      }
    }
    filtered.lastTouched = admin.firestore.FieldValue.serverTimestamp();

    const docRef = await db.collection(collection).add(filtered);

    functions.logger.info("Data saved", {
      documentId: docRef.id,
      collection,
    });

    res.status(200).json({
      success: true,
      document_id: docRef.id,
      message: `Saved to ${collection}`,
    });
  } catch (error) {
    functions.logger.error("Error saving data", error);
    res.status(500).json({
      success: false,
      message: "Internal server error",
    });
  }
});

// Migration function
export const migrateData = functions.https.onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({success: false, message: "Method not allowed"});
    return;
  }

  try {
    // Check if already migrated
    const metaDoc = await db.collection("_meta").doc("migration").get();
    if (metaDoc.exists) {
      res.status(200).json({success: true, message: "Already migrated"});
      return;
    }

    const batch = db.batch();
    const sphereIds: Record<string, string> = {};

    // 1. Create default spheres
    for (const sphere of DEFAULT_SPHERES) {
      const ref = db.collection("spheres").doc();
      const data: Record<string, unknown> = {
        name: sphere.name,
        goals: "",
        parentId: null,
        type: sphere.type,
        order: sphere.order,
        lastTouched: admin.firestore.FieldValue.serverTimestamp(),
      };
      if (sphere.personFields) {
        data.personFields = sphere.personFields;
      }
      batch.set(ref, data);
      sphereIds[sphere.name] = ref.id;
    }

    await batch.commit();
    functions.logger.info("Created default spheres", {sphereIds});

    // 2. Migrate people → person subspheres under People
    const peopleSnap = await db.collection("people").get();
    for (const doc of peopleSnap.docs) {
      const d = doc.data();
      const name = d.name || "Unknown";
      const parts = name.trim().split(/\s+/);
      const personData: Record<string, unknown> = {
        firstName: parts[0] || "",
        lastName: parts.slice(1).join(" ") || "",
        notes: d.context || "",
      };
      if (d.followUps && d.followUps.length > 0) {
        personData.followUps = d.followUps;
      }

      await db.collection("spheres").add({
        name,
        goals: "",
        parentId: sphereIds["People"],
        type: "person",
        order: 0,
        personData,
        lastTouched: d.lastTouched || admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    // 3. Migrate projects → tasks under Projects sphere
    const projectsSnap = await db.collection("projects").get();
    for (const doc of projectsSnap.docs) {
      const d = doc.data();
      const notes = [d.notes, d.nextAction].filter(Boolean).join("\n\nNext action: ");
      await db.collection("tasks").add({
        name: d.name || "Untitled Project",
        status: d.status === "done" ? "done" : "todo",
        notes: notes || null,
        importance: d.importance || 0,
        urgency: d.urgency || 0,
        sphereId: sphereIds["Projects"],
        parentTaskId: null,
        toDoDate: null,
        doneByDate: null,
        lastTouched: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    // 4. Migrate ideas → tasks under Ideas sphere
    const ideasSnap = await db.collection("ideas").get();
    for (const doc of ideasSnap.docs) {
      const d = doc.data();
      const notes = [d.oneLiner, d.notes].filter(Boolean).join("\n\n");
      await db.collection("tasks").add({
        name: d.title || "Untitled Idea",
        status: "todo",
        notes: notes || null,
        importance: d.importance || 0,
        urgency: d.urgency || 0,
        sphereId: sphereIds["Ideas"],
        parentTaskId: null,
        toDoDate: null,
        doneByDate: null,
        lastTouched: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    // 5. Migrate admin → tasks under Work sphere
    const adminSnap = await db.collection("admin").get();
    for (const doc of adminSnap.docs) {
      const d = doc.data();
      await db.collection("tasks").add({
        name: d.name || "Untitled Task",
        status: d.status === "done" ? "done" : "todo",
        notes: d.notes || null,
        importance: d.importance || 0,
        urgency: d.urgency || 0,
        sphereId: sphereIds["Work"],
        parentTaskId: null,
        toDoDate: d.dueDate || null,
        doneByDate: null,
        lastTouched: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    // 6. Set migration flag
    await db.collection("_meta").doc("migration").set({
      migratedAt: admin.firestore.FieldValue.serverTimestamp(),
      sphereIds,
    });

    res.status(200).json({
      success: true,
      message: "Migration complete",
      sphereIds,
      counts: {
        people: peopleSnap.size,
        projects: projectsSnap.size,
        ideas: ideasSnap.size,
        admin: adminSnap.size,
      },
    });
  } catch (error) {
    functions.logger.error("Migration error", error);
    res.status(500).json({success: false, message: "Migration failed"});
  }
});
