package com.shop.catalogue.domain;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Phones save a photo as the sensor saw it and note in the EXIF data how to turn it. Java's image reader ignores that
 * note, so it is read here. Values 1 to 8 as in the EXIF standard; 1 means upright.
 */
final class ExifOrientation {

  static final int UPRIGHT = 1;

  private static final int APP1 = 0xE1;
  private static final int START_OF_SCAN = 0xDA;
  private static final int ORIENTATION_TAG = 0x0112;
  private static final int TYPE_SHORT = 3;

  private ExifOrientation() {}

  static int of(byte[] jpeg) {
    try {
      ByteBuffer in = ByteBuffer.wrap(jpeg);
      in.position(2); // after the start marker
      while (in.remaining() >= 4) {
        if ((in.get() & 0xFF) != 0xFF) {
          return UPRIGHT;
        }
        int marker = in.get() & 0xFF;
        while (marker == 0xFF) { // fill bytes
          marker = in.get() & 0xFF;
        }
        if (marker == START_OF_SCAN) {
          return UPRIGHT;
        }
        int length = (in.getShort() & 0xFFFF) - 2;
        if (marker == APP1 && length > 14 && isExif(in)) {
          return fromTiff(in.slice(in.position() + 6, length - 6));
        }
        in.position(in.position() + length);
      }
      return UPRIGHT;
    } catch (BufferUnderflowException | IndexOutOfBoundsException | IllegalArgumentException e) {
      return UPRIGHT; // damaged EXIF data does not make the photo unusable
    }
  }

  private static boolean isExif(ByteBuffer in) {
    int p = in.position();
    return in.getInt(p) == 0x45786966 && in.getShort(p + 4) == 0; // "Exif", 0, 0
  }

  private static int fromTiff(ByteBuffer tiff) {
    tiff.order(tiff.getShort(0) == 0x4949 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
    int directory = tiff.getInt(4);
    int entries = tiff.getShort(directory) & 0xFFFF;
    for (int i = 0; i < entries; i++) {
      int entry = directory + 2 + i * 12;
      if ((tiff.getShort(entry) & 0xFFFF) == ORIENTATION_TAG && tiff.getShort(entry + 2) == TYPE_SHORT) {
        int value = tiff.getShort(entry + 8);
        return value >= 1 && value <= 8 ? value : UPRIGHT;
      }
    }
    return UPRIGHT;
  }
}
