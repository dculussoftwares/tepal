package com.dculus.tepal.core.faces

/** One face as the grouping sees it. */
internal class GroupFace(
    val id: Long,
    val photo: Long,
    val print: Print,
    /** Large, sharp and turned to the camera. Only such a face may start a group or speak for one. */
    val good: Boolean,
    /** Who it belongs to, or null while nobody is sure enough. */
    var person: Long? = null,
)

/** What the grouping has to know about a person besides their faces. */
internal data class GroupPerson(val id: Long, val named: Boolean = false, val hidden: Boolean = false)

/** A person and a photo that does not show them, because somebody said so. */
internal data class Barred(val person: Long, val photo: Long)

/** Two people in a fixed order, so that one pair is always written the same way. */
@ConsistentCopyVisibility
internal data class PersonPair private constructor(val low: Long, val high: Long) {
    companion object {
        fun of(a: Long, b: Long) = PersonPair(minOf(a, b), maxOf(a, b))
    }
}

/** What one call of [Grouping.place] changed. */
internal class Placed(
    /** Face id to person id. */
    val faces: Map<Long, Long>,
    val created: List<Long>,
    /** Who went into whom, in that order. */
    val joined: List<Pair<Long, Long>>,
    /** Fresh likeness of the people this touched to all others. Any older value about [touched] is out of date. */
    val links: Map<PersonPair, Float>,
    val touched: Set<Long>,
    /** Copies of photos somebody was taken out of: they do not show that person either. */
    val barred: Set<Barred>,
)

/**
 * Puts faces into groups, a few new ones at a time. A new face is compared with some faces of every person and with
 * the faces nobody has yet, never everything with everything.
 *
 * Joining two people is far worse than splitting one, so every step asks for more than one likeness: the best one must
 * be high, and the next best must agree. What falls between is left alone, and pairs worth asking about come out as
 * [Placed.links]. The numbers were set with 13,000 photos of 5,700 people; see docs/ARCHITECTURE.md.
 */
