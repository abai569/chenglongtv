import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/**
 * 验证 AndroidPubkey.encode 的算法与 AOSP android_pubkey_encode 一致：
 * 用本机已有的 ~/.android/adbkey 算出公钥字符串，与 adb 自己写出的 adbkey.pub 逐字节对比。
 */
public class PubkeyTest {

    static byte[] lePadded(BigInteger value, int length) {
        byte[] big = value.toByteArray();
        byte[] out = new byte[length];
        int source = big.length - 1, target = 0;
        while (source >= 0 && target < length) {
            out[target++] = big[source--];
        }
        return out;
    }

    static String encode(RSAPublicKey key, String user, String host) {
        BigInteger modulus = key.getModulus();
        ByteBuffer buffer = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(64);
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger inverse = modulus.mod(r32).modInverse(r32);
        buffer.putInt(r32.subtract(inverse).mod(r32).intValue());
        buffer.put(lePadded(modulus, 256));
        buffer.put(lePadded(BigInteger.ONE.shiftLeft(256 * 8 * 2).mod(modulus), 256));
        buffer.putInt(key.getPublicExponent().intValue());
        return Base64.getEncoder().encodeToString(buffer.array()) + " " + user + "@" + host;
    }

    public static void main(String[] args) throws Exception {
        Path keyPath = Path.of(System.getProperty("user.home"), ".android", "adbkey");
        Path pubPath = Path.of(System.getProperty("user.home"), ".android", "adbkey.pub");
        String pem = Files.readString(keyPath);
        String body = pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        PrivateKey privateKey = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(body)));
        RSAPrivateCrtKey crt = (RSAPrivateCrtKey) privateKey;
        RSAPublicKey pub = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                new java.security.spec.RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));

        String expected = Files.readString(pubPath).trim();
        String mine = encode(pub, "57064", "DESKTOP-0TCH328");
        System.out.println("expected: " + expected);
        System.out.println("mine    : " + mine);
        System.out.println("MATCH   : " + expected.equals(mine));

        // AOSP android_pubkey_decode 的解析路径（服务端会做类似校验）
        byte[] raw = Base64.getDecoder().decode(expected.split(" ")[0]);
        System.out.println("decoded size = " + raw.length + " (expect 524)");
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        int words = buf.getInt();
        int n0inv = buf.getInt();
        byte[] modulus = new byte[256];
        buf.get(modulus);
        byte[] rr = new byte[256];
        buf.get(rr);
        int exponent = buf.getInt();
        System.out.println("modulus_size_words = " + words + " (expect 64)");
        System.out.println("exponent = " + exponent + " (expect 65537)");
        System.out.println("n0inv matches computed = " + (n0inv == r32Inverse(pub.getModulus())));
        System.out.println("modulus matches = " + (new BigInteger(1, reverse(modulus)).equals(pub.getModulus())));
    }

    static int r32Inverse(BigInteger modulus) {
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger inv = modulus.mod(r32).modInverse(r32);
        return r32.subtract(inv).mod(r32).intValue();
    }

    static byte[] reverse(byte[] in) {
        byte[] out = new byte[in.length];
        for (int i = 0; i < in.length; i++) out[i] = in[in.length - 1 - i];
        return out;
    }
}
