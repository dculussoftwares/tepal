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

/**
 * Website statistics: our own OpenPanel, without cookies, served first-party from tepal.dculus.com/_e by a Worker in
 * dculus-infra. Paste the client id of the OpenPanel project `tepal` here (public: it can only send events). While it is
 * empty nothing is counted, and the privacy policy says so.
 */
export const OPENPANEL_CLIENT_ID: string = "";
export const OPENPANEL_API_URL = "/_e";
export const ANALYTICS_HOST = "tepal.dculus.com";

export interface Faq {
  q: string;
  a: string;
}
