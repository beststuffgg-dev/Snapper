# Snapper object dataset

Create `dataset/<class-name>/` folders using the exact 40 labels in
`app/src/main/assets/snapper_labels.txt` and add varied, correctly labelled
photos. Avoid copyrighted/identifying material where appropriate.

For a useful first model, aim for at least 300–1000 varied images per class,
including different lighting, angles, distances and backgrounds. Run
`python tools/train_snapper_model.py`, evaluate the validation accuracy and
confusion matrix, then copy the exported `snapper_objects.tflite` into
`app/src/main/assets/` before building the APK.
