// Static site for tepal.dculus.com, served from Cloudflare Workers static assets (wrangler.jsonc).
// Pages are built as files (privacy.html); Cloudflare serves them at clean URLs (/privacy). The Play listing and the
// app link to /privacy, so keep that address.
// Set up like dculussoftwares/lumen (site/, MIT, Copyright (c) 2026 Dculus Softwares).
import { readFileSync } from "node:fs";
import { defineConfig } from "astro/config";
import sitemap from "@astrojs/sitemap";

// Dates for the sitemap: when the page's content last changed, never the build time.
// Update these with the page. Guides use the `updated` date in their own file.
const CHANGED = {
  "/": "2026-12-31",
  "/about": "2026-12-31",
  "/guides": "2026-12-31",
  "/privacy": "2026-12-31",
};

/** @param {string} path */
function lastChanged(path) {
  if (!path.startsWith("/guides/")) return CHANGED[path];
  const source = readFileSync(new URL(`./src/pages${path}.astro`, import.meta.url), "utf8");
  return source.match(/updated="(\d{4}-\d{2}-\d{2})"/)?.[1];
}

export default defineConfig({
  site: "https://tepal.dculus.com",
  trailingSlash: "never",
  build: { format: "file" },
  integrations: [
    sitemap({
      serialize(item) {
        const date = lastChanged(new URL(item.url).pathname);
        return date ? { ...item, lastmod: date } : item;
      },
    }),
  ],
});
