package com.shop.catalogue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

/** Photos for tests: red on the left half, blue on the right half. */
public final class TestPhotos {

  private TestPhotos() {}

  public static byte[] jpeg(int width, int height) {
    return encode(halves(width, height, BufferedImage.TYPE_INT_RGB), "jpeg");
  }

  public static byte[] png(int width, int height) {
    return encode(halves(width, height, BufferedImage.TYPE_INT_RGB), "png");
  }

  public static byte[] transparentPng(int width, int height) {
    return encode(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png");
  }

  /** A JPEG as a phone saves it: EXIF data with the orientation and a text that must not be published. */
  public static byte[] phoneJpeg(int width, int height, int orientation, String secret) {
    byte[] jpeg = jpeg(width, height);
    byte[] text = secret.getBytes(StandardCharsets.US_ASCII);
    int tiffLength = 8 + 2 + 12 + 4 + text.length;
    ByteBuffer out = ByteBuffer.allocate(jpeg.length + 10 + tiffLength);
    out.put(jpeg, 0, 2);
    out.putShort((short) 0xFFE1).putShort((short) (2 + 6 + tiffLength));
    out.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
    out.put("MM".getBytes(StandardCharsets.US_ASCII)).putShort((short) 42).putInt(8);
    out.putShort((short) 1);
    out.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
    out.putInt(0).put(text);
    out.put(jpeg, 2, jpeg.length - 2);
    return out.array();
  }

  private static BufferedImage halves(int width, int height, int type) {
    BufferedImage image = new BufferedImage(width, height, type);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.RED);
    g.fillRect(0, 0, width / 2, height);
    g.setColor(Color.BLUE);
    g.fillRect(width / 2, 0, width - width / 2, height);
    g.dispose();
    return image;
  }

  private static byte[] encode(BufferedImage image, String format) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(image, format, out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
