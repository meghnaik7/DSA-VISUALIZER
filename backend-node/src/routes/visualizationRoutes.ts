import { Router } from "express";
import { buildVisualization, listLibraries } from "../controllers/visualizationController";
import { payloadSizeGuard } from "../middleware/requestValidator";

const router = Router();

router.get("/libraries", listLibraries);
router.post("/build", payloadSizeGuard, buildVisualization);

export default router;
