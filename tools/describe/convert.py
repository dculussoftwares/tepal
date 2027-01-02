"""Makes the files for search by description in describemodel/src/main/assets/describe from Meta's published model.

    python convert.py <folder with the two source files> <output folder> [--float]

Needs tensorflow 2.19, torch (only to open the file) and numpy. The sources and their licences are in docs/REUSE.md:

    https://huggingface.co/facebook/PE-Core-S16-384/resolve/aabf3b990573d8114ae6e501b4697106beac8f19/PE-Core-S16-384.pt
    https://huggingface.co/timm/PE-Core-S-16-384/resolve/3249a38eb1c432ec19231c6fe1774acb6a4e4efe/merges.txt

The layers are written out again here in TensorFlow from the published description of the model, so that each becomes an
operation LiteRT has. Weights are stored in 8 bits; --float keeps them whole, to compare with.

see.tflite     A photo. In: 1x384x384x3, RGB, 0..255, the whole picture pressed into a square. Out: 1x512, length 1.
read.tflite    Words. In: 1x32 numbers of word pieces (int32). Out: 1x512, length 1.
pieces.txt     How words are cut into pieces: one pair a line, the first line is the first to be joined.
"""
import hashlib
import sys

import numpy as np
import tensorflow as tf
import torch

SOURCES = {
    "PE-Core-S16-384.pt": "ccc8340a14ea3ebf557a288ba4ed4a5bc026ab98bb4da42fc745d44b4c5c5ffb",
    "merges.txt": "9fd691f7c8039210e0fced15865466c65820d09b63988b0174bfe25de299051a",
}

GRID = 24
PATCH = 16
SIDE = GRID * PATCH
SEE_WIDTH, SEE_HEADS, POOL_HEADS = 384, 6, 8
READ_WIDTH, READ_HEADS, WORDS = 512, 8, 32
LAYERS = 12


def source(folder, name):
    data = open(f"{folder}/{name}", "rb").read()
    found = hashlib.sha256(data).hexdigest()
    assert found == SOURCES[name], f"{name} is not the expected file: {found}"
    return data


def norm(x, w, name):
    mean = tf.reduce_mean(x, -1, keepdims=True)
    away = x - mean
    spread = tf.reduce_mean(away * away, -1, keepdims=True)
    return away * tf.math.rsqrt(spread + 1e-5) * w[f"{name}.weight"] + w[f"{name}.bias"]


def dense(x, weight, bias):
    """[weight] as PyTorch keeps it: one row for each output."""
    return tf.nn.bias_add(tf.matmul(x, weight.T), bias)


def mlp(x, w, name):
    x = dense(x, w[f"{name}.c_fc.weight"], w[f"{name}.c_fc.bias"])
    return dense(tf.nn.gelu(x), w[f"{name}.c_proj.weight"], w[f"{name}.c_proj.bias"])


