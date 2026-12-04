import { copyFileSync, existsSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const directory = path.dirname(fileURLToPath(import.meta.url));
const source = path.resolve(directory, "../firestore.rules");
const destination = path.resolve(directory, "firestore.rules");

if (!existsSync(source)) {
  console.error("Cannot find canonical Firestore Rules at:", source);
  process.exit(1);
}

copyFileSync(source, destination);
console.log("Synchronized firestore-tests/firestore.rules from the repository-root firestore.rules.");
