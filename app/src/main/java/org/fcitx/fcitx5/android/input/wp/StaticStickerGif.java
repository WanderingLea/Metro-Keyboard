// SPDX-License-Identifier: GPL-3.0-or-later
package org.fcitx.fcitx5.android.input.wp;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashMap;

/** Encodes one frame for QQ. No native dependency and no animation loop extension. */
final class StaticStickerGif {
    private final OutputStream out;
    private final byte[] block = new byte[255];
    private int length, bits, pending;

    private StaticStickerGif(OutputStream out) { this.out = out; }

    static void encode(OutputStream out, int width, int height, int[] argb) throws IOException {
        if (width < 1 || height < 1 || width > 65535 || height > 65535 ||
                width * (long) height != argb.length || argb.length > 1048576) {
            throw new IllegalArgumentException("Invalid sticker dimensions");
        }
        StaticStickerGif gif = new StaticStickerGif(out);
        out.write(new byte[]{'G','I','F','8','9','a'});
        gif.word(width);
        gif.word(height);
        out.write(new byte[]{(byte)0xf7,0,0});
        byte[] pixels = new byte[argb.length];
        int[] palette = new int[256];
        boolean transparent = index(argb, pixels, palette);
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

    // Preserve small palettes exactly. For photographs use a 6x6x6 cube plus 39 greys.
    private static boolean index(int[] argb, byte[] pixels, int[] palette) {
        HashMap<Integer,Integer> colors = new HashMap<>();
        boolean transparent = false;
        for (int i = 0; i < argb.length; i++) {
            int rgb = argb[i];
            if (rgb >= 0) { transparent = true; continue; } // alpha < 128
            rgb &= 0xffffff;
            Integer key = colors.get(rgb);
            if (key == null) {
                if (colors.size() == 255) return quantize(argb, pixels, palette);
                key = colors.size() + 1;
                colors.put(rgb, key);
                palette[key] = rgb;
            }
            pixels[i] = key.byteValue();
        }
        return transparent;
    }

    private static boolean quantize(int[] argb, byte[] pixels, int[] palette) {
        boolean transparent = false;
        for (int i = 0; i < 216; i++)
            palette[i+1] = ((i / 36) * 65536 + (i / 6 % 6) * 256 + i % 6) * 51;
        for (int i = 0; i < 39; i++) palette[i+217] = (i * 255 / 38) * 0x10101;
        for (int i = 0; i < argb.length; i++) {
            int c = argb[i];
            if (c >= 0) { pixels[i] = 0; transparent = true; continue; }
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            int grey = (r + g + b + 1) / 3;
            pixels[i] = (byte) (Math.max(r, Math.max(g,b)) - Math.min(r, Math.min(g,b)) < 17
                    ? 217 + (grey * 38 + 127) / 255
                    : 1 + (r+25)/51 * 36 + (g+25)/51 * 6 + (b+25)/51);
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
