"""Compares the small models with the original ones, and sets the limits for "Best matches" and "Maybe these".

    python measure.py <folder from convert.py> <folder from convert.py --float> <COCO folder>

Writes limits.bin beside the small models. Needs numpy, pillow, ai-edge-litert and open_clip_torch (for the published way
of cutting words into pieces). The COCO folder (https://cocodataset.org, 2017) holds val2017, annotations and train2017;
of train2017 only the first 10,000 photos, by name, with an open licence are used (CC BY, CC BY-SA or no known rights).

Why limits need more than one number: a photo that fits "cat" well scores 0.30, one that fits "cat at the window" 0.38,
and a cat without a window still 0.31. So the score a good photo is likely to get is foretold from the words' own
numbers: 512 weights and a constant, learnt from parts of captions and the photos they were written for. Those 513
numbers are limits.bin (float32, little endian). Testing is done with val2017, which the learning never sees.
"""
import json
import multiprocessing
import re
import sys
from collections import defaultdict
from pathlib import Path

import numpy as np

SMALL, FLOAT, COCO = (Path(p) for p in sys.argv[1:4])
OPEN = (4, 5, 7, 8)

# The same numbers as in Meanings.kt.
SHARE, START, LOWEST, NEAR = 0.7, 0.285, 0.285, 0.04
MAYBE_BELOW, MAYBE_LOWEST, MAYBE_NEAR = 0.03, 0.27, 0.07

SMALL_WORDS = set("""a an the of on in at to with and is are it its by for from that this some his her their up down out next
near two one as while other very has have having being be into over there who which""".split())

# What to look for in captions and marked things to know whether a photo fits.
SENTENCES = {
    "cat at the window": ["cat|cats|kitten", "window|windows|windowsill|sill"],
    "dog on a sofa": ["dog|dogs|puppy", "sofa|couch|loveseat"],
    "sunset by the sea": ["sunset|sun|dusk|sunrise|evening", "sea|ocean|beach|water|shore|waves|bay"],
    "boats on water": ["boat|boats|ship|ships|sailboat|sailboats|yacht|ferry", "water|lake|ocean|river|sea|harbor|marina|dock|bay"],
    "birthday cake with candles": ["cake|cakes|cupcake|cupcakes", "candle|candles"],
    "lights at night": ["light|lights|lit|neon|street", "night|dark|evening|nighttime|dusk"],
    "airplane in the sky": ["airplane|plane|jet|airliner|aircraft|airplanes|planes|jets|biplane", "sky|flying|air|flies|clouds|flight"],
    "cat on a bed": ["cat|cats|kitten", "bed|beds|bedroom|blanket|sheets"],
    "laptop on a desk": ["laptop|laptops|computer|computers", "desk|table|workstation"],
    "red bus": ["red", "bus|buses"],
    "man surfing": ["man|men|guy|person|boy|people|surfer", "surf|surfing|surfboard|surfer|wave"],
    "train at a station": ["train|trains|locomotive", "station|platform|depot|tracks"],
    "sleeping cat": ["cat|cats|kitten", "sleeping|asleep|sleeps|laying|lying|resting|napping"],
    "yellow flowers": ["yellow", "flower|flowers|daisies|bouquet|roses|tulips|sunflowers"],
    "flowers in a vase": ["flower|flowers|daisies|bouquet|roses|tulips", "vase|vases|jar|pot"],
    "clock tower": ["clock|clocks", "tower|building|steeple|church"],
    "sheep on grass": ["sheep|lamb|lambs", "field|grass|pasture|meadow|grassy|grazing|hill"],
    "woman playing tennis": ["woman|women|lady|girl|female|player", "tennis"],
    "people eating at a table": ["people|men|women|family|group|person|man|woman", "eating|dining|meal|lunch|dinner|ready|food"],
    "dog at the beach": ["dog|dogs|puppy", "beach|shore|sand|ocean|coast"],
    "horse in a field": ["horse|horses|pony", "field|grass|pasture|meadow|grassy|grazing|hill"],
    "fruit at a market": ["fruit|fruits|bananas|apples|oranges|produce", "market|stand|store|stall|sale|display|vendor"],
}
NOT_A_DESCRIPTION = """asdfgh xqzt hello love tuesday rajesh priya amma john 2024 december the a blorf what important favourite
best ok img_2034 screenshot videos""".split() + ["my stuff", "hjkl hjkl", "kumar family", "last week"]


