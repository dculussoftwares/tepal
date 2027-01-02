package com.dculus.tepal.feature.privateshare

import java.io.File
import java.util.UUID

/** Our part of the one folder other apps can be given files from: see `res/xml/share_paths.xml`. */
private const val SHARE_CACHE = "share/private"

/** An app that was handed a copy may still be reading it for a while, also after Tepal starts again. */
private const val KEEP_MILLIS = 60 * 60 * 1000L

/** Removes the copies of earlier days. Called when the app starts. */
fun clearOldShares(cacheDir: File, now: Long = System.currentTimeMillis()) {
    // Listed now, so that nothing made after this call can be among them.
    val old = File(cacheDir, SHARE_CACHE).listFiles().orEmpty().filter { now - it.lastModified() > KEEP_MILLIS }
    if (old.isNotEmpty()) Thread { old.forEach { it.deleteRecursively() } }.start()
}

/**
 * An empty folder for a new share, with a name never used before, so that an old address can not come to mean another
 * photo. The copies of earlier shares are deleted.
 */
fun newShareFolder(cacheDir: File): File {
    val root = File(cacheDir, SHARE_CACHE)
    root.listFiles()?.forEach { it.deleteRecursively() }
    val folder = File(root, UUID.randomUUID().toString())
    if (!folder.mkdirs()) throw java.io.IOException("no cache folder")
    return folder
}
