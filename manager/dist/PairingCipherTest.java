import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 验证 PairingCipher（Kotlin，Android 工程里那份）与 AOSP aes_128_gcm.cpp 的约定一致：
 *  - HKDF-SHA256，info = "adb pairing_auth aes-128-gcm key"，16 字节密钥
 *  - nonce = 12 字节，前 8 字节小端序号，收发各自从 0 开始
 *  - 输出 = 密文 + 16 字节 tag
 * 另外跑一遍 RFC 5869 的 HKDF 标准测试向量，确认 HKDF 实现没写错。
 */
public class PairingCipherTest {

    static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int length) throws Exception {
        if (salt == null) salt = new byte[32];
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);
        byte[] out = new byte[length];
        byte[] block = new byte[0];
        int offset = 0, counter = 1;
        while (offset < length) {
            mac.init(new SecretKeySpec(prk, "HmacSHA256"));
            mac.update(block);
            mac.update(info);
            mac.update((byte) counter);
            block = mac.doFinal();
            int take = Math.min(block.length, length - offset);
            System.arraycopy(block, 0, out, offset, take);
            offset += take;
            counter++;
        }
        return out;
    }

    static byte[] nonce(long seq) {
        return ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putLong(seq).putInt(0).array();
    }

    static byte[] encrypt(byte[] key, byte[] plain, long seq) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce(seq)));
        return cipher.doFinal(plain);
    }

    static byte[] decrypt(byte[] key, byte[] cipherText, long seq) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce(seq)));
        return cipher.doFinal(cipherText);
    }

    static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    public static void main(String[] args) throws Exception {
        // ---- 1. RFC 5869 Test Case 1 ----
        byte[] ikm = new byte[22];
        Arrays.fill(ikm, (byte) 0x0b);
        byte[] salt = new byte[]{0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0a, 0x0b, 0x0c};
        byte[] info = new byte[]{(byte) 0xf0, (byte) 0xf1, (byte) 0xf2, (byte) 0xf3, (byte) 0xf4, (byte) 0xf5,
                (byte) 0xf6, (byte) 0xf7, (byte) 0xf8, (byte) 0xf9};
        String expected = "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865";
        String actual = hex(hkdf(ikm, salt, info, 42));
        System.out.println("HKDF RFC5869 #1: " + (expected.equals(actual) ? "PASS" : "FAIL " + actual));

        // ---- 2. Kotlin PairingCipher 与 Java 参考实现互通 ----
        byte[] keyMaterial = new byte[64];
        for (int i = 0; i < 64; i++) keyMaterial[i] = (byte) (i * 7 + 3);
        byte[] aesKey = hkdf(keyMaterial, null, "adb pairing_auth aes-128-gcm key".getBytes("US-ASCII"), 16);

        Class<?> type = Class.forName("app.orchard.manager.PairingCipher");
        Constructor<?> ctor = type.getDeclaredConstructor(byte[].class);
        ctor.setAccessible(true);
        Object cipher = ctor.newInstance((Object) keyMaterial);
        Method encryptMethod = type.getDeclaredMethod("encrypt", byte[].class);
        encryptMethod.setAccessible(true);
        Method decryptMethod = type.getDeclaredMethod("decrypt", byte[].class);
        decryptMethod.setAccessible(true);

        byte[] plain = new byte[8192];
        plain[0] = 0;
        byte[] marker = "QAAAA-test-peerinfo".getBytes("US-ASCII");
        System.arraycopy(marker, 0, plain, 1, marker.length);

        byte[] fromKotlin = (byte[]) encryptMethod.invoke(cipher, (Object) plain);
        System.out.println("Kotlin encrypt size = " + fromKotlin.length + " (expect " + (plain.length + 16) + ")");
        byte[] viaJava = decrypt(aesKey, fromKotlin, 0);
        System.out.println("Java decrypts Kotlin seq0: " + (Arrays.equals(plain, viaJava) ? "PASS" : "FAIL"));

        // 第二块必须用 seq = 1
        byte[] fromKotlin2 = (byte[]) encryptMethod.invoke(cipher, (Object) plain);
        byte[] viaJava2 = decrypt(aesKey, fromKotlin2, 1);
        System.out.println("Java decrypts Kotlin seq1: " + (Arrays.equals(plain, viaJava2) ? "PASS" : "FAIL"));

        // 反向：Java 加密，Kotlin 解密（Kotlin 的 dec 序号也从 0 开始）
        byte[] fromJava = encrypt(aesKey, plain, 0);
        byte[] viaKotlin = (byte[]) decryptMethod.invoke(cipher, (Object) fromJava);
        System.out.println("Kotlin decrypts Java seq0: " + (Arrays.equals(plain, viaKotlin) ? "PASS" : "FAIL"));

        // 错误 nonce 必须失败（证明序列号真的参与了）
        try {
            decrypt(aesKey, fromKotlin, 5);
            System.out.println("wrong-seq decrypt: FAIL (should throw)");
        } catch (Exception expectedError) {
            System.out.println("wrong-seq decrypt: PASS (rejected)");
        }
    }
}
