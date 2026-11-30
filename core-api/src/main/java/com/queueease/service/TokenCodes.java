package com.queueease.service;

public final class TokenCodes {

    private TokenCodes() {
    }

    public static String format(String prefix, int number) {
        String padded = number < 1000 ? String.format("%03d", number) : Integer.toString(number);
        return prefix + "-" + padded;
    }
}