def model(file):
    from ai_edge_litert.interpreter import Interpreter
    lite = Interpreter(str(file), num_threads=1)
    lite.allocate_tensors()
    into, out = lite.get_input_details()[0]["index"], lite.get_output_details()[0]["index"]

    def run(value):
        lite.set_tensor(into, value)
        lite.invoke()
        return lite.get_tensor(out)[0].copy()
    return run


def see_part(job):
    from PIL import Image
    run = model(job[0])
    made = []
    for file in job[1]:
        photo = Image.open(file).convert("RGB").resize((384, 384), Image.BILINEAR)
        made.append(run(np.asarray(photo, np.float32)[None]))
    return np.stack(made)


def read_part(job):
    from open_clip.tokenizer import SimpleTokenizer
    cut = SimpleTokenizer(context_length=32)
    run = model(job[0])
    return np.stack([run(cut([text]).numpy().astype(np.int32)) for text in job[1]])


def spread(pool, work, file, values, size=100):
    return np.concatenate(pool.map(work, [(file, values[i:i + size]) for i in range(0, len(values), size)]))


def captions(name, wanted=None):
    """Names of photos in order, and what was written about each."""
    data = json.load(open(COCO / f"annotations/captions_{name}.json"))
    said = defaultdict(list)
    for one in data["annotations"]:
        said[one["image_id"]].append(one["caption"])
    photos = sorted(data["images"], key=lambda photo: photo["file_name"])
    if wanted:
        photos = [photo for photo in photos if photo["license"] in OPEN][:wanted]
    return photos, [said[photo["id"]] for photo in photos]


