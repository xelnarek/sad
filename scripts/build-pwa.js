#!/usr/bin/env node
"use strict";

const fs = require("node:fs");
const path = require("node:path");

const root = path.resolve(__dirname, "..");
const output = path.join(root, "app", "build", "pwa");
const apkInput = path.join(root, "app", "build", "pwa-apk-input");
const sourceHtml = path.join(root, "app", "KapiKluska_Web_Admin_Standalone.html");
const publicFiles = ["manifest.webmanifest", "sw.js", "offline.html", "icon.svg"];
const apkFiles = fs.existsSync(apkInput)
  ? fs.readdirSync(apkInput).filter((filename) => filename.toLowerCase().endsWith(".apk"))
  : [];

if (apkFiles.length > 1) {
  throw new Error("Expected at most one APK signed with the established update certificate.");
}

let html = fs.readFileSync(sourceHtml, "utf8");
if (!html.includes("</head>") || !html.includes("</body>")) {
  throw new Error("Standalone web app must contain closing head and body tags.");
}
if (html.includes('rel="manifest"') || html.includes("navigator.serviceWorker.register")) {
  throw new Error("Standalone web app already contains PWA metadata; update this builder.");
}

const metadata = `  <meta name="theme-color" content="#07090d">
  <meta name="apple-mobile-web-app-capable" content="yes">
  <meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
  <link rel="manifest" href="./manifest.webmanifest">
  <link rel="icon" href="./icon.svg" type="image/svg+xml">
  <link rel="apple-touch-icon" href="./icon.svg">
`;
html = html.replace("</head>", `${metadata}</head>`);

const apkLink = apkFiles.length === 1
  ? `        <a href="./KapiKluska-debug.apk" download title="Pobierz APK podpisany certyfikatem zgodnym z wcześniejszą instalacją" class="px-2.5 py-1.5 rounded-lg bg-emerald-600/20 hover:bg-emerald-600/35 text-emerald-300 border border-emerald-500/40 transition flex items-center gap-1.5 text-xs font-bold">
          <i data-lucide="download" class="w-3.5 h-3.5"></i>
          <span>APK debug</span>
        </a>
`
  : `        <span title="APK nie jest publikowany bez zweryfikowanego oryginalnego certyfikatu podpisującego" class="px-2.5 py-1.5 rounded-lg bg-slate-700/40 text-slate-400 border border-slate-600/40 text-xs font-bold">
          APK niedostępny — brak zweryfikowanego podpisu
        </span>
`;
const authButton = '        <button id="google-auth-btn"';
if (!html.includes(authButton)) {
  throw new Error("Standalone web app is missing the Google sign-in button insertion point.");
}
html = html.replace(authButton, `${apkLink}${authButton}`);

const registration = `  <script>
    if ("serviceWorker" in navigator) {
      window.addEventListener("load", () => {
        navigator.serviceWorker.register("./sw.js").catch((error) => {
          console.error("PWA service worker registration failed:", error);
        });
      });
    }
  </script>
`;
html = html.replace("</body>", `${registration}</body>`);

fs.rmSync(output, { recursive: true, force: true });
fs.mkdirSync(output, { recursive: true });
fs.writeFileSync(path.join(output, "index.html"), html);
if (apkFiles.length === 1) {
  fs.copyFileSync(path.join(apkInput, apkFiles[0]), path.join(output, "KapiKluska-debug.apk"));
}
for (const filename of publicFiles) {
  fs.copyFileSync(path.join(root, "public", filename), path.join(output, filename));
}
fs.writeFileSync(path.join(output, ".nojekyll"), "");
console.log(`Built PWA into ${path.relative(root, output)}.`);
