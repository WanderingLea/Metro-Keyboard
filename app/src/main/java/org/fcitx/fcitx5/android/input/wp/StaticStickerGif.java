// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.input.wp;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/** Encodes one frame for QQ. No native dependency and no animation loop extension. */
final class StaticStickerGif {
    private static final int MAX_PIXELS = 4_194_304; // 2048 x 2048
    private static final int PALETTE_SIZE = 255;     // indices 1..255; index 0 reserved for transparency

    private final OutputStream out;
    private final byte[] block = new byte[255];
    private int length, bits, pending;

    private StaticStickerGif(OutputStream out) { this.out = out; }

    static void encode(OutputStream out, int width, int height, int[] argb) throws IOException {
        if (width < 1 || height < 1 || width > 65535 || height > 65535 ||
                width * (long) height != argb.length || argb.length > MAX_PIXELS) {
            throw new IllegalArgumentException("Invalid sticker dimensions");
        }
        StaticStickerGif gif = new StaticStickerGif(out);
        out.write(new byte[]{'G','I','F','8','9','a'});
        gif.word(width);
        gif.word(height);
        out.write(new byte[]{(byte)0xf7,0,0});
        byte[] pixels = new byte[argb.length];
        int[] palette = new int[256];
        boolean transparent = index(argb, pixels, palette, width, height);
        for (int rgb : palette) {
            out.write(rgb >>> 16);
            out.write(rgb >>> 8);
            out.write(rgb);
        }
        if (transparent) out.write(new byte[]{0x21,(byte)0xf9,4,1,0,0,0,0});
        out.write(0x2c);
        gif.word(0);
        gif.word(0);
        gif.word(width);
        gif.word(height);
        out.write(0);
        gif.compress(pixels);
        out.write(0x3b);
    }

    // Preserve small palettes (<= 255 exact opaque colors) without any dithering.
    private static boolean index(int[] argb, byte[] pixels, int[] palette, int width, int height) {
        HashMap<Integer,Integer> colors = new HashMap<>();
        boolean transparent = false;
        for (int i = 0; i < argb.length; i++) {
            int rgb = argb[i];
            if (rgb >= 0) { transparent = true; continue; } // alpha < 128 -> index 0
            rgb &= 0xffffff;
            Integer key = colors.get(rgb);
            if (key == null) {
                if (colors.size() == PALETTE_SIZE) return quantize(argb, pixels, palette, width, height);
                key = colors.size() + 1;
                colors.put(rgb, key);
                palette[key] = rgb;
            }
            pixels[i] = key.byteValue();
        }
        return transparent;
    }

    private static final class Box {
        int lo, hi;
        long weight;
        int minR, maxR, minG, maxG, minB, maxB;
    }

    private static Box makeBox(int[] ids, int lo, int hi, int[] repR, int[] repG, int[] repB, int[] cnt) {
        Box b = new Box();
        b.lo = lo; b.hi = hi;
        b.minR = b.minG = b.minB = 255;
        b.maxR = b.maxG = b.maxB = 0;
        long w = 0;
        for (int i = lo; i < hi; i++) {
            int id = ids[i];
            int r = repR[id], g = repG[id], bb = repB[id];
            if (r < b.minR) b.minR = r;
            if (r > b.maxR) b.maxR = r;
            if (g < b.minG) b.minG = g;
            if (g > b.maxG) b.maxG = g;
            if (bb < b.minB) b.minB = bb;
            if (bb > b.maxB) b.maxB = bb;
            w += cnt[id];
        }
        b.weight = w;
        return b;
    }

    private static void sortByKey(int[] arr, int lo, int hi, int[] key) {
        if (lo >= hi - 1) return;
        if (hi - lo <= 16) {
            for (int i = lo + 1; i < hi; i++) {
                int v = arr[i];
                int kv = key[v];
                int j = i - 1;
                while (j >= lo && key[arr[j]] > kv) { arr[j + 1] = arr[j]; j--; }
                arr[j + 1] = v;
            }
            return;
        }
        int i = lo, j = hi - 1;
        int pivot = key[arr[(lo + hi) >>> 1]];
        while (i <= j) {
            while (key[arr[i]] < pivot) i++;
            while (key[arr[j]] > pivot) j--;
            if (i <= j) { int tmp = arr[i]; arr[i] = arr[j]; arr[j] = tmp; i++; j--; }
        }
        sortByKey(arr, lo, j + 1, key);
        sortByKey(arr, i, hi, key);
    }