def split(x, heads):
    return tf.transpose(tf.reshape(x, [x.shape[0], heads, x.shape[1] // heads]), [1, 0, 2])


def attend(q, k, v, mask=None):
    """Each [heads, rows, width of a head]. Returns [rows, width]."""
    score = tf.matmul(q, k, transpose_b=True) * (q.shape[-1] ** -0.5)
    if mask is not None:
        score += mask
    x = tf.transpose(tf.matmul(tf.nn.softmax(score), v), [1, 0, 2])
    return tf.reshape(x, [x.shape[0], x.shape[1] * x.shape[2]])


def turning():
    """The angle by which each pair of numbers is turned, so that a patch knows where it is: [577, 32]."""
    size = SEE_WIDTH // SEE_HEADS // 2
    speed = 1.0 / (10000 ** (np.arange(0, size, 2) / size))
    along = (np.arange(GRID) + 1)[:, None] * speed
    x = np.broadcast_to(along[None, :], (GRID, GRID, size // 2))
    y = np.broadcast_to(along[:, None], (GRID, GRID, size // 2))
    angles = np.concatenate([x, y], -1).reshape(GRID * GRID, size)
    # The first row is not a patch and stays as it is.
    return np.concatenate([np.zeros((1, size)), angles]).astype(np.float32)


def see(w):
    w = {k[len("visual."):]: v for k, v in w.items() if k.startswith("visual.")}
    angles = turning()
    cos, sin = np.cos(angles), np.sin(angles)

    # Numbers are turned in pairs of neighbours. With all the first ones in front and all the second ones behind, that
    # is two halves of the row. The order inside a head does not matter to attention.
    head = SEE_WIDTH // SEE_HEADS
    order = np.concatenate([np.arange(0, head, 2), np.arange(1, head, 2)])
    order = np.concatenate([order + h * head for h in range(SEE_HEADS)])

    def turn(x):
        one, two = x[:, :, :head // 2], x[:, :, head // 2:]
        return tf.concat([one * cos - two * sin, two * cos + one * sin], -1)

    @tf.function(input_signature=[tf.TensorSpec([1, SIDE, SIDE, 3], tf.float32, name="photo")])
    def run(x):
        x = x * (1 / 127.5) - 1.0
        x = tf.nn.conv2d(x, w["conv1.weight"].transpose(2, 3, 1, 0), PATCH, "VALID")
        x = tf.reshape(x, [GRID * GRID, SEE_WIDTH])
        x = tf.concat([w["class_embedding"][None, :], x], 0) + w["positional_embedding"]
        x = norm(x, w, "ln_pre")
        for i in range(LAYERS):
            name = f"transformer.resblocks.{i}"
            rows, bias = (np.split(w[f"{name}.attn.in_proj_{k}"], 3) for k in ("weight", "bias"))
            y = norm(x, w, f"{name}.ln_1")
            q, k = (turn(split(dense(y, rows[j][order], bias[j][order]), SEE_HEADS)) for j in (0, 1))
            y = attend(q, k, split(dense(y, rows[2], bias[2]), SEE_HEADS))
            x += dense(y, w[f"{name}.attn.out_proj.weight"], w[f"{name}.attn.out_proj.bias"])
            x += mlp(norm(x, w, f"{name}.ln_2"), w, f"{name}.mlp")
        x = norm(x, w, "ln_post")
        # One question to all patches gives the one answer about the photo.
        rows, bias = (np.split(w[f"attn_pool.attn.in_proj_{k}"], 3) for k in ("weight", "bias"))
        question = (w["attn_pool.probe"][0] @ rows[0].T + bias[0]).reshape(POOL_HEADS, 1, SEE_WIDTH // POOL_HEADS)
        y = attend(tf.constant(question), *(split(dense(x, rows[j], bias[j]), POOL_HEADS) for j in (1, 2)))
        x = dense(y, w["attn_pool.attn.out_proj.weight"], w["attn_pool.attn.out_proj.bias"])
        x += mlp(norm(x, w, "attn_pool.layernorm"), w, "attn_pool.mlp")
        return tf.math.l2_normalize(tf.matmul(x, w["proj"]), -1, name="meaning")

    return run


def read(w):
    later = np.triu(np.full((WORDS, WORDS), -1e4, np.float32), 1)[None]

    @tf.function(input_signature=[tf.TensorSpec([1, WORDS], tf.int32, name="pieces")])
    def run(pieces):
        # The piece that ends the text has the highest number. What it has gathered is the meaning of the text.
        end = tf.argmax(pieces, 1, output_type=tf.int32)
        x = tf.gather(tf.constant(w["token_embedding.weight"]), pieces[0]) + w["positional_embedding"]
        for i in range(LAYERS):
            name = f"transformer.resblocks.{i}"
            rows, bias = (np.split(w[f"{name}.attn.in_proj_{k}"], 3) for k in ("weight", "bias"))
            y = norm(x, w, f"{name}.ln_1")
            y = attend(*(split(dense(y, rows[j], bias[j]), READ_HEADS) for j in range(3)), later)
            x += dense(y, w[f"{name}.attn.out_proj.weight"], w[f"{name}.attn.out_proj.bias"])
            x += mlp(norm(x, w, f"{name}.ln_2"), w, f"{name}.mlp")
        x = tf.gather(norm(x, w, "ln_final"), end)
        return tf.math.l2_normalize(tf.matmul(x, w["text_projection"]), -1, name="meaning")

    return run


def convert(run, small):
    converter = tf.lite.TFLiteConverter.from_concrete_functions([run.get_concrete_function()], run)
    if small:
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
    return converter.convert()


def pieces(merges):
    """Without the line that names the version, and no more lines than the model has numbers for."""
    lines = merges.decode("utf-8").split("\n")[1:49152 - 256 - 2 + 1]
    assert len(lines) == 48894 and all(len(line.split(" ")) == 2 for line in lines)
    return ("\n".join(lines) + "\n").encode("utf-8")


if __name__ == "__main__":
    folder, out = sys.argv[1:3]
    small = "--float" not in sys.argv
    source(folder, "PE-Core-S16-384.pt")
    weights = torch.load(f"{folder}/PE-Core-S16-384.pt", weights_only=True)
    weights = {name: value.float().numpy() for name, value in weights.items()}
    made = {
        "see.tflite": convert(see(weights), small),
        "read.tflite": convert(read(weights), small),
        "pieces.txt": pieces(source(folder, "merges.txt")),
    }
    for name, data in made.items():
        open(f"{out}/{name}", "wb").write(data)
        print(name, len(data), hashlib.sha256(data).hexdigest())
