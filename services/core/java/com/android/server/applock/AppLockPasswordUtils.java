/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.server.applock;

import libcore.util.HexEncoding;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;

import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** PBKDF2 helpers for the app lock master password. */
final class AppLockPasswordUtils {
    static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    static final int PBKDF2_ITERATIONS = 10_000;
    private static final int PBKDF2_KEY_SIZE_BITS = 256;
    static final int SALT_SIZE_BYTES = 64;

    private AppLockPasswordUtils() {
    }

    static byte[] generateSalt() {
        byte[] salt = new byte[SALT_SIZE_BYTES];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    static byte[] hashPassword(String password, byte[] salt) {
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS,
                    PBKDF2_KEY_SIZE_BITS);
            SecretKey key = factory.generateSecret(spec);
            return key.getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("Failed to hash app lock password", e);
        }
    }

    static String encodeHex(byte[] data) {
        return HexEncoding.encodeToString(data, false);
    }

    static byte[] decodeHex(String hex) {
        return HexEncoding.decode(hex, false);
    }

    static boolean constantTimeEquals(byte[] a, byte[] b) {
        return MessageDigest.isEqual(a, b);
    }
}