internal class Grouping(
    people: List<GroupPerson>,
    faces: List<GroupFace>,
    barred: Set<Barred> = emptySet(),
    different: Set<PersonPair> = emptySet(),
    private val rules: Rules = Rules(),
    private val newId: () -> Long,
) {
    data class Rules(
        /** A face joins a person when its best likeness reaches [join] and its best three average [agree]. */
        val join: Float = 0.55f,
        val agree: Float = 0.50f,
        /** The same for a poor face, whose print says less. */
        val poorJoin: Float = 0.60f,
        /** Two faces that belong to nobody start a person. */
        val start: Float = 0.58f,
        /** Two groups become one by themselves. */
        val merge: Float = 0.60f,
        /** From here up to [merge] a pair is worth asking about. */
        val ask: Float = 0.40f,
        /** When somebody else is this close behind, nobody gets the face. */
        val margin: Float = 0.07f,
        /** Two faces in one photo are two people, unless they are as good as the same picture: a collage or a mirror. */
        val samePicture: Float = 0.85f,
        /** The same picture again, in a copied or moved file. */
        val copy: Float = 0.97f,
        /** How many faces speak for a person. */
        val speakers: Int = 32,
    )

    private inner class Person(val id: Long, val named: Boolean, val hidden: Boolean) {
        val faces = ArrayList<GroupFace>()
        val byPhoto = HashMap<Long, MutableList<GroupFace>>()

        /** An even sample of the good faces: those whose scrambled id is lowest, whatever order they came in. */
        val speakers = ArrayList<GroupFace>()

        fun add(face: GroupFace) {
            face.person = id
            faces += face
            byPhoto.getOrPut(face.photo) { ArrayList(1) } += face
            if (!face.good) return
            val rank = scrambled(face.id)
            val at = speakers.binarySearch { scrambled(it.id).compareTo(rank) }.let { if (it < 0) -it - 1 else it }
            if (at < rules.speakers) speakers.add(at, face)
            if (speakers.size > rules.speakers) speakers.removeAt(speakers.lastIndex)
        }
    }

    /** How well a face fits a person: its best likeness and the average of its best three. */
    private class Fit(val person: Person, val best: Float, val average: Float, val of: Int)

    private val barred = barred.toMutableSet()
    private val different = different.toMutableSet()
    private val people = LinkedHashMap<Long, Person>()
    private val loose = LinkedHashMap<Long, GroupFace>()

    /** Who a face was taken away from. */
    private val takenOut = ArrayList<Pair<GroupFace, Long>>()

    init {
        for (person in people) this.people[person.id] = Person(person.id, person.named, person.hidden)
        for (face in faces) {
            val person = face.person?.let(this.people::get)
            if (person == null) loose[face.id] = face.also { it.person = null } else person.add(face)
        }
        val byPhoto = barred.groupBy({ it.photo }, { it.person })
        if (byPhoto.isNotEmpty()) {
            for (face in faces) byPhoto[face.photo]?.forEach { if (it != face.person) takenOut += face to it }
        }
    }

    /** Finds a place for [faces], which must not be known yet. */
    fun place(faces: List<GroupFace>): Placed {
        val before = HashMap<Long, Long?>()
        val created = ArrayList<Long>()
        val joined = ArrayList<Pair<Long, Long>>()
        val touched = LinkedHashSet<Long>()
        val copied = LinkedHashSet<Barred>()
        for (face in faces) {
            for ((other, person) in takenOut) {
                if (other.photo != face.photo && face.print likeness other.print >= rules.copy) copied += Barred(person, face.photo)
            }
        }
        barred += copied
        for (inPhoto in faces.groupBy { it.photo }.values) {
            // The surest first: a photo has one face of each person.
            val sorted = if (inPhoto.size == 1) inPhoto else inPhoto.sortedByDescending { face -> fits(face).maxOfOrNull { it.best } ?: 0f }
            for (face in sorted) {
                before[face.id] = null
                placeOne(face, before, created, joined, touched)
            }
        }
        touched.retainAll(people.keys)
        val moved = HashMap<Long, Long>()
        for (id in before.keys) person(id)?.let { moved[id] = it }
        return Placed(moved, created.filter { it in people }, joined, links(touched), touched, copied)
    }

    private val owner = HashMap<Long, Long>()

    private fun person(face: Long): Long? {
        var id = owner[face] ?: return null
        while (true) id = gone[id] ?: return id
    }

    /** People who went into another one, and which. */
    private val gone = HashMap<Long, Long>()

    private fun placeOne(
        face: GroupFace,
        before: MutableMap<Long, Long?>,
        created: MutableList<Long>,
        joined: MutableList<Pair<Long, Long>>,
        touched: MutableSet<Long>,
    ) {
        val near = loose.values.mapNotNull { other ->
            val likeness = face.print likeness other.print
            if (likeness >= rules.join) other to likeness else null
        }.sortedByDescending { it.second }
        val fits = fits(face)
        val known = choose(face, fits, near)
        val home = known ?: start(face, near, fits)
        if (home == null) {
            loose[face.id] = face
            return
        }
        if (known == null) created += home.id else give(face, home)
        // Faces that waited for company. Those of a new person are already in it.
        for ((other, _) in near) {
            if (other.id !in loose) {
                before[other.id] = null
                continue
            }
            val fit = fit(other, home) ?: continue
            if (accepts(other, fit)) {
                give(other, home)
                before[other.id] = null
            }
        }
        touched += home.id
        var person: Person = home
        // The new face may be the bridge between two groups of one person.
        for (fit in fits) {
            if (fit.best < rules.join) continue
            val other = people[fit.person.id] ?: continue
            val self = people[person.id] ?: break
            if (other === self || !mayJoin(self, other) || link(self, other) < rules.merge) continue
            val (into, from) = listOf(self, other).sortedWith(FIRST).let { it[0] to it[1] }
            from.faces.forEach(into::add)
            people -= from.id
            gone[from.id] = into.id
            follow(from.id, into.id)
            joined += from.id to into.id
            touched += into.id
            person = into
        }
    }

    /** What was said about [from] now holds for [into]. */
    private fun follow(from: Long, into: Long) {
        barred.filter { it.person == from }.forEach {
            barred -= it
            barred += Barred(into, it.photo)
        }
        different.filter { it.low == from || it.high == from }.forEach {
            different -= it
            different += PersonPair.of(into, if (it.low == from) it.high else it.low)
        }
    }

    private fun give(face: GroupFace, to: Person) {
        loose -= face.id
        to.add(face)
        owner[face.id] = to.id
    }

    private fun fits(face: GroupFace): List<Fit> = people.values.mapNotNull { fit(face, it) }

    /** Null when [person] has no face that may speak for them, or cannot be in the photo. */
    private fun fit(face: GroupFace, person: Person): Fit? {
        if (person.speakers.isEmpty() || Barred(person.id, face.photo) in barred) return null
        var first = -1f
        var second = -1f
        var third = -1f
        for (speaker in person.speakers) {
            val likeness = face.print likeness speaker.print
            when {
                likeness > first -> { third = second; second = first; first = likeness }
                likeness > second -> { third = second; second = likeness }
                likeness > third -> third = likeness
            }
        }
        val average = when (person.speakers.size) {
            1 -> first
            2 -> (first + second) / 2
            else -> (first + second + third) / 3
        }
        return Fit(person, first, average, person.speakers.size)
    }

    private fun accepts(face: GroupFace, fit: Fit): Boolean {
        val enough = when {
            !face.good -> rules.poorJoin
            fit.of == 1 -> rules.start
            else -> rules.join
        }
        if (fit.best < enough || fit.average < rules.agree) return false
        return fit.person.byPhoto[face.photo].orEmpty().all { it.print likeness face.print >= rules.samePicture }
    }

    private fun choose(face: GroupFace, fits: List<Fit>, near: List<Pair<GroupFace, Float>>): Person? {
        val best = fits.filter { accepts(face, it) }.maxByOrNull { it.average } ?: return null
        val rival = fits.filter { it !== best && !sameOnceJoined(it.person, best.person) }.maxOfOrNull { it.average } ?: -1f
        if (best.average - rival < rules.margin) return null
        // More like a face that was taken out of this person than like the person.
        if (near.any { (other, likeness) -> likeness > best.best && Barred(best.person.id, other.photo) in barred }) return null
        return best.person
    }

    /** Two groups that are about to be joined do not compete for a face. */
    private fun sameOnceJoined(a: Person, b: Person) = mayJoin(a, b) && link(a, b) >= rules.merge

    private fun start(face: GroupFace, near: List<Pair<GroupFace, Float>>, fits: List<Fit>): Person? {
        if (!face.good) return null
        // Between two known people is no reason for a third.
        if (fits.any { accepts(face, it) }) return null
        val (partner, _) = near.firstOrNull { (other, likeness) ->
            likeness >= rules.start && other.good && other.photo != face.photo
        } ?: return null
        val person = Person(newId(), named = false, hidden = false)
        people[person.id] = person
        give(face, person)
        give(partner, person)
        return person
    }

    /** Average agreement of the smaller group's speakers with the larger group. */
    private fun link(a: Person, b: Person): Float {
        val (few, many) = if (a.speakers.size <= b.speakers.size) a to b else b to a
        if (few.speakers.isEmpty()) return 0f
        var sum = 0f
        for (speaker in few.speakers) sum += fitIgnoringPhoto(speaker, many)
        return sum / few.speakers.size
    }

    private fun fitIgnoringPhoto(face: GroupFace, person: Person): Float {
        val top = FloatArray(person.speakers.size) { face.print likeness person.speakers[it].print }
        top.sort()
        val count = minOf(3, top.size)
        var sum = 0f
        for (i in top.size - count until top.size) sum += top[i]
        return sum / count
    }

    /** Whether nothing the person said, and no photo, speaks against [a] and [b] being one. */
    private fun mayBeOne(a: Person, b: Person): Boolean {
        if (PersonPair.of(a.id, b.id) in different) return false
        val (few, many) = if (a.byPhoto.size <= b.byPhoto.size) a to b else b to a
        for ((photo, faces) in few.byPhoto) {
            if (Barred(many.id, photo) in barred) return false
            val others = many.byPhoto[photo] ?: continue
            if (faces.any { face -> others.any { it.print likeness face.print < rules.samePicture } }) return false
        }
        return barred.none { it.person == few.id && it.photo in many.byPhoto }
    }

    private fun mayJoin(a: Person, b: Person) = !(a.named && b.named) && a.hidden == b.hidden && mayBeOne(a, b)

    private fun links(touched: Set<Long>): Map<PersonPair, Float> {
        val links = HashMap<PersonPair, Float>()
        val able = people.values.filter { it.named || it.byPhoto.size >= SHOWN_FROM }
        for (id in touched) {
            val person = people.getValue(id)
            if (!person.named && person.byPhoto.size < SHOWN_FROM) continue
            for (other in able) {
                val pair = PersonPair.of(id, other.id)
                if (other === person || pair in links || !roughlyAlike(person, other)) continue
                val link = link(person, other)
                if (link >= rules.ask && mayBeOne(person, other)) links[pair] = link
            }
        }
        return links
    }

    /** A cheap look at a few speakers, so that most pairs cost next to nothing. */
    private fun roughlyAlike(a: Person, b: Person): Boolean = a.speakers.take(ROUGH).any { one ->
        b.speakers.take(ROUGH).any { it.print likeness one.print >= rules.ask * ROUGH_PART }
    }

    companion object {
        /** An unnamed group is shown from this many photos. */
        const val SHOWN_FROM = 3
        private const val ROUGH = 4
        private const val ROUGH_PART = 0.6f

        /** Who keeps their id: a named person, then the larger group, then the older one. */
        private val FIRST = compareByDescending<Person> { it.named }.thenByDescending { it.faces.size }.thenBy { it.id }

        private fun scrambled(id: Long): Long = (id * -7046029254386353131L).let { it xor (it ushr 32) }
    }
}
