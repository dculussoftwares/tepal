"""Makes the two face models in facemodel/src/main/assets/faces from their published ONNX files.

    python convert.py <folder with the two ONNX files> <output folder>

Needs tensorflow 2.19 and onnx 1.17. The sources and their licences are in docs/REUSE.md.

face_finder.tflite   YuNet 2023mar. In: 1x640x640x3, BGR, 0..255. Out: 1x8400x16, one row per anchor, for strides
                     8, 16 and 32 in turn: class score, object score, box (4), five points (10).
face_print.tflite    AuraFace v1 recognition model, weights stored in 8 bits. In: 1x112x112x3 aligned face, RGB,
                     (value - 127.5) / 127.5. Out: 1x512, not normalised.
"""
import hashlib
import sys

import numpy as np
import onnx
import tensorflow as tf
from onnx import numpy_helper as nh, version_converter

SOURCES = {
    "yunet_2023mar.onnx": "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4",
    "auraface_r100.onnx": "a7933ea5330113b01c9b60351d8f4c33003f145d8470ac5f0e52ee2effe25c60",
}


def load(folder, name):
    data = open(f"{folder}/{name}", "rb").read()
    assert hashlib.sha256(data).hexdigest() == SOURCES[name], f"{name} is not the expected file"
    return onnx.load_model_from_string(data)


def finder(model):
    g = model.graph
    W = {i.name: nh.to_array(i) for i in g.initializer}

    @tf.function(input_signature=[tf.TensorSpec([1,640,640,3],tf.float32,name='image')])
    def f(x):
        v={g.input[0].name:x}; nhwc=set(v)
        for n in g.node:
            a={q.name:onnx.helper.get_attribute_value(q) for q in n.attribute}; i=n.input; x=v.get(i[0]); t=n.op_type
            if t=='Constant': W[n.output[0]]=nh.to_array(a['value']); continue
            if t=='Conv':
                w=W[i[1]]; p=a.get('pads',[0]*4); st=a.get('strides',[1,1]); gr=a.get('group',1)
                if any(p): x=tf.pad(x,[[0,0],[p[0],p[2]],[p[1],p[3]],[0,0]]) if st!=[1,1] else x
                pad='SAME' if any(p) and st==[1,1] else 'VALID'
                if gr==1: y=tf.nn.conv2d(x,w.transpose(2,3,1,0),st,pad)
                else:
                    assert w.shape[1]==1 and gr==w.shape[0]; y=tf.nn.depthwise_conv2d(x,w.transpose(2,3,0,1),[1]+st+[1],pad)
                if len(i)>2: y=y+W[i[2]]
            elif t=='Relu': y=tf.nn.relu(x)
            elif t=='Sigmoid': y=tf.sigmoid(x)
            elif t=='MaxPool': y=tf.nn.max_pool2d(x,a['kernel_shape'],a['strides'],'VALID')
            elif t=='Add': y=x+v[i[1]]
            elif t=='Resize': y=tf.repeat(tf.repeat(x,2,1),2,2) if False else tf.raw_ops.ResizeNearestNeighbor(images=x,size=[x.shape[1]*2,x.shape[2]*2])
            elif t=='Transpose': assert list(a['perm'])==[0,2,3,1]; y=x
            elif t=='Reshape': y=tf.reshape(x,[1,-1,x.shape[-1]])
            else: raise Exception(t)
            v[n.output[0]]=y
        rows = [tf.concat([v[f"{k}_{s}"] for k in ("cls", "obj", "bbox", "kps")], 2) for s in (8, 16, 32)]
        return tf.concat(rows, 1)

    return tf.lite.TFLiteConverter.from_concrete_functions([f.get_concrete_function()])


def printer(model):
    g = version_converter.convert_version(model, 17).graph
    W = {i.name: nh.to_array(i) for i in g.initializer}

    @tf.function(input_signature=[tf.TensorSpec([1,112,112,3],tf.float32,name='face')])
    def f(x):
        v={g.input[0].name:x}
        for n in g.node:
            a={q.name:onnx.helper.get_attribute_value(q) for q in n.attribute}; i=n.input; x=v.get(i[0])
            if n.op_type=='Conv':
                assert a.get('group',1)==1; p=a.get('pads',[0]*4)
                if any(p): x=tf.pad(x,[[0,0],[p[0],p[2]],[p[1],p[3]],[0,0]]) if a.get('strides',[1,1])!=[1,1] else x
                same=any(p) and a.get('strides',[1,1])==[1,1]
                y=tf.nn.conv2d(x,W[i[1]].transpose(2,3,1,0),a.get('strides',[1,1]),'SAME' if same else 'VALID')
                if len(i)>2 and i[2]: y=y+W[i[2]]
            elif n.op_type=='BatchNormalization':
                s,b,mu,va=[W[k] for k in i[1:5]]; r=s/np.sqrt(va+a.get('epsilon',1e-5)); y=x*r.astype(np.float32)+(b-mu*r).astype(np.float32)
            elif n.op_type=='PRelu':
                al=W[i[1]].reshape(-1); y=tf.nn.relu(x)-al*tf.nn.relu(-x)
            elif n.op_type=='Add': y=x+v[i[1]]
            elif n.op_type=='Flatten': y=tf.reshape(tf.transpose(x,[0,3,1,2]),[1,-1])
            elif n.op_type=='Gemm':
                w=W[i[1]]; w=w if a.get('transB') else w.T; y=tf.matmul(x,w.T)+W[i[2]]
            v[n.output[0]]=y
        return tf.identity(v[g.output[0].name],'embedding')

    converter = tf.lite.TFLiteConverter.from_concrete_functions([f.get_concrete_function()])
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    return converter


if __name__ == "__main__":
    source, out = sys.argv[1:3]
    open(f"{out}/face_finder.tflite", "wb").write(finder(load(source, "yunet_2023mar.onnx")).convert())
    open(f"{out}/face_print.tflite", "wb").write(printer(load(source, "auraface_r100.onnx")).convert())