    private static int clamp255(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }
    private static float clampErr(int e) {
        return e < -40 ? -40f : (e > 40 ? 40f : (float) e);
    }

    private static int nearest(int[] pr, int[] pg, int[] pb, int count, int r, int g, int b) {
        int best = 1, bestD = Integer.MAX_VALUE;
        for (int i = 1; i <= count; i++) {
            int dr = r - pr[i], dg = g - pg[i], db = b - pb[i];
            int d = 2 * dr * dr + 4 * dg * dg + db * db;
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    // Adaptive median-cut palette fitted to the image's own colors (5-bit histogram, exact centroid
    // palette colors) + Floyd-Steinberg error diffusion. Never forces low-saturation colors to grey.
    private static boolean quantize(int[] argb, byte[] pixels, int[] palette, int width, int height) {
        int[] cnt = new int[32768];
        int[] rSum = new int[32768];
        int[] gSum = new int[32768];
        int[] bSum = new int[32768];
        boolean transparent = false;
        for (int i = 0; i < argb.length; i++) {
            int c = argb[i];
            if (c >= 0) { transparent = true; continue; }
            int r = (c >>> 16) & 255, g = (c >>> 8) & 255, b = c & 255;
            int bin = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
            cnt[bin]++;
            rSum[bin] += r;
            gSum[bin] += g;
            bSum[bin] += b;
        }

        int m = 0;
        for (int id = 0; id < 32768; id++) if (cnt[id] > 0) m++;
        if (m == 0) {
            Arrays.fill(pixels, (byte) 0);
            return true;
        }
        int[] ids = new int[m];
        int[] repR = new int[32768], repG = new int[32768], repB = new int[32768];
        int p = 0;
        for (int id = 0; id < 32768; id++) {
            if (cnt[id] == 0) continue;
            ids[p++] = id;
            repR[id] = (int) (rSum[id] / cnt[id]);
            repG[id] = (int) (gSum[id] / cnt[id]);
            repB[id] = (int) (bSum[id] / cnt[id]);
        }

        List<Box> boxes = new ArrayList<>();
        boxes.add(makeBox(ids, 0, m, repR, repG, repB, cnt));
        while (boxes.size() < PALETTE_SIZE) {
            int bestIdx = -1;
            double bestScore = -1.0;
            for (int i = 0; i < boxes.size(); i++) {
                Box b = boxes.get(i);
                if (b.hi - b.lo <= 1) continue;
                int rr = b.maxR - b.minR, gr = b.maxG - b.minG, br = b.maxB - b.minB;
                int maxRange = Math.max(rr, Math.max(gr, br));
                if (maxRange <= 0) continue;
                double score = maxRange * Math.sqrt((double) b.weight);
                if (score > bestScore) { bestScore = score; bestIdx = i; }
            }
            if (bestIdx < 0) break;
            Box target = boxes.remove(bestIdx);
            int rr = target.maxR - target.minR, gr = target.maxG - target.minG, br = target.maxB - target.minB;
            int[] keyArr = (rr >= gr && rr >= br) ? repR : (gr >= br ? repG : repB);
            sortByKey(ids, target.lo, target.hi, keyArr);
            long half = target.weight / 2;
            long acc = 0;
            int mid = target.lo;
            while (mid < target.hi - 2 && acc + cnt[ids[mid]] < half) {
                acc += cnt[ids[mid]];
                mid++;
            }
            boxes.add(makeBox(ids, target.lo, mid + 1, repR, repG, repB, cnt));
            boxes.add(makeBox(ids, mid + 1, target.hi, repR, repG, repB, cnt));
        }

        int boxCount = boxes.size();
        int[] pr = new int[256], pg = new int[256], pb = new int[256];
        for (int i = 0; i < boxCount; i++) {
            Box b = boxes.get(i);
            long sr = 0, sg = 0, sb = 0, sw = 0;
            for (int j = b.lo; j < b.hi; j++) {
                int id = ids[j];
                sr += rSum[id]; sg += gSum[id]; sb += bSum[id]; sw += cnt[id];
            }
            int ar = (int) ((sr + sw / 2) / sw);
            int ag = (int) ((sg + sw / 2) / sw);
            int ab = (int) ((sb + sw / 2) / sw);
            int palIdx = i + 1;
            palette[palIdx] = (ar << 16) | (ag << 8) | ab;
            pr[palIdx] = ar; pg[palIdx] = ag; pb[palIdx] = ab;
        }

        short[] lut = new short[32768];
        Arrays.fill(lut, (short) -1);
        float[] errCur = new float[(width + 2) * 3];
        float[] errNext = new float[(width + 2) * 3];
        for (int y = 0; y < height; y++) {
            int rowBase = y * width;
            for (int x = 0; x < width; x++) {
                int idx = rowBase + x;
                int c = argb[idx];
                if (c >= 0) {
                    pixels[idx] = 0;
                    transparent = true;
                    continue;
                }
                int e = (x + 1) * 3;
                int r = clamp255(((c >>> 16) & 255) + Math.round(errCur[e]));
                int g = clamp255(((c >>> 8) & 255) + Math.round(errCur[e + 1]));
                int b = clamp255((c & 255) + Math.round(errCur[e + 2]));
                int bin = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
                int pi = lut[bin];
                if (pi < 0) {
                    pi = nearest(pr, pg, pb, boxCount, r, g, b);
                    lut[bin] = (short) pi;
                }
                pixels[idx] = (byte) pi;
                float er = clampErr(r - pr[pi]);
                float eg = clampErr(g - pg[pi]);
                float eb = clampErr(b - pb[pi]);
                errCur[e + 3] += er * 0.4375f; errCur[e + 4] += eg * 0.4375f; errCur[e + 5] += eb * 0.4375f;
                errNext[e - 3] += er * 0.1875f; errNext[e - 2] += eg * 0.1875f; errNext[e - 1] += eb * 0.1875f;
                errNext[e] += er * 0.3125f; errNext[e + 1] += eg * 0.3125f; errNext[e + 2] += eb * 0.3125f;
                errNext[e + 3] += er * 0.0625f; errNext[e + 4] += eg * 0.0625f; errNext[e + 5] += eb * 0.0625f;
            }
            float[] tmp = errCur;
            errCur = errNext;
            errNext = tmp;
            Arrays.fill(errNext, 0f);
        }
        return transparent;
    }

    private void word(int value) throws IOException { out.write(value); out.write(value >>> 8); }

    private void flushBlock() throws IOException {
        if (length == 0) return;
        out.write(length);
        out.write(block, 0, length);
        length = 0;
    }

    private void emit(int code, int width) throws IOException {
        pending |= code << bits;
        bits += width;
        while (bits >= 8) {
            block[length++] = (byte) pending;
            if (length == 255) flushBlock();
            pending >>>= 8;
            bits -= 8;
        }
    }

    private void compress(byte[] pixels) throws IOException {
        out.write(8);
        int[] keys = new int[8192], codes = new int[8192];
        int next = 258, width = 9, prefix = pixels[0] & 255;
        emit(256, width);
        for (int i = 1; i < pixels.length; i++) {
            int symbol = pixels[i] & 255;
            int key = ((prefix << 8) | symbol) + 1;
            int slot = (key * 0x9e3779b9) >>> 19;
            while (keys[slot] != 0 && keys[slot] != key) slot = (slot + 1) & 8191;
            if (keys[slot] == key) { prefix = codes[slot]; continue; }
            emit(prefix, width);
            if (next == (1 << width) && width < 12) width++;
            if (next < 4096) {
                keys[slot] = key;
                codes[slot] = next++;
            } else {
                emit(256, width);
                Arrays.fill(keys, 0);
                next = 258;
                width = 9;
            }
            prefix = symbol;
        }
        emit(prefix, width);
        if (next == (1 << width) && width < 12) width++;
        emit(257, width);
        if (bits > 0) emit(0, 8 - bits);
        flushBlock();
        out.write(0);
    }
}