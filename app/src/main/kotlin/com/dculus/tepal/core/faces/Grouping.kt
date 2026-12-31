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
 * be high, the next best must agree, and the whole group must be about as close as it is among itself. Relatives often
 * pass the first two. What falls between is left alone, and pairs worth asking about come out as [Placed.links]. The
 * numbers were set with photos of 5,700 people; see docs/ARCHITECTURE.md.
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
        val join: Float = 0.57f,
        val agree: Float = 0.53f,
        /** The same for a poor face, whose print says less. */
        val poorJoin: Float = 0.60f,
        /** Its average likeness to all of them may be this much below what they have among themselves. */
        val slack: Float = 0.10f,
        /** Two faces that belong to nobody start a person. */
        val start: Float = 0.60f,
        /** Two groups become one by themselves when their best agreement reaches [merge] and, like a face, they fit as a whole. */
        val merge: Float = 0.60f,
        val mergeSlack: Float = 0.08f,
        /** From here up a pair that was not joined is worth asking about. */
        val ask: Float = 0.40f,
        /** When somebody else is this close behind, nobody gets the face. */
        val margin: Float = 0.07f,
        /**
         * What a few faces have among themselves says little: they may be two people who met by chance. So a group is
         * expected to be this close until its faces show otherwise, as if [unsure] more pairs of them were. Never closer.
         */
        val closest: Float = 0.66f,
        val unsure: Int = 10,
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
            known = null
        }

        private var known: Float? = null

        /** How alike the speakers are to each other on average, as far as that is known. */
        val closeness: Float
            get() = known ?: run {
                var sum = 0f
                for (i in speakers.indices) for (j in 0 until i) sum += speakers[i].print likeness speakers[j].print
                val pairs = speakers.size * (speakers.size - 1) / 2 + rules.unsure
                minOf((sum + rules.closest * rules.unsure) / pairs, rules.closest).also { known = it }
            }
    }

    /** How well a face fits a person: its best likeness, the average of its best three, and that of all. */
    private class Fit(val person: Person, val best: Float, val average: Float, val whole: Float)

    private val barred = barred.toMutableSet()
    private val different = different.toMutableSet()
    private val people = LinkedHashMap<Long, Person>()
    private val loose = LinkedHashMap<Long, GroupFace>()

    /** Loose faces that are alike, by face id. */
    private val alike = HashMap<Long, MutableList<Pair<GroupFace, Float>>>()

    /** Loose faces that nearly fitted a person, by person id. */
    private val hopeful = HashMap<Long, MutableSet<Long>>()

    /** How many faces a person had when the hopeful ones were last tried. */
    private val triedAt = HashMap<Long, Int>()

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
        placed.clear()
        val trying = LinkedHashMap<Long, Trial>()
        for (face in faces) {
            for (other in loose.values) {
                val likeness = face.print likeness other.print
                if (likeness < rules.join) continue
                alike.getOrPut(face.id) { ArrayList() } += other to likeness
                alike.getOrPut(other.id) { ArrayList() } += face to likeness
                if (other.id !in trying) trying[other.id] = Trial(other)
            }
            loose[face.id] = face
            trying[face.id] = Trial(face)
        }
        settle(trying, created, joined, touched)
        // Groups that have grown may now be sure about faces they were not sure about before.
        val again = LinkedHashMap<Long, Trial>()
        for (id in touched) {
            val person = people[id] ?: continue
            val waiting = hopeful[id] ?: continue
            if (person.faces.size * 4 < (triedAt[id] ?: 0) * 5) continue
            triedAt[id] = person.faces.size
            waiting.retainAll(loose.keys)
            for (face in waiting) again[face] = Trial(loose.getValue(face))
        }
        if (again.isNotEmpty()) settle(again, created, joined, touched)

        touched.retainAll(people.keys)
        return Placed(
            placed.associateWith { checkNotNull(person(it)) },
            created.filter { it in people },
            joined,
            links(touched),
            touched,
            copied,
        )
    }

    /** Faces that got a person in this call. */
    private val placed = LinkedHashSet<Long>()

    /** A loose face whose place is being looked for, and the people it is somewhat like. */
    private inner class Trial(val face: GroupFace) {
        val fits = HashMap<Long, Fit>()

        init {
            for (person in people.values) look(person)
        }

        fun look(person: Person) {
            val fit = fit(face, person)
            // Somebody further off is neither a home nor a rival.
            if (fit == null || fit.average < rules.agree - rules.margin) fits -= person.id else fits[person.id] = fit
        }
    }

    /**
     * Takes the surest step there is, again and again, until none is sure enough. So it matters little which of the
     * faces came first, and a group has its clear faces before it is asked about doubtful ones.
     */
    private fun settle(
        trying: MutableMap<Long, Trial>,
        created: MutableList<Long>,
        joined: MutableList<Pair<Long, Long>>,
        touched: MutableSet<Long>,
    ) {
        val bridges = LinkedHashSet<PersonPair>()
        while (true) {
            var best = 0f
            var step: (() -> Person)? = null
            for (trial in trying.values) {
                val face = trial.face
                val home = choose(face, trial.fits.values)
                if (home != null) {
                    if (home.average > best) {
                        best = home.average
                        step = { home.person.also { give(face, it) } }
                    }
                    continue
                }
                // Between two known people is no reason for a third.
                if (!face.good || trial.fits.values.any { accepts(face, it) }) continue
                for ((other, likeness) in alike[face.id].orEmpty()) {
                    if (likeness <= best || likeness < rules.start || !other.good || other.id !in loose || other.photo == face.photo) continue
                    best = likeness
                    step = { start(face, other).also { created += it.id } }
                }
            }
            val person = step?.invoke()
            if (person != null) {
                touched += person.id
                for (id in trying.keys.filter { it !in loose }) {
                    for (other in trying.remove(id)?.fits?.keys.orEmpty()) if (other != person.id) bridges += PersonPair.of(person.id, other)
                }
                for (trial in trying.values) trial.look(person)
                continue
            }
            val (into, from) = bridge(bridges) ?: break
            merge(from, into)
            joined += from.id to into.id
            touched += into.id
            for (pair in bridges.filter { it.low == from.id || it.high == from.id }) {
                bridges -= pair
                val other = if (pair.low == from.id) pair.high else pair.low
                if (other != into.id) bridges += PersonPair.of(into.id, other)
            }
            for (trial in trying.values) {
                trial.fits -= from.id
                trial.look(into)
            }
        }
        for (trial in trying.values) for (fit in trial.fits.values) {
            if (fit.best >= rules.join) hopeful.getOrPut(fit.person.id) { HashSet() } += trial.face.id
        }
    }

    /** The two groups that are most surely one person, the one that stays first. New faces have shown them to be alike. */
    private fun bridge(pairs: Set<PersonPair>): Pair<Person, Person>? = pairs.mapNotNull { pair ->
        val a = people[pair.low] ?: return@mapNotNull null
        val b = people[pair.high] ?: return@mapNotNull null
        if (isOne(a, b)) Triple(a, b, link(a, b)) else null
    }.maxByOrNull { it.third }?.let { (a, b, _) -> if (FIRST.compare(a, b) <= 0) a to b else b to a }

    /** Sure enough to join two groups unasked. */
    private fun isOne(a: Person, b: Person): Boolean =
        mayJoin(a, b) && link(a, b) >= rules.merge && across(a, b) >= minOf(a.closeness, b.closeness) - rules.mergeSlack

    /** Average likeness of all speakers of one to all of the other. */
    private fun across(a: Person, b: Person): Float {
        var sum = 0f
        for (one in a.speakers) for (other in b.speakers) sum += one.print likeness other.print
        return sum / (a.speakers.size * b.speakers.size)
    }

    private fun merge(from: Person, into: Person) {
        from.faces.forEach(into::add)
        people -= from.id
        gone[from.id] = into.id
        follow(from.id, into.id)
        hopeful.remove(from.id)?.let { hopeful.getOrPut(into.id) { HashSet() } += it }
    }

    private val owner = HashMap<Long, Long>()

    private fun person(face: Long): Long? {
        var id = owner[face] ?: return null
        while (true) id = gone[id] ?: return id
    }

    /** People who went into another one, and which. */
    private val gone = HashMap<Long, Long>()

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
        alike -= face.id
        to.add(face)
        owner[face.id] = to.id
        placed += face.id
    }

    /** Null when [person] has no face that may speak for them, or cannot be in the photo. */
    private fun fit(face: GroupFace, person: Person): Fit? {
        if (person.speakers.isEmpty() || Barred(person.id, face.photo) in barred) return null
        var first = -1f
        var second = -1f
        var third = -1f
        var sum = 0f
        for (speaker in person.speakers) {
            val likeness = face.print likeness speaker.print
            sum += likeness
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
        return Fit(person, first, average, sum / person.speakers.size)
    }

    private fun accepts(face: GroupFace, fit: Fit): Boolean {
        val enough = when {
            !face.good -> rules.poorJoin
            fit.person.speakers.size == 1 -> rules.start
            else -> rules.join
        }
        if (fit.best < enough || fit.average < rules.agree) return false
        // One face of somebody similar is enough to pass the test above, and would open the door to all the others.
        if (fit.whole < fit.person.closeness - rules.slack) return false
        return fit.person.byPhoto[face.photo].orEmpty().all { it.print likeness face.print >= rules.samePicture }
    }

    private fun choose(face: GroupFace, fits: Collection<Fit>): Fit? {
        val best = fits.filter { accepts(face, it) }.maxByOrNull { it.average } ?: return null
        val rival = fits.filter { it !== best && !isOne(it.person, best.person) }.maxOfOrNull { it.average } ?: -1f
        if (best.average - rival < rules.margin) return null
        // More like a face that was taken out of this person than like the person.
        val away = alike[face.id].orEmpty()
        if (away.any { (other, likeness) -> likeness > best.best && Barred(best.person.id, other.photo) in barred }) return null
        return best
    }

    private fun start(face: GroupFace, partner: GroupFace): Person {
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
