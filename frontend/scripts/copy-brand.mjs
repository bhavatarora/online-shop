// Copies the logo from brand/logo.svg (the one place it lives) for the site and browser icons, and draws the PNG
// icons that phones need to put the shop on the home screen.
import { copyFileSync, mkdirSync } from "node:fs";
import sharp from "sharp";

mkdirSync("public/icons", { recursive: true });
copyFileSync("../brand/logo.svg", "public/logo.svg");
copyFileSync("../brand/logo.svg", "app/icon.svg");

const logo = "../brand/logo.svg";
await sharp(logo, { density: 384 }).resize(192, 192).png().toFile("public/icons/icon-192.png");
await sharp(logo, { density: 768 }).resize(512, 512).png().toFile("public/icons/icon-512.png");
await sharp(logo, { density: 384 }).resize(180, 180).png().toFile("app/apple-icon.png");
// Phones may cut a maskable icon to a circle, so the logo keeps a margin on the brand colour.
await sharp(logo, { density: 768 }).resize(410, 410).flatten({ background: "#0F5B4F" })
  .extend({ top: 51, bottom: 51, left: 51, right: 51, background: "#0F5B4F" }).png().toFile("public/icons/maskable-512.png");
