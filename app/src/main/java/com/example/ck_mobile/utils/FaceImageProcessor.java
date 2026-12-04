package com.example.ck_mobile.utils;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.exifinterface.media.ExifInterface;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Detects the largest face, crops it safely and creates a bounded JPEG/Base64
 * payload. Face detection is only localization; it is not face recognition
 * or liveness verification.
 */
public final class FaceImageProcessor implements AutoCloseable {

    private static final int MAX_BASE64_CHARS = 400 * 1024;
    private static final int[] OUTPUT_SIZES = {200, 160, 128, 96};
    private static final int[] JPEG_QUALITIES = {75, 65, 55, 45, 35};
    private static final float CROP_PADDING_RATIO = 0.12f;

    private final FaceDetector detector;

    public interface Callback {
        void onSuccess(@NonNull FaceImageData data);
        void onError(@NonNull Exception error);
    }

    public FaceImageProcessor() {
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .build();
        detector = FaceDetection.getClient(options);
    }

    public void process(
            @NonNull File imageFile,
            @NonNull Executor workerExecutor,
            @NonNull Executor callbackExecutor,
            @NonNull Callback callback
    ) {
        workerExecutor.execute(() -> {
            Bitmap upright = null;
            try {
                upright = decodeUpright(imageFile);
                if (upright == null) {
                    throw new IOException("Không đọc được ảnh selfie.");
                }
                final Bitmap inputBitmap = upright;
                InputImage inputImage = InputImage.fromBitmap(inputBitmap, 0);

                detector.process(inputImage)
                        .addOnSuccessListener(workerExecutor, faces -> {
                            FaceImageData result = null;
                            Exception failure = null;
                            try {
                                if (faces == null || faces.isEmpty()) {
                                    throw new IllegalStateException(
                                            "Không phát hiện được khuôn mặt. Hãy căn mặt vào giữa khung và chụp lại."
                                    );
                                }

                                Face largestFace = findLargestFace(faces);
                                Rect cropBounds = expandAndClamp(
                                        largestFace.getBoundingBox(),
                                        inputBitmap.getWidth(),
                                        inputBitmap.getHeight(),
                                        CROP_PADDING_RATIO
                                );

                                if (cropBounds.width() <= 0 || cropBounds.height() <= 0) {
                                    throw new IllegalStateException("Vùng cắt khuôn mặt không hợp lệ.");
                                }

                                Bitmap cropped = Bitmap.createBitmap(
                                        inputBitmap,
                                        cropBounds.left,
                                        cropBounds.top,
                                        cropBounds.width(),
                                        cropBounds.height()
                                );
                                try {
                                    result = compressForFirestore(cropped);
                                } finally {
                                    if (!cropped.isRecycled()) cropped.recycle();
                                }
                            } catch (Exception error) {
                                failure = error;
                            } finally {
                                if (!inputBitmap.isRecycled()) inputBitmap.recycle();
                            }

                            final FaceImageData finalResult = result;
                            final Exception finalFailure = failure;
                            callbackExecutor.execute(() -> {
                                if (finalFailure != null) callback.onError(finalFailure);
                                else callback.onSuccess(finalResult);
                            });
                        })
                        .addOnFailureListener(workerExecutor, error -> {
                            if (!inputBitmap.isRecycled()) inputBitmap.recycle();
                            callbackExecutor.execute(() -> callback.onError(error));
                        });
            } catch (Exception error) {
                if (upright != null && !upright.isRecycled()) upright.recycle();
                callbackExecutor.execute(() -> callback.onError(error));
            }
        });
    }

    private Bitmap decodeUpright(File file) throws IOException {
        Bitmap source = BitmapFactory.decodeFile(file.getAbsolutePath());
        if (source == null) throw new IOException("File selfie không phải ảnh hợp lệ.");

        int rotationDegrees = 0;
        try {
            ExifInterface exif = new ExifInterface(file.getAbsolutePath());
            rotationDegrees = exif.getRotationDegrees();
        } catch (IOException ignored) {
            // CameraX normally writes EXIF. If it is absent, use the JPEG's
            // stored orientation rather than failing the entire capture.
        }

        if (rotationDegrees == 0) return source;

        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.setRotate(rotationDegrees);

        Bitmap upright = Bitmap.createBitmap(
                source, 0, 0, source.getWidth(), source.getHeight(), matrix, true
        );
        if (upright != source && !source.isRecycled()) source.recycle();
        return upright;
    }

    private Face findLargestFace(List<Face> faces) {
        Face largest = null;
        long largestArea = -1L;
        for (Face face : faces) {
            Rect bounds = face.getBoundingBox();
            long area = Math.max(0L, (long) bounds.width()) *
                    Math.max(0L, (long) bounds.height());
            if (area > largestArea) {
                largestArea = area;
                largest = face;
            }
        }
        if (largest == null || largestArea <= 0L) {
            throw new IllegalStateException("Không tìm thấy vùng khuôn mặt hợp lệ.");
        }
        return largest;
    }

    private Rect expandAndClamp(
            Rect bounds,
            int imageWidth,
            int imageHeight,
            float paddingRatio
    ) {
        int padX = Math.round(bounds.width() * paddingRatio);
        int padY = Math.round(bounds.height() * paddingRatio);

        int left = Math.max(0, Math.min(imageWidth, bounds.left - padX));
        int top = Math.max(0, Math.min(imageHeight, bounds.top - padY));
        int right = Math.max(0, Math.min(imageWidth, bounds.right + padX));
        int bottom = Math.max(0, Math.min(imageHeight, bounds.bottom + padY));

        return new Rect(left, top, right, bottom);
    }

    private FaceImageData compressForFirestore(Bitmap cropped) throws IOException {
        for (int outputSize : OUTPUT_SIZES) {
            Bitmap resized = resizeFitCenter(cropped, outputSize);
            try {
                for (int quality : JPEG_QUALITIES) {
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    if (!resized.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                        continue;
                    }

                    byte[] jpegBytes = output.toByteArray();
                    String base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP);

                    if (base64.length() <= MAX_BASE64_CHARS) {
                        Bitmap preview = BitmapFactory.decodeByteArray(
                                jpegBytes, 0, jpegBytes.length
                        );
                        if (preview == null) {
                            throw new IOException("Không giải mã được ảnh JPEG sau khi nén.");
                        }

                        return new FaceImageData(
                                base64,
                                sha256(jpegBytes),
                                preview.getWidth(),
                                preview.getHeight(),
                                jpegBytes.length,
                                preview
                        );
                    }
                }
            } finally {
                if (!resized.isRecycled()) resized.recycle();
            }
        }

        throw new IOException(
                "Không thể giảm ảnh xuống ngưỡng Firestore 400 KiB Base64. Vui lòng chụp lại."
        );
    }

    private Bitmap resizeFitCenter(Bitmap source, int size) {
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        canvas.drawColor(Color.WHITE);

        float scale = Math.min(
                (float) size / source.getWidth(),
                (float) size / source.getHeight()
        );
        float targetWidth = source.getWidth() * scale;
        float targetHeight = source.getHeight() * scale;
        float left = (size - targetWidth) / 2f;
        float top = (size - targetHeight) / 2f;

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(
                source,
                null,
                new RectF(left, top, left + targetWidth, top + targetHeight),
                paint
        );
        return output;
    }

    private String sha256(byte[] bytes) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) hex.append(String.format("%02x", value & 0xff));
            return hex.toString();
        } catch (Exception error) {
            throw new IOException("Không tạo được checksum ảnh.", error);
        }
    }

    @Override
    public void close() {
        detector.close();
    }
}
