package com.shop.catalogue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Turns what someone typed into LIKE patterns for {@code search_text}. Every remaining word must appear; "men", "man",
 * "male" and words of one or two letters must start a word, because "women" contains "men". No words means all products.
 */
public final class SearchQuery {

  public static final int MAX_LENGTH = 100;
  public static final int MAX_WORDS = 6;

  private static final Set<String> IGNORED = Set.of("a", "and", "for", "in", "of", "the", "with");
  private static final Set<String> WORD_START = Set.of("men", "man", "male");

  private SearchQuery() {}

  /** LIKE patterns, one per word; normalised text has no % or _ left, so they need no escaping. */
  public static List<String> patterns(String typed) {
    String text = typed == null ? "" : typed;
    if (text.length() > MAX_LENGTH) {
      text = text.substring(0, MAX_LENGTH);
    }
    List<String> patterns = new ArrayList<>();
    for (String word : Arrays.stream(SearchText.normalise(text).split(" ")).limit(MAX_WORDS).toList()) {
      if (word.isEmpty() || IGNORED.contains(word)) {
        continue;
      }
      if (word.length() > 3 && word.endsWith("s")) {
        word = word.substring(0, word.length() - 1);
      }
      boolean startsWord = word.length() <= 2 || WORD_START.contains(word);
      patterns.add(startsWord ? "% " + word + "%" : "%" + word + "%");
    }
    return patterns;
  }
}
