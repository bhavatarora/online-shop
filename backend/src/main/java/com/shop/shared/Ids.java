package com.shop.shared;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * LLD section 2: every ID is a UUID version 7, made by this one helper. The first 48 bits are the Unix time in
 * milliseconds, so IDs sort by creation time; within one millisecond a counter keeps them increasing in this copy.
 */
public final class Ids {

  private static final SecureRandom RANDOM = new SecureRandom();
  private static final ReentrantLock LOCK = new ReentrantLock();
  private static final Clock CLOCK = Clock.systemUTC();

  private static long lastMillis = -1;
  private static long counter;

  private Ids() {}

  public static UUID newId() {
    long millis;
    long sequence;
    LOCK.lock();
    try {
      millis = Math.max(CLOCK.millis(), lastMillis);
      if (millis == lastMillis) {
        counter++;
        if (counter > 0xFFF) { // 12 bits used up within this millisecond: move on to the next one
          millis++;
          counter = RANDOM.nextInt(0x400);
        }
      } else {
        counter = RANDOM.nextInt(0x400);
      }
      lastMillis = millis;
      sequence = counter;
    } finally {
      LOCK.unlock();
    }
    long high = (millis << 16) | (0x7L << 12) | sequence;           // 48 bits time, version 7, 12 bits counter
    long low = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L; // variant 10, 62 random bits
    return new UUID(high, low);
  }

  /** The creation time stored in a version 7 ID, in Unix milliseconds. */
  public static long millisOf(UUID id) {
    if (id.version() != 7) {
      throw new IllegalArgumentException("Not a version 7 UUID: " + id);
    }
    return id.getMostSignificantBits() >>> 16;
  }
}
