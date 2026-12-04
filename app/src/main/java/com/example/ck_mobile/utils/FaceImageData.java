package com.example.ck_mobile.utils;

import android.graphics.Bitmap;

/** Compact, cropped JPEG evidence prepared for Firestore. */
public final class FaceImageData {
    public final String faceBase64;
    public final String sha256;
    public final int width;
    public final int height;
    public final int jpegSizeBytes;
    public final Bitmap previewBitmap;

    public FaceImageData(
            String faceBase64,
            String sha256,
            int width,
            int height,
            int jpegSizeBytes,
            Bitmap previewBitmap
    ) {
        this.faceBase64 = faceBase64;
        this.sha256 = sha256;
        this.width = width;
        this.height = height;
        this.jpegSizeBytes = jpegSizeBytes;
        this.previewBitmap = previewBitmap;
    }
}
