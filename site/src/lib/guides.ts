// Guides, in the order the guides index and the "Related" lists show them.
export interface Guide {
  href: string;
  title: string;
  summary: string;
}

export const GUIDES: Guide[] = [
  {
    href: "/guides/recover-deleted-photos-android",
    title: "How to recover deleted photos on Android",
    summary: "Where deleted photos go, how many days you have, and what still helps once the bin is empty.",
  },
  {
    href: "/guides/offline-photo-gallery-android",
    title: "How to choose an offline photo gallery for Android",
    summary: "What “offline” should mean, and five checks that show whether a gallery keeps photos on your phone.",
  },
  {
    href: "/guides/remove-location-from-photos-android",
    title: "How to remove the location from a photo on Android",
    summary: "See whether a photo says where it was taken, take that out, and stop your camera adding it.",
  },
  {
    href: "/guides/delete-duplicate-photos-android",
    title: "How to delete duplicate photos on Android safely",
    summary: "The difference between copies and look-alikes, and how to clear them without losing the good one.",
  },
  {
    href: "/guides/move-photos-to-sd-card-android",
    title: "How to move photos to an SD card on Android",
    summary: "Copy first, check, then delete: how to free up space without risking the only copy.",
  },
];
