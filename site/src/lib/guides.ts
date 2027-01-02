// Guides, in the order the guides index and the "Related" lists show them.
export interface Guide {
  href: string;
  title: string;
  summary: string;
  group: Group;
}

/** The sets on the guides page, in order. "Related" shows guides of the same set first. */
export const GROUPS = {
  choose: { title: "Choose a gallery", text: "What to look for, and how the apps differ." },
  find: { title: "Find lost photos", text: "When a photo is deleted, hidden or not where you left it." },
  space: { title: "Free up space", text: "Clear what you don’t need without losing what you do." },
  privacy: { title: "Keep photos private", text: "What a photo says about you, and where your data goes." },
} as const;
export type Group = keyof typeof GROUPS;

export const GUIDES: Guide[] = [
  {
    href: "/guides/recover-deleted-photos-android",
    title: "How to recover deleted photos on Android",
    summary: "Where deleted photos go, how many days you have, and what still helps once the bin is empty.",
    group: "find",
  },
  {
    href: "/guides/offline-photo-gallery-android",
    title: "How to choose an offline photo gallery for Android",
    summary: "What “offline” should mean, and five checks that show whether a gallery keeps photos on your phone.",
    group: "choose",
  },
  {
    href: "/guides/remove-location-from-photos-android",
    title: "How to remove the location from a photo on Android",
    summary: "See whether a photo says where it was taken, take that out, and stop your camera adding it.",
    group: "privacy",
  },
  {
    href: "/guides/delete-duplicate-photos-android",
    title: "How to delete duplicate photos on Android safely",
    summary: "The difference between copies and look-alikes, and how to clear them without losing the good one.",
    group: "space",
  },
  {
    href: "/guides/move-photos-to-sd-card-android",
    title: "How to move photos to an SD card on Android",
    summary: "Copy first, check, then delete: how to free up space without risking the only copy.",
    group: "space",
  },
  {
    href: "/guides/simple-gallery-alternative",
    title: "Simple Gallery alternatives for Android",
    summary: "Fossify Gallery, Aves, Google Gallery and Tepal side by side, and which one suits you.",
    group: "choose",
  },
  {
    href: "/guides/photos-not-showing-in-gallery",
    title: "Photos not showing in your gallery: what to check",
    summary: "The photo is often still on the phone. Six things to check, in order.",
    group: "find",
  },
  {
    href: "/guides/whatsapp-photos-in-gallery",
    title: "How to stop WhatsApp photos showing in your gallery",
    summary: "One setting for new photos, and what to do with the old ones.",
    group: "find",
  },
  {
    href: "/guides/free-up-photo-storage",
    title: "How to free up photo storage without losing photos",
    summary: "Large videos first, then copies and screenshots, and the bin last.",
    group: "space",
  },
  {
    href: "/guides/make-video-smaller-android",
    title: "How to make a video smaller on Android",
    summary: "Cut it, save a smaller copy, and keep the original until you have checked.",
    group: "space",
  },
  {
    href: "/guides/group-photos-by-face-offline",
    title: "How to group photos by face without uploading them",
    summary: "What to ask before you turn face groups on, and how they work on the phone.",
    group: "privacy",
  },
];
