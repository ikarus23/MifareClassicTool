/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */


package de.syss.MifareClassicTool;

import java.math.BigInteger;

/**
 * Offline verification of the MIFARE Classic EV1 originality signature.
 * The signature is an ECDSA signature (curve secp128r1) over the raw UID
 * (no hashing), stored as r || s (16 byte each, big endian).
 * The public key is the NXP one published by the Proxmark3 project
 * (client/src/crypto/originality.c).
 * <br />
 * The curve is implemented here because Android's crypto providers do
 * not reliably support secp128r1. It handles public data only, so it does
 * not need to be constant time.
 */
public final class MCOriginality {

    private static final BigInteger P =
            new BigInteger("FFFFFFFDFFFFFFFFFFFFFFFFFFFFFFFF", 16);
    private static final BigInteger A =
            new BigInteger("FFFFFFFDFFFFFFFFFFFFFFFFFFFFFFFC", 16);
    private static final BigInteger B =
            new BigInteger("E87579C11079F43DD824993C2CEE5ED3", 16);
    private static final BigInteger N =
            new BigInteger("FFFFFFFE0000000075A30D1B9038A115", 16);
    private static final BigInteger[] G = new BigInteger[] {
            new BigInteger("161FF7528B899B2D0C28607CA52C5B86", 16),
            new BigInteger("CF5AC8395BAFEB13C02DA292DDED7A83", 16)};

    /** Name and uncompressed public key (04 || X || Y). */
    private static final String[][] PUBLIC_KEYS = new String[][] {
            {"NXP MIFARE Classic MFC1C14_x",
                    "044F6D3F294DEA5737F0F46FFEE88A356E"
                    + "ED95695DD7E0C27A591E6F6F65962BAF"}};

    private MCOriginality() {
    }

    /**
     * Verify the originality signature of a tag.
     * @param uid The UID of the tag (4 or 7 byte).
     * @param signature The 32 byte signature (r || s).
     * @return The name of the public key which verifies the signature or
     * null if the signature is not valid for any known key.
     */
    public static String verify(byte[] uid, byte[] signature) {
        if (uid == null || uid.length == 0 || uid.length > 16
                || signature == null || signature.length != 32) {
            return null;
        }
        BigInteger e = new BigInteger(1, uid);
        BigInteger r = toNumber(signature, 0);
        BigInteger s = toNumber(signature, 16);
        if (r.signum() == 0 || r.compareTo(N) >= 0
                || s.signum() == 0 || s.compareTo(N) >= 0) {
            return null;
        }
        BigInteger w = s.modInverse(N);
        BigInteger u1 = e.multiply(w).mod(N);
        BigInteger u2 = r.multiply(w).mod(N);
        BigInteger[] base = multiply(G, u1);
        for (String[] publicKey : PUBLIC_KEYS) {
            BigInteger[] q = new BigInteger[] {
                    new BigInteger(publicKey[1].substring(2, 34), 16),
                    new BigInteger(publicKey[1].substring(34), 16)};
            if (!isOnCurve(q)) {
                continue;
            }
            BigInteger[] point = add(base, multiply(q, u2));
            if (point != null && point[0].mod(N).equals(r)) {
                return publicKey[0];
            }
        }
        return null;
    }

    private static BigInteger toNumber(byte[] data, int offset) {
        byte[] part = new byte[16];
        System.arraycopy(data, offset, part, 0, 16);
        return new BigInteger(1, part);
    }

    private static boolean isOnCurve(BigInteger[] point) {
        BigInteger x = point[0];
        BigInteger left = point[1].multiply(point[1]).mod(P);
        BigInteger right = x.multiply(x).add(A).multiply(x).add(B).mod(P);
        return left.equals(right);
    }

    // Affine point addition. "null" is the point at infinity.
    private static BigInteger[] add(BigInteger[] p1, BigInteger[] p2) {
        if (p1 == null) {
            return p2;
        }
        if (p2 == null) {
            return p1;
        }
        BigInteger slope;
        if (p1[0].equals(p2[0])) {
            if (p1[1].add(p2[1]).mod(P).signum() == 0) {
                return null;
            }
            // Point doubling.
            slope = p1[0].multiply(p1[0]).multiply(BigInteger.valueOf(3)).add(A)
                    .multiply(p1[1].shiftLeft(1).modInverse(P)).mod(P);
        } else {
            slope = p2[1].subtract(p1[1])
                    .multiply(p2[0].subtract(p1[0]).mod(P).modInverse(P))
                    .mod(P);
        }
        BigInteger x = slope.multiply(slope).subtract(p1[0])
                .subtract(p2[0]).mod(P);
        BigInteger y = slope.multiply(p1[0].subtract(x))
                .subtract(p1[1]).mod(P);
        return new BigInteger[] {x, y};
    }

    // Double-and-add scalar multiplication.
    private static BigInteger[] multiply(BigInteger[] point, BigInteger k) {
        BigInteger[] result = null;
        for (int i = k.bitLength() - 1; i >= 0; i--) {
            result = add(result, result);
            if (k.testBit(i)) {
                result = add(result, point);
            }
        }
        return result;
    }
}
