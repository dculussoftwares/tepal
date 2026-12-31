// llms.txt, built from the same facts and guide list as the pages.
import { GUIDES } from "../lib/guides";
import { MIN_ANDROID, ON_PLAY, PLAY, SITE, SOURCE } from "../lib/site";

export const GET = () =>
  new Response(`# Tepal: Private Photo Gallery

> Tepal is a free, open-source (Apache 2.0) photo gallery for ${MIN_ANDROID} and later, made by Dculus. It shows the photos and videos already on the phone by day, month and year and in albums, with offline search, an editor that always saves a copy, and a bin that keeps deleted photos for 30 days. No account, no ads, and photos are never uploaded. It is not a backup service. ${ON_PLAY ? "It is available on Google Play." : "It is not released yet and is coming to Google Play."}

## Pages

- [Tepal](${SITE}/): what the app does, and FAQ
- [About](${SITE}/about): who makes Tepal and how to reach us
- [Privacy policy](${SITE}/privacy): what stays on the phone, and what is sent only if the person agrees

## Guides

- [All guides](${SITE}/guides)
${GUIDES.map((g) => `- [${g.title}](${SITE}${g.href}): ${g.summary}`).join("\n")}

## Source

- [Source code (GitHub)](${SOURCE})
${ON_PLAY ? `- [Tepal on Google Play](${PLAY})\n` : ""}`);
