package com.mario.assistant.domain.model;

/** 识别区域与截图坐标之间的纯 Java 换算。 */
public final class RoiGeometry {
    private RoiGeometry() { }

    public static Bounds fromRatios(int width, int height, double left, double top,
                                    double right, double bottom) {
        if (width <= 0 || height <= 0 || !Double.isFinite(left) || !Double.isFinite(top)
                || !Double.isFinite(right) || !Double.isFinite(bottom)) {
            return new Bounds(0, 0, 0, 0);
        }
        return new Bounds(pixel(left, width), pixel(top, height),
                pixel(right, width), pixel(bottom, height));
    }

    private static int pixel(double ratio, int size) {
        return (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * size);
    }

    public static Bounds toScreen(Bounds local, Bounds roi, double scale) {
        if (local == null || roi == null || !Double.isFinite(scale) || scale <= 0) {
            throw new IllegalArgumentException("Invalid ROI coordinate mapping");
        }
        return new Bounds(map(local.left, roi.left, scale), map(local.top, roi.top, scale),
                map(local.right, roi.left, scale), map(local.bottom, roi.top, scale));
    }

    private static int map(int coordinate, int offset, double scale) {
        long result = offset + Math.round(coordinate / scale);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, result));
    }
}
