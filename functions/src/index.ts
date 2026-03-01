import * as functions from "firebase-functions";
import * as admin from "firebase-admin";

admin.initializeApp();
const db = admin.firestore();

export const sendData = functions.https.onRequest(async (req, res) => {
  // Only allow POST
  if (req.method !== "POST") {
    res.status(405).json({success: false, message: "Method not allowed"});
    return;
  }

  try {
    const body = req.body;

    // Validate required fields
    if (!body.type || !body.data) {
      res.status(400).json({
        success: false,
        message: "Missing required fields: type, data",
      });
      return;
    }

    // Write to Firestore
    const docRef = await db.collection("captured_data").add({
      type: body.type,
      data: body.data,
      summary: body.summary || "",
      timestamp: admin.firestore.FieldValue.serverTimestamp(),
    });

    functions.logger.info("Data saved", {documentId: docRef.id, type: body.type});

    res.status(200).json({
      success: true,
      document_id: docRef.id,
      message: `Data saved successfully (${body.type})`,
    });
  } catch (error) {
    functions.logger.error("Error saving data", error);
    res.status(500).json({
      success: false,
      message: "Internal server error",
    });
  }
});
