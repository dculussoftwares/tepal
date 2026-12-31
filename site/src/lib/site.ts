// Links and facts used across the site. Keep the store id in sync with applicationId in app/build.gradle.kts.
export const SITE = "https://tepal.dculus.com";
/**
 * False until Tepal can be installed from Google Play. While false the site says "Coming to Google Play" and links to
 * no store page. Set it to true on release day: every button, the structured data and llms.txt follow.
 */
export const ON_PLAY: boolean = false;
export const PLAY = "https://play.google.com/store/apps/details?id=com.dculus.tepal";
export const SOURCE = "https://github.com/dculussoftwares/tepal";
export const ISSUES = `${SOURCE}/issues`;
export const VESPER = "https://vesper.dculus.com";
export const LUMEN = "https://lumen.dculus.com";
export const MAKER = { name: "Dculus", url: "https://dculus.com", github: "https://github.com/dculussoftwares" };
export const CONTACT_EMAIL = "support@dculus.com";
// minSdk 30 (app/build.gradle.kts).
export const MIN_ANDROID = "Android 11";

/** A Play link that tells Play Console which button the install came from (Acquisition reports). */
export function playLink(position: string): string {
  const referrer = `utm_source=tepal.dculus.com&utm_medium=website&utm_campaign=${position}&utm_content=${position}`;
  return `${PLAY}&referrer=${encodeURIComponent(referrer)}`;
}

// Website statistics (components/Analytics.astro). Both ids are public: they ship to every browser and can only send
// events. Both run on ANALYTICS_HOST only, so local builds are not counted.
export const ANALYTICS_HOST = "tepal.dculus.com";
/** Self-hosted OpenPanel, project `tepal`. Served first-party from tepal.dculus.com/_e by a Worker in dculus-infra. */
export const OPENPANEL_CLIENT_ID = "40210523-757d-49f1-9906-7d3c13b0e0ad";
export const OPENPANEL_API_URL = "/_e";
/** Google Analytics 4: web stream "Tepal website" in the property tepal-gallery-e42e, which the app reports to too. */
export const GA_MEASUREMENT_ID = "G-W7DY16SY87";

export interface Faq {
  q: string;
  a: string;
}
