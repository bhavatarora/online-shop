package com.shop.catalogue.domain;

import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;

/**
 * Turns an uploaded photo into the JPEG files the shop shows. Only the pixels are kept, so hidden data such as the
 * place where the photo was taken is gone.
 */
@Component
class PhotoProcessor {

  static final int MAX_BYTES = 10 * 1024 * 1024;
  static final long MAX_PIXELS = 40_000_000;
  /** Largest first: each size is made from the one before. */
  static final List<Integer> WIDTHS = List.of(1600, 800, 400);
  private static final float QUALITY = 0.85f;

  /** {@code width} and {@code height} are those of the largest file. */
  record Photo(Map<Integer, byte[]> files, int width, int height) {}

  /** One photo at a time, because an opened photo can need more than 100 MB of memory. */
  synchronized Photo process(byte[] upload) {
    if (upload.length > MAX_BYTES) {
      throw notAccepted("larger than 10 MB", null);
    }
    String format = format(upload);
    try {
      BufferedImage original = read(upload, format);
      int orientation = format.equals("jpeg") ? ExifOrientation.of(upload) : ExifOrientation.UPRIGHT;
      int uprightWidth = onItsSide(orientation) ? original.getHeight() : original.getWidth();
      BufferedImage current = turn(scale(original, (double) WIDTHS.getFirst() / uprightWidth), orientation);
      int width = current.getWidth();
      int height = current.getHeight();

      Map<Integer, byte[]> files = new TreeMap<>();
      for (int w : WIDTHS) {
        if (current.getWidth() > w) {
          current = scale(current, (double) w / current.getWidth());
        }
        files.put(w, jpeg(current));
      }
      return new Photo(files, width, height);
    } catch (ApiException e) {
      throw e;
    } catch (IOException | RuntimeException e) {
      throw notAccepted("cannot be read", e);
    }
  }

  /** The content decides, not the file name or the type the browser sent. */
  private static String format(byte[] b) {
    if (startsWith(b, 0xFF, 0xD8, 0xFF)) {
      return "jpeg";
    }
    if (startsWith(b, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
      return "png";
    }
    throw notAccepted("neither JPEG nor PNG", null);
  }

  private static boolean startsWith(byte[] b, int... start) {
    if (b.length < start.length) {
      return false;
    }
    for (int i = 0; i < start.length; i++) {
      if ((b[i] & 0xFF) != start[i]) {
        return false;
      }
    }
    return true;
  }

  private static BufferedImage read(byte[] upload, String format) throws IOException {
    ImageReader reader = ImageIO.getImageReadersByFormatName(format).next();
    try (var in = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
      reader.setInput(in, true, true);
      // Only the header is read here: a small file can unpack to an enormous picture.
      if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
        throw notAccepted("more than 40 megapixels", null);
      }
      return reader.read(0);
    } finally {
      reader.dispose();
    }
  }

  /** Never enlarges. Halves the picture until it is close to the target, because one big step would look jagged. */
  private static BufferedImage scale(BufferedImage image, double factor) {
    double scale = Math.min(1, factor);
    int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
    int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
    BufferedImage current = image;
    while (current.getWidth() > 2 * width && current.getHeight() > 2 * height) {
      current = draw(current, current.getWidth() / 2, current.getHeight() / 2);
    }
    return draw(current, width, height);
  }

  /** Transparent parts become white, and other colour spaces become sRGB. */
  private static BufferedImage draw(BufferedImage image, int width, int height) {
    BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = result.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(image, 0, 0, width, height, Color.WHITE, null);
    g.dispose();
    return result;
  }

  private static boolean onItsSide(int orientation) {
    return orientation >= 5;
  }

  private static BufferedImage turn(BufferedImage image, int orientation) {
    if (orientation == ExifOrientation.UPRIGHT) {
      return image;
    }
    int w = image.getWidth();
    int h = image.getHeight();
    boolean swap = onItsSide(orientation);
    BufferedImage result = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < result.getHeight(); y++) {
      for (int x = 0; x < result.getWidth(); x++) {
        int rgb = switch (orientation) {
          case 2 -> image.getRGB(w - 1 - x, y);
          case 3 -> image.getRGB(w - 1 - x, h - 1 - y);
          case 4 -> image.getRGB(x, h - 1 - y);
          case 5 -> image.getRGB(y, x);
          case 6 -> image.getRGB(y, h - 1 - x);
          case 7 -> image.getRGB(w - 1 - y, h - 1 - x);
          default -> image.getRGB(w - 1 - y, x);
        };
        result.setRGB(x, y, rgb);
      }
    }
    return result;
  }

  private static byte[] jpeg(BufferedImage image) throws IOException {
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (var out = new MemoryCacheImageOutputStream(bytes)) {
      writer.setOutput(out);
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionQuality(QUALITY);
      writer.write(null, new IIOImage(image, null, null), param);
    } finally {
      writer.dispose();
    }
    return bytes.toByteArray();
  }

  private static ApiException notAccepted(String reason, Exception cause) {
    ApiException e = new ApiException(ErrorCode.IMAGE_NOT_ACCEPTED, "Photo not accepted: " + reason);
    if (cause != null) {
      e.initCause(cause);
    }
    return e;
  }
}
