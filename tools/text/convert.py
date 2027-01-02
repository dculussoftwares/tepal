"""Makes the text models and their letter lists in textmodel/src/main/assets/text from PaddleOCR's published ONNX files.

    python convert.py <folder for the downloaded files> <output folder>

Needs Python 3.11 with tensorflow 2.19, onnx 1.17 and pyyaml. Files that are not in the first folder yet are downloaded
from Hugging Face at the commits below. The sources and their licences are in docs/REUSE.md.

text_finder.tflite   In: 1xSIZExSIZEx3, BGR, (value / 255 - mean) / deviation. Out: 1xSIZExSIZEx1, how surely each pixel
                     belongs to the middle of a line of text.
read_*.tflite        In: 1x48xWIDTHx3, BGR, value / 127.5 - 1, where WIDTH may be changed. Out: 1xSTEPSxLETTERS, how
                     surely each step shows each letter. Letter 0 means none, the last one is a space.
read_*.letters       The letters between those two, one on each line.
"""
import hashlib
import os
import sys
import urllib.request

import numpy as np
import onnx
import tensorflow as tf
import yaml
from onnx import numpy_helper as nh

SIZE = 960

# Name here, repository of huggingface.co/PaddlePaddle, commit, SHA-256 of inference.onnx and of inference.yml.
SOURCES = {
    "text_finder": (
        "PP-OCRv6_tiny_det_onnx", "2ba1506c0380b8f0b03dd142459aac66d4421f6c",
        "193bab7a04fca699a6c82e6abb5b81bdb28177f0abd4062552b04908dafb19f8",
        "3ac018be6f97499a08faa3bbdeb33640968d9307f6736d152902747a9f259593",
    ),
    "read_latin": (
        "latin_PP-OCRv5_mobile_rec_onnx", "89d3a50e2c27e2e7cceeab0e944c25c807d5db4f",
        "7888113072263cb471b93f66dd5e2ad70548dc526fa1ace760d0d973dd121498",
        "0bbe984570f597af3638e50bdf2e8276f3ab26a61966096538b3b0d1849f5c84",
    ),
    "read_devanagari": (
        "devanagari_PP-OCRv5_mobile_rec_onnx", "251aec19e36739540d35e2cc943f6aa7503b98e5",
        "cb789212ce96c69d3e74728ae4309d179281d68cb3945d0616b67cafab41c986",
        "9bd172dd26440c8ce94d1cde5d5baea6aefdc7cf3c5c8492e0beedef656d4e54",
    ),
    "read_tamil": (
        "ta_PP-OCRv5_mobile_rec_onnx", "0db89798af0d5218fad9ea7ace0557526e9077f1",
        "c6d2b682d2a0ea4cb1fccdba295976f93fd439964d16cdc666cadef531accbee",
        "88a28f5a1bb30cabe38a0985cb5e6619fa4f0c7c78e57a08274674228c5219a6",
    ),
    "read_telugu": (
        "te_PP-OCRv5_mobile_rec_onnx", "f1197c83430241c58c64b0952b3a80366d04eeba",
        "8238bfc46d4cffe720ed6706e3842802467343497428693ff2bfb4e6b3caa36b",
        "acebbe53f1831bf28ddfed75aedf58225d7aa5d09100c1d5a9140a2a53b137ce",
    ),
}


def load(folder, name):
    repository, commit, *sums = SOURCES[name]
    files = []
    for file, expected in zip(("inference.onnx", "inference.yml"), sums):
        path = f"{folder}/{repository}/{file}"
        if not os.path.exists(path):
            os.makedirs(os.path.dirname(path), exist_ok=True)
            urllib.request.urlretrieve(f"https://huggingface.co/PaddlePaddle/{repository}/resolve/{commit}/{file}", path)
        data = open(path, "rb").read()
        assert hashlib.sha256(data).hexdigest() == expected, f"{path} is not the expected file"
        files.append(data)
    return onnx.load_model_from_string(files[0]), yaml.safe_load(files[1])


class Picture:
    """A tensor with four sides that TensorFlow keeps as rows, columns, channels; ONNX means channels, rows, columns."""

    def __init__(self, tensor):
        self.tensor = tensor


def plain(value):
    return tf.transpose(value.tensor, [0, 3, 1, 2]) if isinstance(value, Picture) else value


def together(a, b, operation):
    """[operation] on two values, in TensorFlow's order if either is a picture."""
    if not isinstance(a, Picture) and not isinstance(b, Picture):
        return operation(a, b)

    def turned(value):
        if isinstance(value, Picture):
            return value.tensor
        if len(value.shape) == 0:
            return value
        shape = [1] * (4 - len(value.shape)) + list(value.shape)
        if isinstance(value, np.ndarray):
            return value.reshape(shape).transpose(0, 2, 3, 1)
        assert len(value.shape) == 4
        return tf.transpose(value, [0, 2, 3, 1])

    return Picture(operation(turned(a), turned(b)))


def known(*values):
    return all(isinstance(v, (np.ndarray, np.generic)) for v in values)


