import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * 用 Android 工程里那份 Kotlin 的 Spake2 当 alice，另写一个严格照 BoringSSL spake25519.cc
 * 的服务端 (bob) 当对手，验证两边派生出同一把密钥。
 *
 * 这是配对能否成功的关键：只要角色名顺序、消息顺序、口令标量补丁有一处不对，
 * 两边密钥就不一样，电视只会回「配对失败」。
 */
public class Spake2KotlinTest {

    static final BigInteger ORDER = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));
    static final BigInteger P25519 = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    static byte[] M = hexToBytes("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e");
    static byte[] N = hexToBytes("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778");
    static final byte[] CLIENT_NAME = "adb pair client\u0000".getBytes();
    static final byte[] SERVER_NAME = "adb pair server\u0000".getBytes();

    // ---- 反射拿到 Kotlin 的 Ed25519Group ----
    static Class<?> ED;
    static Object ED_INSTANCE;
    static Method DECODE, ENCODE, MULTIPLY, ADD, FROM_LE, TO_LE;
    static Method GET_BASE;
    static Class<?> POINT;

    static void initEd() throws Exception {
        ED = Class.forName("app.orchard.manager.Ed25519Group");
        ED_INSTANCE = ED.getField("INSTANCE").get(null);
        DECODE = ED.getMethod("decode", byte[].class);
        GET_BASE = ED.getMethod("getBASE");
        POINT = Class.forName("app.orchard.manager.Ed25519Group$Point");
        ENCODE = ED.getMethod("encode", POINT);
        MULTIPLY = ED.getMethod("multiply", BigInteger.class, POINT);
        ADD = ED.getMethod("add", POINT, POINT);
        FROM_LE = ED.getMethod("fromLittleEndian", byte[].class);
        TO_LE = ED.getMethod("toLittleEndian", BigInteger.class, int.class);
    }

    static Object point(byte[] encoded) throws Exception { return DECODE.invoke(ED_INSTANCE, encoded); }
    static byte[] encode(Object point) throws Exception { return (byte[]) ENCODE.invoke(ED_INSTANCE, point); }
    static Object multiply(BigInteger scalar, Object point) throws Exception {
        return MULTIPLY.invoke(ED_INSTANCE, scalar, point);
    }
    static Object add(Object a, Object b) throws Exception { return ADD.invoke(ED_INSTANCE, a, b); }
    static Object negate(Object p) throws Exception { return POINT.getMethod("negate").invoke(p); }
    static BigInteger fromLe(byte[] data) throws Exception { return (BigInteger) FROM_LE.invoke(ED_INSTANCE, data); }
    static byte[] toLe(BigInteger value, int length) throws Exception {
        return (byte[]) TO_LE.invoke(ED_INSTANCE, value, length);
    }

    // ---- BoringSSL 的服务端 (bob) ----
    static class Bob {
        BigInteger privateKey;
        BigInteger passwordScalar;
        byte[] passwordHash;
        byte[] myMessage;
        byte[] peerMessage;

        Bob(byte[] password) throws Exception {
            byte[] random = new byte[64];
            new SecureRandom().nextBytes(random);
            privateKey = fromLe(toLe(fromLe(random).mod(ORDER), 32))
                    .shiftLeft(3).mod(BigInteger.ONE.shiftLeft(256));
            passwordHash = MessageDigest.getInstance("SHA-512").digest(password);
            BigInteger scalar = fromLe(toLe(fromLe(passwordHash).mod(ORDER), 32));
            while (scalar.and(BigInteger.valueOf(7)).signum() != 0) scalar = scalar.add(ORDER);
            passwordScalar = scalar;

            Object base = GET_BASE.invoke(ED_INSTANCE);
            Object p = multiply(privateKey, base);
            Object mask = multiply(passwordScalar, point(N));
            myMessage = encode(add(p, mask));
        }

        byte[] process(byte[] theirMessage) throws Exception {
            this.peerMessage = theirMessage;
            Object qStar = point(theirMessage);
            Object mask = multiply(passwordScalar, point(M));
            Object unmasked = add(qStar, negate(mask));
            Object shared = multiply(privateKey, unmasked);
            byte[] sharedEncoded = encode(shared);

            MessageDigest sha = MessageDigest.getInstance("SHA-512");
            // bob 侧：对方(client) 名字 → 自己(server) 名字 → 对方消息 → 自己消息 → 共享点 → 口令哈希
            updateWithLength(sha, CLIENT_NAME);
            updateWithLength(sha, SERVER_NAME);
            updateWithLength(sha, theirMessage);
            updateWithLength(sha, myMessage);
            updateWithLength(sha, sharedEncoded);
            updateWithLength(sha, passwordHash);
            return sha.digest();
        }
    }

    static void updateWithLength(MessageDigest sha, byte[] data) {
        long len = data.length;
        byte[] length = new byte[8];
        for (int i = 0; i < 8; i++) { length[i] = (byte) (len & 0xff); len >>= 8; }
        sha.update(length);
        sha.update(data);
    }

    static byte[] hexToBytes(String text) {
        byte[] out = new byte[text.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(text.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        initEd();
        Class<?> sessionType = Class.forName("app.orchard.manager.Spake2$Session");
        Constructor<?> ctor = sessionType.getDeclaredConstructor(byte[].class);
        ctor.setAccessible(true);
        Method generate = sessionType.getMethod("generateMessage");
        Method process = sessionType.getMethod("processMessage", byte[].class);

        byte[] password = "123456".getBytes("US-ASCII");
        Object alice = ctor.newInstance((Object) password);
        byte[] aliceMessage = (byte[]) generate.invoke(alice);
        System.out.println("alice msg len = " + aliceMessage.length + " (expect 32)");

        Bob bob = new Bob(password);
        System.out.println("bob msg len   = " + bob.myMessage.length + " (expect 32)");

        byte[] aliceKey = (byte[]) process.invoke(alice, (Object) bob.myMessage);
        byte[] bobKey = bob.process(aliceMessage);
        System.out.println("alice key = " + hex(aliceKey));
        System.out.println("bob   key = " + hex(bobKey));
        System.out.println("KEYS MATCH = " + Arrays.equals(aliceKey, bobKey));

        // 错误口令：bob 用别的口令，密钥必须不同
        Bob wrongBob = new Bob("654321".getBytes("US-ASCII"));
        Object alice2 = ctor.newInstance((Object) password);
        byte[] aliceMessage2 = (byte[]) generate.invoke(alice2);
        byte[] aliceKey2 = (byte[]) process.invoke(alice2, (Object) wrongBob.myMessage);
        byte[] wrongKey = wrongBob.process(aliceMessage2);
        System.out.println("wrong password differs = " + !Arrays.equals(aliceKey2, wrongKey));

        // 同口令不同会话：密钥必须不同（随机私钥）
        Bob bob2 = new Bob(password);
        Object alice3 = ctor.newInstance((Object) password);
        byte[] a3 = (byte[]) generate.invoke(alice3);
        byte[] k3a = (byte[]) process.invoke(alice3, (Object) bob2.myMessage);
        byte[] k3b = bob2.process(a3);
        System.out.println("new session keys match = " + Arrays.equals(k3a, k3b));
        System.out.println("new session key differs from old = " + !Arrays.equals(aliceKey, k3a));
    }

    static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
