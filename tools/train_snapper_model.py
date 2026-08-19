"""Train the Snapper 40-class object model and export assets/snapper_objects.tflite.

Dataset layout:
  dataset/<class-name>/*.jpg
Use the exact class names from snapper_labels.txt.
This script performs transfer learning from MobileNetV3Small and exports a
float32 TFLite model with 40 outputs. For a production APK, quantize it after
validation and copy the exported file to app/src/main/assets/snapper_objects.tflite.
"""
from pathlib import Path
import tensorflow as tf

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "dataset"
LABELS = ROOT / "app/src/main/assets/snapper_labels.txt"
OUT = ROOT / "app/src/main/assets/snapper_objects.tflite"
IMG = (224, 224)
BATCH = 32
EPOCHS = 8

labels = [x.strip() for x in LABELS.read_text().splitlines() if x.strip()]
if len(labels) != 40:
    raise SystemExit("Expected exactly 40 Snapper labels.")
if not DATA.exists():
    raise SystemExit("Create tools/../dataset/<class>/*.jpg before training.")

train = tf.keras.utils.image_dataset_from_directory(DATA, labels="inferred", class_names=labels,
    image_size=IMG, batch_size=BATCH, validation_split=.2, subset="training", seed=42)
val = tf.keras.utils.image_dataset_from_directory(DATA, labels="inferred", class_names=labels,
    image_size=IMG, batch_size=BATCH, validation_split=.2, subset="validation", seed=42)

base = tf.keras.applications.MobileNetV3Small(input_shape=(*IMG,3), include_top=False, weights="imagenet")
base.trainable = False
inputs = tf.keras.Input(shape=(*IMG,3))
x = tf.keras.applications.mobilenet_v3.preprocess_input(inputs)
x = base(x, training=False)
x = tf.keras.layers.GlobalAveragePooling2D()(x)
x = tf.keras.layers.Dropout(.2)(x)
outputs = tf.keras.layers.Dense(40, activation="softmax")(x)
model = tf.keras.Model(inputs, outputs)
model.compile(optimizer="adam", loss="sparse_categorical_crossentropy", metrics=["accuracy"])
model.fit(train, validation_data=val, epochs=EPOCHS)

converter = tf.lite.TFLiteConverter.from_keras_model(model)
tflite = converter.convert()
OUT.write_bytes(tflite)
print(f"Exported {OUT}")
