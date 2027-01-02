"""Makes app/src/main/assets/clearer/clearer.tflite from the published Real-ESRGAN weights.

    python convert.py <folder with the .pth file> <output file>
    python convert.py <folder with the .pth file> <output file> <folder with photos>

Needs tensorflow 2.19 and torch 2.16. The source and its licence are in docs/REUSE.md. Get the file from
https://github.com/xinntao/Real-ESRGAN/releases/download/v0.2.5.0/realesr-general-wdn-x4v3.pth

With photos it also compares the result with the original network, and prints the PSNR between the two.

clearer.tflite   In: 1x256x256x3, RGB, 0..1. Out: 1x512x512x3, the same picture with twice the width and height.

The original makes a picture four times as wide and high. Tepal wants twice, which looks best when the large picture is
made smaller by averaging each 2x2 pixels. Averaging is linear, so it is done here in the weights of the last layer:
the result is the same and nothing large is ever made. Weights are stored as 16-bit floats.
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
TILE = 256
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


def network(w):
    @tf.function(input_signature=[tf.TensorSpec([1, TILE, TILE, 3], tf.float32, name="picture")])
    def f(x):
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
                y = tf.nn.relu(y) + (-slope) * tf.nn.relu(-y)
        # Each pixel starts as a copy of the one it came from. Adding it four times before the pixels are spread out
        # is the same as enlarging the picture first.
        return tf.nn.depth_to_space(y + tf.tile(x, [1, 1, 1, 4]), 2)

    return f


def convert(w):
    converter = tf.lite.TFLiteConverter.from_concrete_functions([network(w).get_concrete_function()])
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.target_spec.supported_types = [tf.float16]
    return converter.convert()


def original(w, picture):
    """The published network in PyTorch, then made smaller by averaging."""
    import torch.nn.functional as F

    x = torch.from_numpy(picture).permute(2, 0, 1)[None]
    y = x
    for i in range(LAYERS):
        y = F.conv2d(y, torch.from_numpy(w[f"body.{2 * i}.weight"]), torch.from_numpy(w[f"body.{2 * i}.bias"]), padding=1)
        if i < LAYERS - 1:
            y = F.prelu(y, torch.from_numpy(w[f"body.{2 * i + 1}.weight"]))
    y = F.pixel_shuffle(y, 4) + F.interpolate(x, scale_factor=4, mode="nearest")
    return F.avg_pool2d(y, 2)[0].permute(1, 2, 0).numpy()


def compare(w, model, folder):
    lite = tf.lite.Interpreter(model_content=model, num_threads=4)
    lite.allocate_tensors()
    worst = float("inf")
    for path in sorted(glob.glob(f"{folder}/*.jpg")):
        photo = tf.image.decode_jpeg(tf.io.read_file(path), channels=3).numpy()
        top, left = (photo.shape[0] - TILE) // 2, (photo.shape[1] - TILE) // 2
        part = photo[top:top + TILE, left:left + TILE].astype(np.float32) / 255
        lite.set_tensor(lite.get_input_details()[0]["index"], part[None])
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
