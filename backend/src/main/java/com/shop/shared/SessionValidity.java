package com.shop.shared;

/**
 * Whether a login session would still be accepted now: not logged out, not idle or older than allowed, and the user
 * not blocked. For connections that stay open, such as live updates, which are checked again from time to time.
 */
public interface SessionValidity {

  boolean isValid(String sessionId);
}
