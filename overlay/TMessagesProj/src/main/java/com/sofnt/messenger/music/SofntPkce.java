package com.sofnt.messenger.music;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/** PKCE (RFC 7636) for the Spotify login: no client secret is needed, nothing secret is in the app. Android-free. */
public final class SofntPkce {
    private SofntPkce() {}

    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".toCharArray();

    /** Random verifier of 43..128 characters from the unreserved set; here 64 characters. */
    public static String verifier(SecureRandom random) {
        return b64url(randomBytes(random, 48)); // 48 bytes -> 64 characters
    }

    /** S256: BASE64URL(SHA256(verifier)) without padding. */
    public static String challenge(String verifier) {
        try {
            return b64url(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Random value that ties the answer to our request (anti-forgery). */
    public static String state(SecureRandom random) {
        return b64url(randomBytes(random, 16));
    }

    private static byte[] randomBytes(SecureRandom random, int n) {
        byte[] b = new byte[n];
        random.nextBytes(b);
        return b;
    }

    /** Base64url without padding (own code: java.util.Base64 needs Android 8). */
    public static String b64url(byte[] in) {
        StringBuilder sb = new StringBuilder((in.length * 4 + 2) / 3);
        int i = 0;
        for (; i + 2 < in.length; i += 3) {
            int v = ((in[i] & 0xFF) << 16) | ((in[i + 1] & 0xFF) << 8) | (in[i + 2] & 0xFF);
            sb.append(B64[v >> 18 & 63]).append(B64[v >> 12 & 63]).append(B64[v >> 6 & 63]).append(B64[v & 63]);
        }
        if (in.length - i == 1) {
            int v = (in[i] & 0xFF) << 16;
            sb.append(B64[v >> 18 & 63]).append(B64[v >> 12 & 63]);
        } else if (in.length - i == 2) {
            int v = ((in[i] & 0xFF) << 16) | ((in[i + 1] & 0xFF) << 8);
            sb.append(B64[v >> 18 & 63]).append(B64[v >> 12 & 63]).append(B64[v >> 6 & 63]);
        }
        return sb.toString();
    }
}
