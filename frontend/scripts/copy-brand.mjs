// Copies the logo from brand/logo.svg (the one place it lives) for the site and browser icons.
import { copyFileSync, mkdirSync } from "node:fs";
mkdirSync("public", { recursive: true });
copyFileSync("../brand/logo.svg", "public/logo.svg");
copyFileSync("../brand/logo.svg", "app/icon.svg");
