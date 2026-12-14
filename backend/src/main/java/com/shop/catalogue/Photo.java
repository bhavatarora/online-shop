package com.shop.catalogue;

/** {@code baseUrl} plus /400.jpg, /800.jpg or /1600.jpg. */
public record Photo(String baseUrl, String alt, int width, int height) {}
