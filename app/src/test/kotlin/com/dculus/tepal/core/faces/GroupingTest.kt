package com.dculus.tepal.core.faces

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupingTest {
    private val people = Lookalikes()
    private var lastId = 100L
    private var lastFace = 0L

    private fun grouping(
        faces: List<GroupFace> = emptyList(),
        known: List<GroupPerson> = emptyList(),
        barred: Set<Barred> = emptySet(),
        different: Set<PersonPair> = emptySet(),
    ) = Grouping(known, faces, barred, different) { ++lastId }

    private fun face(print: Print, photo: Long = ++lastFace, good: Boolean = true, person: Long? = null) =
        GroupFace(++lastFace, photo, print, good, person)

    private fun faces(who: FloatArray, count: Int, person: Long? = null) = List(count) { face(people.picture(who), person = person) }

    @Test
    fun `everyone gets a group of their own, whatever order the photos come in`() {
        val anna = faces(people.someone(), 12)
        val ben = faces(people.someone(), 7)
        val stranger = face(people.picture(people.someone()))
        val grouping = grouping()
        val owner = HashMap<Long, Long>()

        for (batch in (anna + ben + stranger).shuffled(java.util.Random(3)).chunked(4)) owner += grouping.place(batch).faces

        assertEquals(1, anna.map { owner[it.id] }.toSet().size)
        assertEquals(1, ben.map { owner[it.id] }.toSet().size)
        assertTrue(owner[anna[0].id] != owner[ben[0].id])
        assertNull(owner[stranger.id])
    }

    @Test
    fun `a person who is known keeps their id`() {
        val anna = people.someone()
        val placed = grouping(faces(anna, 5, person = 4), listOf(GroupPerson(4))).place(faces(anna, 3))

        assertEquals(setOf(4L), placed.faces.values.toSet())
        assertEquals(emptyList<Long>(), placed.created)
    }

    @Test
    fun `two faces in one photo are two people, however alike`() {
        val twins = people.someone()
        val grouping = grouping(faces(twins, 5, person = 4), listOf(GroupPerson(4)))

        val placed = grouping.place(listOf(face(people.picture(twins), photo = 999), face(people.picture(twins), photo = 999)))

        assertEquals(1, placed.faces.size)
    }

    @Test
    fun `the same picture twice in a collage is one person`() {
        val anna = people.someone()
        val print = people.picture(anna)
        val grouping = grouping(faces(anna, 5, person = 4), listOf(GroupPerson(4)))

        assertEquals(2, grouping.place(listOf(face(print, photo = 999), face(print, photo = 999))).faces.size)
    }

    @Test
    fun `poor faces start no group, but join one that is sure`() {
        val anna = people.someone()
        val alone = grouping()
        assertEquals(0, alone.place(List(4) { face(people.picture(anna), good = false) }).faces.size)

        // Good photos turn up later, and the poor ones that waited go along.
        val placed = alone.place(faces(anna, 3))
        assertEquals(1, placed.created.size)
        assertTrue("${placed.faces.size}", placed.faces.size >= 6)
    }

    @Test
    fun `a new face can show that two groups are one person`() {
        val anna = people.someone()
        val known = faces(anna, 4, person = 1) + faces(anna, 6, person = 2)
        val placed = grouping(known, listOf(GroupPerson(1), GroupPerson(2))).place(faces(anna, 1))

        assertEquals(listOf(1L to 2L), placed.joined)
        assertEquals(setOf(2L), placed.faces.values.toSet())
    }

    @Test
    fun `the named one stays when two groups become one`() {
        val anna = people.someone()
        val known = faces(anna, 4, person = 1) + faces(anna, 6, person = 2)
        val placed = grouping(known, listOf(GroupPerson(1, named = true), GroupPerson(2))).place(faces(anna, 1))

        assertEquals(listOf(2L to 1L), placed.joined)
    }

    @Test
    fun `nothing joins two named people, a hidden and a shown one, or two said to be different`() {
        val anna = people.someone()
        val known = { faces(anna, 4, person = 1) + faces(anna, 6, person = 2) }
        val named = listOf(GroupPerson(1, named = true), GroupPerson(2, named = true))
        val oneHidden = listOf(GroupPerson(1, hidden = true), GroupPerson(2))
        val plain = listOf(GroupPerson(1), GroupPerson(2))

        assertEquals(0, grouping(known(), named).place(faces(anna, 3)).joined.size)
        assertEquals(0, grouping(known(), oneHidden).place(faces(anna, 3)).joined.size)
        assertEquals(0, grouping(known(), plain, different = setOf(PersonPair.of(2, 1))).place(faces(anna, 3)).joined.size)
    }

    @Test
    fun `two people seen in one photo are never joined, nor asked about`() {
        val anna = people.someone()
        val known = faces(anna, 4, person = 1) + faces(anna, 6, person = 2) +
            face(people.picture(anna), photo = 999, person = 1) + face(people.picture(anna), photo = 999, person = 2)
        val placed = grouping(known, listOf(GroupPerson(1), GroupPerson(2))).place(faces(anna, 3))

        assertEquals(0, placed.joined.size)
        assertEquals(emptyMap<PersonPair, Float>(), placed.links)
    }

    @Test
    fun `a face between two people goes to neither`() {
        val anna = people.someone()
        val sister = people.like(anna, 0.75f)
        val known = List(6) { face(people.picture(anna, 0.95f), person = 1) } + List(6) { face(people.picture(sister, 0.95f), person = 2) }
        val between = FloatArray(PRINT_SIZE) { anna[it] + sister[it] }
        val people = listOf(GroupPerson(1, named = true), GroupPerson(2, named = true))

        val placed = grouping(known, people).place(listOf(face(checkNotNull(Print.of(between)))))

        assertEquals(emptyMap<Long, Long>(), placed.faces)
    }

    @Test
    fun `groups that are somewhat alike are asked about, others are not`() {
        val anna = people.someone()
        val older = people.like(anna, 0.68f)
        val known = List(6) { face(people.picture(anna), person = 1) } + List(6) { face(people.picture(older), person = 2) } +
            faces(people.someone(), 6, person = 3)
        val grouping = grouping(known, listOf(GroupPerson(1), GroupPerson(2), GroupPerson(3)))

        val placed = grouping.place(List(2) { face(people.picture(anna)) })

        assertEquals(setOf(PersonPair.of(1, 2)), placed.links.keys)
        assertEquals(0, placed.joined.size)
    }

    @Test
    fun `a photo somebody was taken out of never gets them back`() {
        val anna = people.someone()
        val wrong = face(people.picture(anna))
        val grouping = grouping(faces(anna, 6, person = 1), listOf(GroupPerson(1)), barred = setOf(Barred(1, wrong.photo)))

        assertEquals(emptyMap<Long, Long>(), grouping.place(listOf(wrong)).faces)
    }

    @Test
    fun `a copy of such a photo does not either`() {
        val anna = people.someone()
        val print = people.picture(anna)
        val wrong = face(print)
        val grouping = grouping(faces(anna, 6, person = 1) + wrong, listOf(GroupPerson(1)), barred = setOf(Barred(1, wrong.photo)))
        val copy = face(print)

        val placed = grouping.place(listOf(copy))

        assertTrue(1L !in placed.faces.values)
        assertEquals(setOf(Barred(1, copy.photo)), placed.barred)
    }

    @Test
    fun `what was said about a group still holds after it became part of another`() {
        val anna = people.someone()
        val barredPhoto = 5_000L
        val grouping = grouping(
            faces(anna, 4, person = 1) + faces(anna, 6, person = 2),
            listOf(GroupPerson(1), GroupPerson(2)),
            barred = setOf(Barred(1, barredPhoto)),
        )
        assertEquals(1, grouping.place(faces(anna, 1)).joined.size)

        assertEquals(emptyMap<Long, Long>(), grouping.place(listOf(face(people.picture(anna), photo = barredPhoto))).faces)
    }

    /** Puts the photos into groups [size] at a time and tells who is with whom. */
    private fun groups(faces: List<GroupFace>, size: Int): Set<Set<Long>> {
        val owner = HashMap<Long, Long>()
        val grouping = grouping()
        for (batch in faces.chunked(size)) {
            val placed = grouping.place(batch.map { GroupFace(it.id, it.photo, it.print, it.good) })
            for ((from, into) in placed.joined) owner.replaceAll { _, person -> if (person == from) into else person }
            owner += placed.faces
        }
        return owner.entries.groupBy({ it.value }, { it.key }).values.mapTo(HashSet()) { it.toSet() }
    }

    @Test
    fun `two sisters stay apart, whoever comes first and however few at a time`() {
        val serious = people.someone()
        // One is as alike to the other as real sisters were, and one of her photos could be either.
        val sister = people.like(serious, 0.7f)
        val middle = checkNotNull(Print.of(FloatArray(PRINT_SIZE) { serious[it] + sister[it] })).bytes
        val length = sqrt(middle.sumOf { (it * it).toDouble() }).toFloat()
        val between = people.picture(FloatArray(PRINT_SIZE) { middle[it] / length }, 0.6f)
        val first = List(14) { face(people.picture(serious, 0.66f)) }
        val second = List(12) { face(people.picture(sister, 0.62f)) } + face(between)
        val firstIds = first.map { it.id }.toSet()
        val secondIds = second.map { it.id }.toSet()

        for (order in 0L until 60L) {
            for (group in groups((first + second).shuffled(java.util.Random(order)), listOf(1, 5, 20, 50)[(order % 4).toInt()])) {
                val both = minOf(group.count { it in firstIds }, group.count { it in secondIds })
                assertTrue("order $order: $both of the other sister", both < 2)
            }
        }
    }

    @Test
    fun `one face that is like somebody does not bring everybody it knows`() {
        val anna = people.someone()
        val sister = people.like(anna, 0.68f)
        val door = checkNotNull(Print.of(FloatArray(PRINT_SIZE) { anna[it] + sister[it] }))
        val known = List(8) { face(people.picture(anna), person = 1) } + List(2) { face(door, person = 1) }

        val placed = grouping(known, listOf(GroupPerson(1))).place(List(6) { face(people.picture(sister)) })

        assertTrue(1L !in placed.faces.values)
        assertEquals(1, placed.created.size)
        assertEquals(0, placed.joined.size)
    }

    @Test
    fun `the order inside a batch changes nothing`() {
        val faces = List(4) { faces(people.someone(), 6) }.flatten() + faces(people.like(people.someone(), 0.7f), 3)
        val expected = groups(faces, faces.size)

        assertEquals(5, expected.size)
        for (order in 1L..20L) assertEquals(expected, groups(faces.shuffled(java.util.Random(order)), faces.size))
    }

    @Test
    fun `a face nobody was sure about is tried again when the group has grown`() {
        val anna = people.someone()
        val grouping = grouping(faces(anna, 3, person = 1), listOf(GroupPerson(1)))
        val doubtful = List(12) { face(people.picture(anna, 0.45f)) }
        val waiting = doubtful.map { it.id }.toSet() - grouping.place(doubtful).faces.keys
        assertTrue(waiting.isNotEmpty())

        val later = grouping.place(List(20) { face(people.picture(anna, 0.6f)) })

        assertTrue(later.faces.keys.any { it in waiting })
    }
}
