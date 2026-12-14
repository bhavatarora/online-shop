package com.shop.catalogue.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.shop.catalogue.TestPhotos;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PhotoProcessorTest {

  final PhotoProcessor photoProcessor = new PhotoProcessor();

  private static BufferedImage open(byte[] jpeg) throws IOException {
    assertThat(jpeg).startsWith(0xFF, 0xD8, 0xFF);
    return ImageIO.read(new ByteArrayInputStream(jpeg));
  }

  private static String colourAt(BufferedImage image, double x, double y) {
    int rgb = image.getRGB((int) (x * image.getWidth()), (int) (y * image.getHeight()));
    int red = rgb >> 16 & 0xFF;
    int green = rgb >> 8 & 0xFF;
    int blue = rgb & 0xFF;
    if (red > 240 && green > 240 && blue > 240) {
      return "white";
    }
    return red > 200 && blue < 60 ? "red" : blue > 200 && red < 60 ? "blue" : "other";
  }

  @Test
  void makesThreeSizes() throws Exception {
    PhotoProcessor.Photo photo = photoProcessor.process(TestPhotos.jpeg(4000, 3000));
    assertThat(photo.files()).containsOnlyKeys(400, 800, 1600);
    for (int width : new int[] {400, 800, 1600}) {
      BufferedImage image = open(photo.files().get(width));
      assertThat(image.getWidth()).isEqualTo(width);
      assertThat(image.getHeight()).isEqualTo(width * 3 / 4);
      assertThat(colourAt(image, 0.1, 0.5)).isEqualTo("red");
      assertThat(colourAt(image, 0.9, 0.5)).isEqualTo("blue");
    }
    assertThat(photo.width()).isEqualTo(1600);
    assertThat(photo.height()).isEqualTo(1200);
  }

  @Test
  void aSmallPhotoIsNotEnlargedButHasAllFiles() throws Exception {
    PhotoProcessor.Photo photo = photoProcessor.process(TestPhotos.png(500, 600));
    assertThat(open(photo.files().get(1600)).getWidth()).isEqualTo(500);
    assertThat(open(photo.files().get(800)).getWidth()).isEqualTo(500);
    assertThat(open(photo.files().get(400)).getWidth()).isEqualTo(400);
    assertThat(photo.width()).isEqualTo(500);
    assertThat(photo.height()).isEqualTo(600);
  }

  /** The left half of the saved picture is red; where red must be seen after turning it. */
  @ParameterizedTest
  @CsvSource({
    "1, 2000, 1000, 0.1, 0.5", "2, 2000, 1000, 0.9, 0.5", "3, 2000, 1000, 0.9, 0.5", "4, 2000, 1000, 0.1, 0.5",
    "5, 1000, 2000, 0.5, 0.1", "6, 1000, 2000, 0.5, 0.1", "7, 1000, 2000, 0.5, 0.9", "8, 1000, 2000, 0.5, 0.9"})
  void turnsPhonePhotosUpright(int orientation, int width, int height, double redX, double redY) throws Exception {
    byte[] upload = TestPhotos.phoneJpeg(2000, 1000, orientation, "x");
    PhotoProcessor.Photo photo = photoProcessor.process(upload);
    BufferedImage image = open(photo.files().get(800));
    assertThat((double) image.getWidth() / image.getHeight()).isEqualTo((double) width / height);
    assertThat(colourAt(image, redX, redY)).isEqualTo("red");
    assertThat(colourAt(image, 1 - redX, 1 - redY)).isEqualTo("blue");
  }

  @Test
  void removesHiddenData() {
    byte[] upload = TestPhotos.phoneJpeg(1000, 1000, 1, "GPS-12.9716-77.5946");
    assertThat(new String(upload, StandardCharsets.ISO_8859_1)).contains("Exif", "GPS-12.9716");
    photoProcessor.process(upload).files().values().forEach(file ->
        assertThat(new String(file, StandardCharsets.ISO_8859_1)).doesNotContain("Exif").doesNotContain("GPS-12.9716"));
  }

  @Test
  void damagedOrientationDataIsIgnored() {
    byte[] upload = TestPhotos.phoneJpeg(1000, 500, 6, "x");
    Arrays.fill(upload, 16, 20, (byte) 0x7F); // the address of the EXIF directory
    assertThat(photoProcessor.process(upload).width()).isEqualTo(1000);
  }

  @Test
  void transparencyBecomesWhite() throws Exception {
    BufferedImage image = open(photoProcessor.process(TestPhotos.transparentPng(900, 900)).files().get(800));
    assertThat(colourAt(image, 0.5, 0.5)).isEqualTo("white");
  }

  @Test
  void refusesWhatIsNotAUsablePhoto() {
    refused("<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8), "neither JPEG nor PNG");
    refused("GIF89a".getBytes(StandardCharsets.UTF_8), "neither JPEG nor PNG");
    refused(new byte[0], "neither JPEG nor PNG");
    refused(Arrays.copyOf(TestPhotos.png(800, 800), 60), "cannot be read");
    refused(Arrays.copyOf(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00}, 500), "cannot be read");
    refused(Arrays.copyOf(TestPhotos.jpeg(800, 800), 10 * 1024 * 1024 + 1), "larger than 10 MB");
  }

  @Test
  void refusesMoreThan40MegapixelsFromTheHeaderAlone() {
    byte[] png = TestPhotos.png(10, 10);
    // Width and height are at fixed places in a PNG; the checksum behind them is not needed to read them.
    java.nio.ByteBuffer.wrap(png).putInt(16, 50_000).putInt(20, 50_000);
    refused(png, "more than 40 megapixels");
  }

  private void refused(byte[] upload, String reason) {
    assertThatThrownBy(() -> photoProcessor.process(upload))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.IMAGE_NOT_ACCEPTED))
        .hasMessageContaining(reason);
  }
}