def parts(said):
    """Runs of one to five words that were written about at least five photos, with those photos."""
    found = defaultdict(set)
    for i, texts in enumerate(said):
        for text in texts:
            for piece in re.split(r"[^a-z\s]+", text.lower()):
                words = piece.split()
                for start in range(len(words)):
                    for end in range(start + 1, min(start + 5, len(words)) + 1):
                        run = words[start:end]
                        if run[-1] in SMALL_WORDS or (run[0] in SMALL_WORDS and run[0] != "a"):
                            continue
                        found[" ".join(run)].add(i)
    return {run: sorted(where) for run, where in sorted(found.items()) if 5 <= len(where) <= len(said) // 10}


def learn(words, photos, where):
    """Weights that foretell the mean of the three best scores. Parts seen on more photos count for more."""
    likely = np.array([np.sort(words[i] @ photos[at].T)[-3:].mean() for i, at in enumerate(where)])
    weight = np.sqrt(np.minimum([len(at) for at in where], 30))[:, None]
    x = np.c_[words, np.ones(len(words))] * weight
    return np.linalg.solve(x.T @ x + 10 * np.eye(513), x.T @ (likely[:, None] * weight))[:, 0]


def limit(words, weights):
    likely = np.c_[words, np.ones(len(words))] @ weights
    return np.maximum(SHARE * (likely - 0.28) + START, LOWEST)[:, None]


def choose(score, limits):
    top = score.max(1, keepdims=True)
    best = (score >= limits) & (score >= top - NEAR)
    maybe = (score >= np.maximum(limits - MAYBE_BELOW, MAYBE_LOWEST)) & (score >= top - MAYBE_NEAR) & ~best
    return best, maybe


def report(name, words, photos, fits, weights):
    limits = limit(words, weights)
    score = words @ photos.T
    best, maybe = choose(score, limits)
    # The same search in a library without any photo that fits.
    absent, _ = choose(np.where(fits, -1, score), limits)
    print(f"{name}: of the best {(best & fits).sum() / best.sum():.2f} fit, of the maybes {(maybe & fits).sum() / maybe.sum():.2f}; "
          f"{best.any(1).mean():.2f} of the searches have a best, {absent.any(1).mean():.2f} when nothing fits "
          f"(then usually {np.median(absent.sum(1)[absent.any(1)]):.0f}); usual sizes {np.median(best.sum(1)):.0f} and {np.median(maybe.sum(1)):.0f}")


def main():
    photos, said = captions("val2017")
    files = [COCO / "val2017" / photo["file_name"] for photo in photos]
    texts = [text for five in said for text in five[:5]]
    with multiprocessing.get_context("spawn").Pool(8) as pool:
        seen, words = {}, {}
        for name, folder in (("original", FLOAT), ("small", SMALL)):
            seen[name] = spread(pool, see_part, folder / "see.tflite", files)
            words[name] = spread(pool, read_part, folder / "read.tflite", texts, 500)
        for kind, both in (("photos", seen), ("captions", words)):
            alike = (both["original"] * both["small"]).sum(1)
            print(f"{kind}: likeness to the original, mean {alike.mean():.4f}, lowest {alike.min():.4f}")
        for name in seen:
            stored = np.round(seen[name] / np.abs(seen[name]).max(1, keepdims=True) * 127)
            stored /= np.linalg.norm(stored, axis=1, keepdims=True)
            for how, library in ((name, seen[name]), (f"{name}, photos kept in 8 bits", stored)):
                score = words[name] @ library.T
                own = score[np.arange(len(texts)), np.repeat(np.arange(len(files)), 5)]
                place = (score > own[:, None]).sum(1)
                print(f"{how}: recall at 1, 5, 10:", *(f"{(place < k).mean() * 100:.1f}" for k in (1, 5, 10)))

        open_photos, open_said = captions("train2017", 10_000)
        runs = parts(open_said)
        library = spread(pool, see_part, SMALL / "see.tflite", [COCO / "train2017" / p["file_name"] for p in open_photos])
        run_words = spread(pool, read_part, SMALL / "read.tflite", list(runs), 500).astype(np.float64)
        print(f"{len(library)} photos and {len(runs)} parts of captions to learn from")
        where = list(runs.values())

        marked = json.load(open(COCO / "annotations/instances_val2017.json"))
        names = {c["id"]: c["name"] for c in marked["categories"]}
        at = {photo["id"]: i for i, photo in enumerate(photos)}
        about = [" ".join(five).lower() for five in said]
        things = defaultdict(set)
        for one in marked["annotations"]:
            things[names[one["category_id"]]].add(at[one["image_id"]])
            about[at[one["image_id"]]] += f" {names[one['category_id']]} "
        mentions = lambda pattern: np.array([bool(re.search(rf"(?<![a-z])({pattern})(?![a-z])", text)) for text in about])
        thing_fits = np.stack([mentions(re.escape(name.split()[-1]) + "s?") | np.isin(np.arange(len(files)), list(things[name])) for name in names.values()])
        sentence_fits = np.stack([np.all([mentions(p) for p in patterns], 0) for patterns in SENTENCES.values()])
        tests = [spread(pool, read_part, SMALL / "read.tflite", list(q)).astype(np.float64)
                 for q in (names.values(), SENTENCES, NOT_A_DESCRIPTION)]

    val = seen["small"].astype(np.float64)
    # Tested with words the learning has not met: every part that has one of them is left out.
    tested = {w + s for q in [*names.values(), *SENTENCES] for w in q.split() for s in ("", "s")} - SMALL_WORDS
    kept = [i for i, run in enumerate(runs) if not tested & set(run.split())]
    for name, chosen in (("new words", kept), ("as shipped", range(len(runs)))):
        weights = learn(run_words[list(chosen)], library, [where[i] for i in chosen])
        print(f"-- {name}, learnt from {len(chosen)} parts")
        report("80 things", tests[0], val, thing_fits, weights)
        report("22 descriptions", tests[1], val, sentence_fits, weights)
        best, maybe = choose(tests[2] @ val.T, limit(tests[2], weights))
        print(f"not a description: {best.any(1).mean():.2f} have a best, {maybe.any(1).mean():.2f} a maybe")
    weights.astype("<f4").tofile(SMALL / "limits.bin")


if __name__ == "__main__":
    main()
