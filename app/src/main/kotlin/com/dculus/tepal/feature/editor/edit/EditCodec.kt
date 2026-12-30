package com.dculus.tepal.feature.editor.edit

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

private const val VERSION = 1

/**
 * Turns the choices and their undo history into bytes for saved state. Each different piece of text is written once
 * however many steps have it, so with at most [TextItem.MAX_ITEMS] items the result stays small enough for the
 * system to keep.
 */
object EditCodec {
    fun encode(steps: List<EditParams>): ByteArray {
        val words = steps.flatMap { step -> step.texts.map { it.words } }.distinct()
        val index = words.withIndex().associate { it.value to it.index }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(VERSION)
            out.writeShort(words.size)
            words.forEach(out::writeUTF)
            out.writeShort(steps.size)
            steps.forEach { step ->
                out.writeByte(step.turns)
                out.writeFloat(step.crop.left)
                out.writeFloat(step.crop.top)
                out.writeFloat(step.crop.right)
                out.writeFloat(step.crop.bottom)
                out.writeUTF(step.shape.name)
                out.writeBoolean(step.shapeTurned)
                AdjustTool.entries.forEach { out.writeByte(step.adjustments[it]) }
                out.writeUTF(step.filter.key)
                out.writeByte(step.strength)
                out.writeByte(step.texts.size)
                step.texts.forEach {
                    out.writeInt(it.id)
                    out.writeShort(index.getValue(it.words))
                    out.writeFloat(it.x)
                    out.writeFloat(it.y)
                    out.writeFloat(it.size)
                    out.writeFloat(it.angle)
                    out.writeUTF(it.colour.key)
                    out.writeBoolean(it.background)
                }
            }
        }
        return bytes.toByteArray()
    }

    /** Empty when the bytes are not ones this version wrote. */
    fun decode(bytes: ByteArray): List<EditParams> = try {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            if (input.readByte().toInt() != VERSION) return emptyList()
            val words = List(input.readShort().toInt()) { input.readUTF() }
            List(input.readShort().toInt()) { step(input, words) }
        }
    } catch (_: IOException) {
        emptyList()
    } catch (_: RuntimeException) {
        emptyList()
    }

    private fun step(input: DataInputStream, words: List<String>): EditParams {
        val turns = input.readByte().toInt()
        val crop = CropRect(input.readFloat(), input.readFloat(), input.readFloat(), input.readFloat())
        val shape = CropShape.valueOf(input.readUTF())
        val shapeTurned = input.readBoolean()
        var adjustments = Adjustments.None
        AdjustTool.entries.forEach { adjustments = adjustments.with(it, input.readByte().toInt()) }
        val filter = Filter.of(input.readUTF())
        val strength = input.readByte().toInt()
        val texts = List(input.readByte().toInt()) {
            TextItem(
                id = input.readInt(),
                words = words[input.readShort().toInt()],
                x = input.readFloat(),
                y = input.readFloat(),
                size = input.readFloat(),
                angle = input.readFloat(),
                colour = TextColour.of(input.readUTF()),
                background = input.readBoolean(),
            )
        }
        return EditParams(turns, crop, shape, shapeTurned, adjustments, filter, strength, texts)
    }
}
