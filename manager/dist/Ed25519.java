import java.math.BigInteger;

/**
 * Ed25519 群运算（扩展坐标，BigInteger 实现，用于 SPAKE2 移植前的验证）。
 * 曲线：-x^2 + y^2 = 1 + d*x^2*y^2, d = -121665/121666 mod p, p = 2^255-19
 */
public class Ed25519 {

    static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    static final BigInteger D = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    static final BigInteger D2 = D.multiply(BigInteger.valueOf(2)).mod(P);
    static final BigInteger SQRT_M1 = BigInteger.TWO.modPow(
            P.subtract(BigInteger.ONE).divide(BigInteger.valueOf(4)), P);

    /** 扩展坐标点 (X:Y:Z:T), x = X/Z, y = Y/Z, T = XY/Z */
    static class Pt {
        final BigInteger x, y, z, t;
        Pt(BigInteger x, BigInteger y, BigInteger z, BigInteger t) {
            this.x = x.mod(P); this.y = y.mod(P); this.z = z.mod(P); this.t = t.mod(P);
        }
        static Pt identity() {
            return new Pt(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO);
        }
    }

    static Pt add(Pt p, Pt q) {
        BigInteger a = p.y.subtract(p.x).multiply(q.y.subtract(q.x)).mod(P);
        BigInteger b = p.y.add(p.x).multiply(q.y.add(q.x)).mod(P);
        BigInteger c = p.t.multiply(D2).multiply(q.t).mod(P);
        BigInteger d = p.z.multiply(BigInteger.TWO).multiply(q.z).mod(P);
        BigInteger e = b.subtract(a);
        BigInteger f = d.subtract(c);
        BigInteger g = d.add(c);
        BigInteger h = b.add(a);
        return new Pt(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P));
    }

    static Pt doublePoint(Pt p) {
        BigInteger a = p.x.multiply(p.x).mod(P);
        BigInteger b = p.y.multiply(p.y).mod(P);
        BigInteger c = p.z.multiply(p.z).multiply(BigInteger.TWO).mod(P);
        BigInteger h = a.add(b);
        BigInteger e = h.subtract(p.x.add(p.y).pow(2)).mod(P);
        BigInteger g = a.subtract(b);
        BigInteger f = c.add(g);
        return new Pt(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P));
    }

    /** 标量乘（简单 double-and-add，够 SPAKE2 用）。 */
    static Pt scalarMult(BigInteger scalar, Pt base) {
        Pt result = Pt.identity();
        Pt addend = base;
        BigInteger k = scalar;
        while (k.signum() > 0) {
            if (k.testBit(0)) result = add(result, addend);
            addend = doublePoint(addend);
            k = k.shiftRight(1);
        }
        return result;
    }

    static byte[] encode(BigInteger y, BigInteger x) {
        byte[] out = littleEndian(y, 32);
        if (x.testBit(0)) out[31] |= (byte) 0x80;
        return out;
    }

    static byte[] encode(Pt p) {
        BigInteger zInv = p.z.modInverse(P);
        BigInteger x = p.x.multiply(zInv).mod(P);
        BigInteger y = p.y.multiply(zInv).mod(P);
        return encode(y, x);
    }

    /** 解压：返回 Pt，失败返回 null（不是合法点）。 */
    static Pt decode(byte[] data) {
        if (data.length != 32) return null;
        byte[] copy = data.clone();
        boolean sign = (copy[31] & 0x80) != 0;
        copy[31] &= 0x7f;
        BigInteger y = fromLittleEndian(copy);
        if (y.compareTo(P) >= 0) return null;
        BigInteger y2 = y.multiply(y).mod(P);
        BigInteger u = y2.subtract(BigInteger.ONE).mod(P);
        BigInteger v = D.multiply(y2).add(BigInteger.ONE).mod(P);
        BigInteger v3 = v.multiply(v).multiply(v).mod(P);
        BigInteger v7 = v3.multiply(v3).multiply(v).mod(P);
        BigInteger pow = P.subtract(BigInteger.valueOf(5)).divide(BigInteger.valueOf(8));
        BigInteger x = u.multiply(v3).multiply(u.multiply(v7).modPow(pow, P)).mod(P);
        BigInteger check = v.multiply(x).multiply(x).mod(P);
        if (!check.equals(u)) {
            if (!check.equals(u.negate().mod(P))) return null;
            x = x.multiply(SQRT_M1).mod(P);
        }
        if (x.negate().mod(P).compareTo(x) < 0) x = x.negate().mod(P);
        if (x.testBit(0) != sign) x = x.negate().mod(P);
        return new Pt(x, y, BigInteger.ONE, x.multiply(y).mod(P));
    }

    static byte[] littleEndian(BigInteger value, int length) {
        byte[] out = new byte[length];
        BigInteger v = value;
        for (int i = 0; i < length; i++) {
            out[i] = v.and(BigInteger.valueOf(0xff)).byteValue();
            v = v.shiftRight(8);
        }
        return out;
    }

    static BigInteger fromLittleEndian(byte[] data) {
        byte[] reversed = new byte[data.length];
        for (int i = 0; i < data.length; i++) reversed[i] = data[data.length - 1 - i];
        return new BigInteger(1, reversed);
    }

    static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    /** 测试：Ed25519 标准基点 + 自洽性。 */
    public static void main(String[] args) {
        byte[] baseEncoded = hex("5866666666666666666666666666666666666666666666666666666666666666");
        Pt base = decode(baseEncoded);
        System.out.println("base decoded = " + (base != null));
        System.out.println("base re-encoded ok = " + java.util.Arrays.equals(baseEncoded, encode(base)));
        Pt two = doublePoint(base);
        System.out.println("2B encode = " + toHex(encode(two)));
        System.out.println("2B == B+B  = " + java.util.Arrays.equals(encode(two), encode(add(base, base))));
        Pt three = add(two, base);
        System.out.println("3B == 2B+B = " + java.util.Arrays.equals(encode(three), encode(scalarMult(BigInteger.valueOf(3), base))));
        Pt big = scalarMult(new BigInteger("123456789012345678901234567890"), base);
        System.out.println("scalar mult stable = " + java.util.Arrays.equals(encode(big), encode(scalarMult(new BigInteger("123456789012345678901234567890"), base))));
        System.out.println("random point roundtrip = " + java.util.Arrays.equals(encode(big), encode(decode(encode(big)))));
    }

    static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