def convolution(x, w, bias, a):
    pads, strides, groups = a.get("pads", [0] * 4), a.get("strides", [1, 1]), a.get("group", 1)
    dilations = a.get("dilations", [1, 1])
    kernel = [(k - 1) * d + 1 for k, d in zip(w.shape[2:], dilations)]
    same = a.get("auto_pad") == b"SAME_UPPER" and strides == [1, 1]
    same = same or strides == [1, 1] and pads == [k // 2 for k in kernel] * 2 and all(k % 2 for k in kernel)
    if any(pads) and not same:
        x = tf.pad(x, [[0, 0], [pads[0], pads[2]], [pads[1], pads[3]], [0, 0]])
    padding = "SAME" if same else "VALID"
    if groups == 1:
        y = tf.nn.conv2d(x, w.transpose(2, 3, 1, 0), strides, padding, dilations=dilations)
    else:
        assert w.shape[1] == 1 and groups == w.shape[0]
        if strides[0] == strides[1]:
            y = tf.nn.depthwise_conv2d(x, w.transpose(2, 3, 0, 1), [1, *strides, 1], padding, dilations=dilations)
        else:
            # TensorFlow's own operation wants equal steps, so take every row and then leave some out.
            assert padding == "VALID" and dilations == [1, 1]
            y = tf.nn.depthwise_conv2d(x, w.transpose(2, 3, 0, 1), [1, 1, 1, 1], padding)
            y = y[:, :: strides[0], :: strides[1], :]
    return y if bias is None else y + bias


def smooth_steps(nodes):
    """GELU is written as five nodes, x * (1 + erf(x / sqrt 2)) / 2. Gives {last output: x} and the outputs to skip."""
    uses = {k: n for n in nodes for k in n.input}
    made = {n.output[0]: n for n in nodes}
    whole, skip = {}, set()
    for n in nodes:
        if n.op_type == "Erf":
            add = uses[n.output[0]]
            times = uses[add.output[0]]
            half = uses[times.output[0]]
            divide = made[n.input[0]]
            assert [q.op_type for q in (divide, add, times, half)] == ["Div", "Add", "Mul", "Mul"]
            whole[half.output[0]] = divide.input[0]
            skip |= {q.output[0] for q in (divide, n, add, times)}
    return whole, skip


def unfold(model):
    """The ONNX graph as a TensorFlow function."""
    graph = model.graph
    start = {i.name: nh.to_array(i) for i in graph.initializer}
    name = [i.name for i in graph.input if i.name not in start][0]

    whole, skip = smooth_steps(graph.node)

    def run(image):
        v = dict(start)
        v[name] = Picture(image)
        for n in graph.node:
            a = {q.name: onnx.helper.get_attribute_value(q) for q in n.attribute}
            if n.output[0] in skip:
                continue
            if n.output[0] in whole:
                x = v[whole[n.output[0]]]
                smooth = lambda p: tf.nn.gelu(p, approximate=False)
                v[n.output[0]] = Picture(smooth(x.tensor)) if isinstance(x, Picture) else smooth(x)
                continue
            i = [v[k] if k else None for k in n.input]
            x, t = i[0] if i else None, n.op_type
            simple = {"Relu": tf.nn.relu, "Sigmoid": tf.sigmoid, "Sqrt": tf.sqrt}
            two = {
                "Add": lambda p, q: p + q, "Sub": lambda p, q: p - q, "Mul": lambda p, q: p * q,
                "Div": lambda p, q: p / q, "Pow": lambda p, q: p * p if np.all(q == 2) else tf.pow(p, q),
            }
            if t == "Constant":
                y = nh.to_array(a["value"])
            elif t == "Identity":
                y = x
            elif t in simple:
                y = Picture(simple[t](x.tensor)) if isinstance(x, Picture) else simple[t](x)
            elif t in two:
                y = together(x, i[1], two[t])
            elif t == "HardSigmoid":
                def hard(p): return tf.nn.relu6((p * a.get("alpha", 0.2) + a.get("beta", 0.5)) * 6.0) / 6.0
                y = Picture(hard(x.tensor)) if isinstance(x, Picture) else hard(x)
            elif t == "Conv":
                y = Picture(convolution(x.tensor if isinstance(x, Picture) else tf.transpose(x, [0, 2, 3, 1]), i[1], i[2] if len(i) > 2 else None, a))
            elif t == "ConvTranspose":
                w, s = i[1], a["strides"]
                assert w.shape[2:] == tuple(s) and not any(a.get("pads", [0]))
                shape = [1, x.tensor.shape[1] * s[0], x.tensor.shape[2] * s[1], w.shape[1]]
                y = tf.nn.conv2d_transpose(x.tensor, w.transpose(2, 3, 1, 0), shape, s, "VALID")
                y = Picture(y + i[2] if len(i) > 2 else y)
            elif t == "BatchNormalization":
                scale, offset, mean, variance = i[1:5]
                r = scale / np.sqrt(variance + a.get("epsilon", 1e-5))
                r, add = r.astype(np.float32), (offset - mean * r).astype(np.float32)
                if isinstance(x, Picture):
                    y = Picture(x.tensor * r + add)
                else:
                    side = [1, -1] + [1] * (len(x.shape) - 2)
                    y = x * r.reshape(side) + add.reshape(side)
            elif t in ("MaxPool", "AveragePool"):
                p = a.get("pads", [0] * 4)
                q = x.tensor
                if any(p):
                    assert t == "MaxPool"
                    q = tf.pad(q, [[0, 0], [p[0], p[2]], [p[1], p[3]], [0, 0]], constant_values=-1e9)
                pool = tf.nn.max_pool2d if t == "MaxPool" else tf.nn.avg_pool2d
                padding = "SAME" if a.get("auto_pad") == b"SAME_UPPER" else "VALID"
                y = Picture(pool(q, a["kernel_shape"], a.get("strides", [1, 1]), padding))
            elif t == "GlobalAveragePool":
                y = Picture(tf.reduce_mean(x.tensor, [1, 2], keepdims=True))
            elif t == "ReduceMean":
                axes = [int(k) for k in (a["axes"] if "axes" in a else i[1])]
                keep = bool(a.get("keepdims", 1))
                if isinstance(x, Picture) and keep:
                    y = Picture(tf.reduce_mean(x.tensor, [(0, 3, 1, 2)[k] for k in axes], keepdims=True))
                else:
                    y = tf.reduce_mean(plain(x), axes, keepdims=keep)
            elif t == "Resize":
                scales = i[2] if len(i) > 2 and i[2] is not None and len(i[2]) else None
                side = [int(round(x.tensor.shape[k] * scales[k + 1])) for k in (1, 2)] if scales is not None else list(i[3][2:])
                assert a.get("mode", b"nearest") == b"nearest"
                y = Picture(tf.raw_ops.ResizeNearestNeighbor(images=x.tensor, size=[int(s) for s in side]))
            elif t == "Concat":
                if any(isinstance(k, Picture) for k in i):
                    parts = [k.tensor if isinstance(k, Picture) else tf.transpose(k, [0, 2, 3, 1]) for k in i]
                    y = Picture(tf.concat(parts, (0, 3, 1, 2)[a["axis"]]))
                else:
                    y = np.concatenate(i, a["axis"])
            elif t == "Shape":
                # At most one side, the width, is not known yet. In a shape for Reshape, -1 stands for just that.
                y = np.array([-1 if side is None else side for side in plain(x).shape])
            elif t == "Slice":
                begin, end = [list(map(int, a[k] if k in a else i[j])) for k, j in (("starts", 1), ("ends", 2))]
                axes = list(a["axes"]) if "axes" in a else [int(k) for k in i[3]] if len(i) > 3 else range(len(begin))
                x = plain(x)
                cut = [slice(None)] * len(x.shape)
                for b, e, k in zip(begin, end, axes):
                    cut[k] = slice(b, None if e > 2 ** 30 else e)
                y = x[tuple(cut)]
            elif t in ("Squeeze", "Unsqueeze"):
                axes = [int(k) for k in (a["axes"] if "axes" in a else i[1])]
                x = plain(x)
                if t == "Squeeze":
                    y = np.squeeze(x, tuple(axes)) if known(x) else tf.squeeze(x, axes)
                else:
                    y = x
                    for k in sorted(axes):
                        y = np.expand_dims(y, k) if known(y) else tf.expand_dims(y, k)
            elif t == "Reshape":
                x = plain(x)
                shape = [x.shape[k] if s == 0 else int(s) for k, s in enumerate(i[1])]
                y = x.reshape(shape) if known(x) else tf.reshape(x, shape)
            elif t == "Transpose":
                y = tf.transpose(plain(x), a["perm"])
            elif t == "MatMul":
                y = tf.matmul(plain(x), plain(i[1]))
            elif t == "Softmax":
                y = tf.nn.softmax(plain(x), a.get("axis", -1))
            else:
                raise ValueError(t)
            v[n.output[0]] = y
        out = v[graph.output[0].name]
        return out.tensor if isinstance(out, Picture) else out

    return run


def convert(model, shape, small):
    call = tf.function(unfold(model), input_signature=[tf.TensorSpec(shape, tf.float32, name="image")])
    converter = tf.lite.TFLiteConverter.from_concrete_functions([call.get_concrete_function()])
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    if not small:
        converter.target_spec.supported_types = [tf.float16]
    return converter.convert()


if __name__ == "__main__":
    source, out = sys.argv[1:3]
    for name in SOURCES:
        model, about = load(source, name)
        finder = name == "text_finder"
        # The readers keep their weights in 8 bits. The finder is small enough for 16.
        made = convert(model, [1, SIZE, SIZE, 3] if finder else [1, 48, None, 3], small=not finder)
        open(f"{out}/{name}.tflite", "wb").write(made)
        if not finder:
            letters = [str(c) for c in about["PostProcess"]["character_dict"]]
            assert all(len(c) >= 1 and "\n" not in c for c in letters)
            open(f"{out}/{name}.letters", "w", encoding="utf-8").write("\n".join(letters) + "\n")
        print(name, len(made))
