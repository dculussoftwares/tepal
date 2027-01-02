package com.dculus.tepal.core.media

import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/*
 * Rewrites a picture file keeping only the parts asked for, without decoding it. Used to take out a location
 * (feature/viewer) and to make and check clean copies for sharing (feature/privateshare).
 */

/** Throws [IOException] for a file that isn't a well formed JPEG, rather than passing anything through unchecked. */
fun filterJpeg(source: InputStream, out: OutputStream, keepExif: Boolean = true) {
    val input = DataInputStream(source.buffered())
    if (input.readUnsignedByte() != 0xFF || input.readUnsignedByte() != 0xD8) throw IOException("Not a JPEG")
    out.write(0xFF)
    out.write(0xD8)
    var marker = readMarker(input)
    while (marker != END_OF_IMAGE) {
        if (marker == 0x01 || marker in 0xD0..0xD7) {
            writeMarker(out, marker)
            marker = readMarker(input)
            continue
        }
        val length = input.readUnsignedShort()
        if (length < 2) throw IOException("Bad segment")
        val data = ByteArray(length - 2).also(input::readFully)
        if (keepSegment(marker, data) && (keepExif || marker != 0xE1)) {
            writeMarker(out, marker)
            out.write(length shr 8)
            out.write(length and 0xFF)
            out.write(data)
        }
        marker = if (marker == START_OF_SCAN) copyScan(input, out) else readMarker(input)
    }
    // Everything after the end of the picture is dropped: that is where motion video and extra images live.
    writeMarker(out, END_OF_IMAGE)
}

private const val END_OF_IMAGE = 0xD9
private const val START_OF_SCAN = 0xDA

private fun writeMarker(out: OutputStream, marker: Int) {
    out.write(0xFF)
    out.write(marker)
}

private fun readMarker(input: DataInputStream): Int {
    if (input.readUnsignedByte() != 0xFF) throw IOException("Marker expected")
    var marker = input.readUnsignedByte()
    while (marker == 0xFF) marker = input.readUnsignedByte()
    return marker
}

/** Copies the compressed picture data and returns the marker that ends it. */
private fun copyScan(input: DataInputStream, out: OutputStream): Int {
    while (true) {
        val byte = input.read()
        if (byte < 0) throw EOFException("Picture ends early")
        if (byte != 0xFF) {
            out.write(byte)
            continue
        }
        var next = input.readUnsignedByte()
        while (next == 0xFF) next = input.readUnsignedByte()
        if (next != 0x00 && next !in 0xD0..0xD7) return next
        writeMarker(out, next)
    }
}

private fun ByteArray.startsWith(text: String) = size >= text.length && text.indices.all { this[it] == text[it].code.toByte() }

private fun keepSegment(marker: Int, data: ByteArray): Boolean = when (marker) {
    0xE0 -> data.startsWith("JFIF")
    // The other kind of APP1 is XMP, plain or extended.
    0xE1 -> data.startsWith("Exif\u0000")
    // The other common APP2 is the index of appended images.
    0xE2 -> data.startsWith("ICC_PROFILE")
    0xEE -> data.startsWith("Adobe")
    in 0xE3..0xEF, 0xFE -> false
    else -> true
}

private const val PNG_SIGNATURE = 8
private val PNG_DROPPED = setOf("tEXt", "zTXt", "iTXt")

/** [keep] is asked about every chunk by name. */
fun filterPng(source: InputStream, out: OutputStream, keep: (String) -> Boolean = { it !in PNG_DROPPED }) {
    val input = DataInputStream(source.buffered())
    val signature = ByteArray(PNG_SIGNATURE).also(input::readFully)
    if (signature[1].toInt().toChar() != 'P' || signature[2].toInt().toChar() != 'N') throw IOException("Not a PNG")
    out.write(signature)
    do {
        val length = input.readInt()
        val type = ByteArray(4).also(input::readFully)
        if (length < 0) throw IOException("Bad chunk")
        val name = String(type, Charsets.US_ASCII)
        val kept = keep(name)
        if (kept) {
            out.writeInt(length)
            out.write(type)
        }
        // Data and checksum.
        input.pass(length + 4L, if (kept) out else null)
    } while (name != "IEND")
}

private val WEBP_KEPT = setOf("VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF", "ICCP", "EXIF")
private const val XMP_FLAG = 0x04

/** A WebP starts with its total size, so [open] is called once to measure and once to write. */
fun filterWebp(open: () -> InputStream, out: OutputStream) {
    val size = open().use { webpChunks(it, null) }
    out.write("RIFF".toByteArray())
    out.writeLittleEndian(size + 4)
    out.write("WEBP".toByteArray())
    open().use { webpChunks(it, out) }
}

/** Returns the number of bytes the kept chunks take, writing them when [out] is given. */
private fun webpChunks(source: InputStream, out: OutputStream?): Int {
    val input = DataInputStream(source.buffered())
    val header = ByteArray(12).also(input::readFully)
    if (String(header, 0, 4) != "RIFF" || String(header, 8, 4) != "WEBP") throw IOException("Not a WebP")
    var remaining = littleEndian(header, 4) - 4L
    var kept = 0
    val chunk = ByteArray(8)
    while (remaining >= chunk.size) {
        input.readFully(chunk)
        val name = String(chunk, 0, 4)
        val length = littleEndian(chunk, 4)
        val padded = length + (length and 1)
        if (length < 0 || padded > remaining - chunk.size) throw IOException("Bad chunk")
        remaining -= chunk.size + padded
        if (name !in WEBP_KEPT) {
            input.pass(padded.toLong(), null)
            continue
        }
        kept += chunk.size + padded
        if (out == null) {
            input.pass(padded.toLong(), null)
        } else if (name == "VP8X" && padded > 0) {
            val data = ByteArray(padded).also(input::readFully)
            data[0] = (data[0].toInt() and XMP_FLAG.inv()).toByte()
            out.write(chunk)
            out.write(data)
        } else {
            out.write(chunk)
            input.pass(padded.toLong(), out)
        }
    }
    return kept
}

private fun littleEndian(bytes: ByteArray, at: Int): Int =
    (0..3).sumOf { (bytes[at + it].toInt() and 0xFF) shl (8 * it) }

private fun OutputStream.writeLittleEndian(value: Int) = repeat(4) { write(value shr (8 * it) and 0xFF) }

private fun OutputStream.writeInt(value: Int) = repeat(4) { write(value shr (8 * (3 - it)) and 0xFF) }

private fun DataInputStream.pass(count: Long, out: OutputStream?) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var left = count
    while (left > 0) {
        val read = read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
        if (read < 0) throw EOFException("File ends early")
        out?.write(buffer, 0, read)
        left -= read
    }
}
