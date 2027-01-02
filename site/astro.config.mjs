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
  "/": "2027-01-02",
  "/about": "2027-01-02",
  "/guides": "2027-01-02",
  "/privacy": "2027-01-02",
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
  // The styles are small, so they go in the page: the first paint then waits for one file less.
  build: { format: "file", inlineStylesheets: "always" },
  integrations: [
    sitemap({
      serialize(item) {
        const date = lastChanged(new URL(item.url).pathname);
        if (!date) throw new Error(`No date for ${item.url}: add it to CHANGED, or "updated" to the guide.`);
        return { ...item, lastmod: date };
      },
    }),
  ],
});
