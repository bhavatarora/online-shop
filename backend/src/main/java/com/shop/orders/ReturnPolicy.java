package com.shop.orders;

import java.util.List;

/** An order keeps the policy that was shown when it was placed. */
public record ReturnPolicy(boolean accepted, int days, List<ReturnReason> reasons, String text) {}
