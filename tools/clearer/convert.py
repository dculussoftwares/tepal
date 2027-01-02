"""Makes app/src/main/assets/clearer/clearer.tflite from the published Real-ESRGAN weights.

    python convert.py <folder with the .pth file> <output file>
    python convert.py <folder with the .pth file> <output file> <folder with photos>

Needs tensorflow 2.19 and torch 2.16. The source and its licence are in docs/REUSE.md. Get the file from
https://github.com/xinntao/Real-ESRGAN/releases/download/v0.2.5.0/realesr-general-wdn-x4v3.pth

With photos it also compares the result with the original network, and prints the PSNR between the two.

clearer.tflite   In: "picture" 1x192x192x3, RGB, 0..1, and "strength" 1x192x192x1, 0..1.
                 Out: 1x384x384x3, the same picture with twice the width and height.

What is inside, all measured in docs/ARCHITECTURE.md ("Make clearer"):
- The original makes a picture four times as wide and high. Tepal wants twice, which is best made by averaging each 2x2
  pixels. Averaging is linear, so it is done here in the weights of the last layer, and nothing large is ever made.
- The network shifts colours a little. The smooth part of the difference is taken out again.
- "strength" says how much of the network to use at each place. The rest is plain (bicubic) enlarging. Tepal uses less
  on faces, so that they stay who they are.
- Weights are stored as 16-bit floats. In 8 bits it is about three times as fast, but each tile then gets rounding of its
  own: neighbours differ by 2.5 of 255 levels on average, and some photos end 27 dB from the original network.
"""
import glob
import hashlib
import os
import sys

import numpy as np
import tensorflow as tf
import torch

SOURCE = "realesr-general-wdn-x4v3.pth"
SHA256 = "1641f8c4464b9f097c9fdda5589273713f67cf59f3d909e0bd688f0cee269dca"
TILE = 192
LAYERS = 34


def load(folder):
    path = f"{folder}/{SOURCE}"
    data = open(path, "rb").read()
    assert hashlib.sha256(data).hexdigest() == SHA256, f"{SOURCE} is not the expected file"
    return {k: v.numpy() for k, v in torch.load(path, map_location="cpu", weights_only=True)["params"].items()}


def halved(values):
    """48 numbers for each pixel are a 4x4 block in three colours. Averages its 2x2 corners, in TensorFlow's order."""
    blocks = values.reshape(3, 4, 4, *values.shape[1:])
    small = (blocks[:, 0::2, 0::2] + blocks[:, 1::2, 0::2] + blocks[:, 0::2, 1::2] + blocks[:, 1::2, 1::2]) / 4
    return np.moveaxis(small, 0, 2).reshape(12, *values.shape[1:])


def cubic():
    """Plain enlarging as one layer: each pixel becomes 2x2, in the order depth_to_space wants."""
    def weight(x, a=-0.75):
        x = abs(x)
        if x < 1:
            return (a + 2) * x ** 3 - (a + 3) * x ** 2 + 1
        return a * (x ** 3 - 5 * x ** 2 + 8 * x - 4) if x < 2 else 0

    sides = np.array([[weight(at - middle) for at in range(-2, 3)] for middle in (-0.25, 0.25)])
    kernel = np.zeros((5, 5, 3, 12), np.float32)
    for down in range(2):
        for across in range(2):
            for colour in range(3):
                kernel[:, :, colour, (down * 2 + across) * 3 + colour] = np.outer(sides[down], sides[across])
    return kernel


