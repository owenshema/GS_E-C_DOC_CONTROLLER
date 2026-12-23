package com.company.portal.validation;

import java.util.Locale;
import java.util.regex.Pattern;

public final class EmailAddresses {

    private static final Pattern EMAIL = Pattern.compile(
            "[a-z0-9_%+'-]+(\\.[a-z0-9_%+'-]+)*@([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,}");

    private EmailAddresses() {
    }

    public static String normalize(String address) {
        return address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
    }

    /** Expects a value returned by {@link #normalize(String)}. */
    public static boolean isValid(String address) {
        return address != null && address.length() <= 254 && EMAIL.matcher(address).matches();
    }
}
