package com.shop.shared;

import java.time.Instant;
import java.util.UUID;

/**
 * The user of the current request, from the session (LLD section 6). For customers, {@code accountId} always comes
 * from here, never from the path, query or body (LLD section 2).
 */
public record LoggedInUser(UUID userId, UUID accountId, boolean admin, Instant loginAt) {}