def network(w):
    plain = cubic()

    @tf.function(input_signature=[
        tf.TensorSpec([1, TILE, TILE, 3], tf.float32, name="picture"),
        tf.TensorSpec([1, TILE, TILE, 1], tf.float32, name="strength"),
    ])
    def f(x, strength):
        y = x
        for i in range(LAYERS):
            kernel, bias = w[f"body.{2 * i}.weight"], w[f"body.{2 * i}.bias"]
            last = i == LAYERS - 1
            if last:
                kernel, bias = halved(kernel), halved(bias)
            y = tf.nn.conv2d(y, kernel.transpose(2, 3, 1, 0), 1, "SAME") + bias
            if not last:
                slope = w[f"body.{2 * i + 1}.weight"]
                # Written the way the converter knows as one PReLU step.
                y = tf.nn.relu(y) + (-slope.reshape(1, 1, -1)) * tf.nn.relu(-y)
        # From here the four pixels made from one still lie behind each other, three colours each. Each starts as a
        # copy of the pixel it came from.
        y = y + tf.tile(x, [1, 1, 1, 4])
        shift = x - (y[..., 0:3] + y[..., 3:6] + y[..., 6:9] + y[..., 9:12]) / 4
        for _ in range(2):
            shift = tf.nn.avg_pool2d(shift, 7, 1, "SAME")
        y = y + tf.tile(shift, [1, 1, 1, 4])
        enlarged = tf.nn.conv2d(x, plain, 1, "SAME")
        return tf.nn.depth_to_space(enlarged + strength * (y - enlarged), 2)

    return f


def convert(w):
    converter = tf.lite.TFLiteConverter.from_concrete_functions([network(w).get_concrete_function()])
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.target_spec.supported_types = [tf.float16]
    return converter.convert()


def original(w, picture):
    """The published network in PyTorch, then made smaller by averaging, with its shift of colours taken out."""
    import torch.nn.functional as F

    x = torch.from_numpy(picture).permute(2, 0, 1)[None]
    y = x
    for i in range(LAYERS):
        y = F.conv2d(y, torch.from_numpy(w[f"body.{2 * i}.weight"]), torch.from_numpy(w[f"body.{2 * i}.bias"]), padding=1)
        if i < LAYERS - 1:
            y = F.prelu(y, torch.from_numpy(w[f"body.{2 * i + 1}.weight"]))
    y = F.pixel_shuffle(y, 4) + F.interpolate(x, scale_factor=4, mode="nearest")
    y = F.avg_pool2d(y, 2)
    shift = x - F.avg_pool2d(y, 2)
    for _ in range(2):
        shift = F.avg_pool2d(shift, 7, 1, 3, count_include_pad=False)
    return (y + F.interpolate(shift, scale_factor=2, mode="nearest"))[0].permute(1, 2, 0).numpy()


def compare(w, model, folder):
    lite = tf.lite.Interpreter(model_content=model, num_threads=4)
    lite.allocate_tensors()
    worst = float("inf")
    for path in sorted(glob.glob(f"{folder}/*.jpg")):
        photo = tf.image.decode_jpeg(tf.io.read_file(path), channels=3).numpy()
        top, left = (photo.shape[0] - TILE) // 2, (photo.shape[1] - TILE) // 2
        part = photo[top:top + TILE, left:left + TILE].astype(np.float32) / 255
        for given in lite.get_input_details():
            full = np.ones((1, TILE, TILE, 1), np.float32)
            lite.set_tensor(given["index"], part[None] if given["shape"][3] == 3 else full)
        lite.invoke()
        ours = np.clip(lite.get_tensor(lite.get_output_details()[0]["index"])[0], 0, 1)
        theirs = np.clip(original(w, part), 0, 1)
        psnr = -10 * np.log10(np.mean((ours - theirs) ** 2) + 1e-12)
        worst = min(worst, psnr)
        print(f"{os.path.basename(path)}: {psnr:.1f} dB")
    print(f"worst: {worst:.1f} dB")


if __name__ == "__main__":
    weights = load(sys.argv[1])
    made = convert(weights)
    open(sys.argv[2], "wb").write(made)
    print(len(made), hashlib.sha256(made).hexdigest())
    if len(sys.argv) > 3:
        compare(weights, made, sys.argv[3])
