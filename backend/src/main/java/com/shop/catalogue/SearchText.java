package com.shop.catalogue;

import java.text.Normalizer;
import java.util.Locale;

/**
 * The customer's words and the stored text are normalised the same way. The stored text starts with a space so that
 * "starts a word" is a plain {@code LIKE '% men%'}.
 */
public final class SearchText {

  private SearchText() {}

  public static String normalise(String text) {
    if (text == null) {
      return "";
    }
    String s = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
        .replaceAll("['’‘`]", "")
        .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ");
    return s.trim();
  }

  public static String forProduct(String name, String keywords, Iterable<String> colours) {
    StringBuilder all = new StringBuilder(name == null ? "" : name).append(' ').append(keywords == null ? "" : keywords);
    for (String c : colours) {
      all.append(' ').append(c);
    }
    return " " + normalise(all.toString());
  }
}
