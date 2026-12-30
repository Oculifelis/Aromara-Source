package com.aromara.client;

import java.util.List;

/** Rotates hue while keeping each pixel's saturation, brightness and alpha. */
final class Recolour {
    private Recolour() {
    }

    // Whole cycles keep the hue variation seamless across tile boundaries.
    record Wave(int x, int y, double weight, double phase) {
        void add(double[] field, int width, int height) {
            // Split sin(a + b) so trig only runs once per column and row.
            double[] sin = new double[width];
            double[] cos = new double[width];
            for (int u = 0; u < width; u++) {
                double a = 2 * Math.PI * x * u / width + phase;
                sin[u] = weight * Math.sin(a);
                cos[u] = weight * Math.cos(a);
            }
            for (int v = 0; v < height; v++) {
                double b = 2 * Math.PI * y * v / height;
                double s = Math.sin(b), c = Math.cos(b);
                for (int u = 0; u < width; u++) {
                    field[v * width + u] += sin[u] * c + cos[u] * s;
                }
            }
        }
    }

    /** The mean hue is weighted by saturation, so greys do not count. */
    static void turnHue(int[] px, int width, double target, double drift, List<Wave> waves) {
        double[] field = new double[px.length];
        for (Wave wave : waves) wave.add(field, width, px.length / width);
        double peak = 0;
        for (double value : field) peak = Math.max(peak, Math.abs(value));
        double scale = peak == 0 ? 0 : drift / peak;

        double sin = 0, cos = 0;
        for (int p : px) {
            double[] c = hsv(p);
            sin += Math.sin(c[0] * 2 * Math.PI) * c[1];
            cos += Math.cos(c[0] * 2 * Math.PI) * c[1];
        }
        double turn = target - Math.atan2(sin, cos) / (2 * Math.PI);
        for (int i = 0; i < px.length; i++) {
            double[] c = hsv(px[i]);
            px[i] = px[i] & 0xFF000000 | rgb(c[0] + turn + field[i] * scale, c[1], c[2]);
        }
    }

    /** Hue, saturation and value, each 0 to 1. */
    private static double[] hsv(int rgb) {
        double r = (rgb >> 16 & 0xFF) / 255.0, g = (rgb >> 8 & 0xFF) / 255.0, b = (rgb & 0xFF) / 255.0;
        double max = Math.max(r, Math.max(g, b)), d = max - Math.min(r, Math.min(g, b));
        if (d == 0) return new double[] {0, 0, max};
        double h = r == max ? (g - b) / d : g == max ? 2 + (b - r) / d : 4 + (r - g) / d;
        h /= 6;
        return new double[] {h - Math.floor(h), d / max, max};
    }

    private static int rgb(double h, double s, double v) {
        h = (h - Math.floor(h)) * 6;
        int i = (int) h;
        double f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        return switch (i % 6) {
            case 0 -> pack(v, t, p);
            case 1 -> pack(q, v, p);
            case 2 -> pack(p, v, t);
            case 3 -> pack(p, q, v);
            case 4 -> pack(t, p, v);
            default -> pack(v, p, q);
        };
    }

    private static int pack(double r, double g, double b) {
        return (int) Math.rint(r * 255) << 16 | (int) Math.rint(g * 255) << 8 | (int) Math.rint(b * 255);
    }
}
