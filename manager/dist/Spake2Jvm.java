import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/** BoringSSL spake25519 的 Java 移植（JVM 验证版）：角色 alice=手机端。 */
public class Spake2Jvm {

    static final BigInteger L = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));

    static final byte[] M = hex("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e");
    static final byte[] N = hex("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778");

    static final byte[] CLIENT_NAME = "adb pair client\0".getBytes();
    static final byte[] SERVER_NAME = "adb pair server\0".getBytes();

    static class Ctx {
        boolean alice;
        byte[] privateKey;      // 32 字节 LE，已 ×8
        byte[] passwordScalar;  // 32 字节 LE
        byte[] passwordHash;    // SHA512(password) 64 字节
        byte[] myMsg;           // 32 字节
    }

    static Ctx init(boolean alice, byte[] password) throws Exception {
        Ctx ctx = new Ctx();
        ctx.alice = alice;
        byte[] privateTmp = new byte[64];
        new SecureRandom().nextBytes(privateTmp);
        ctx.privateKey = leftShift3(scReduce(privateTmp));

        byte[] hash = MessageDigest.getInstance("SHA-512").digest(password);
        ctx.passwordHash = hash;
        byte[] reduced = scReduce(Arrays.copyOf(hash, 64));
        BigInteger scalar = fromLe(reduced);
        // 补丁：让口令标量成为 8 的倍数（补加若干个群阶 L）
        while (scalar.and(BigInteger.valueOf(7)).signum() != 0) {
            scalar = scalar.add(L);
        }
        ctx.passwordScalar = toLe(scalar, 32);
        return ctx;
    }

    static byte[] generateMsg(Ctx ctx) {
        Ed25519.Pt base = Ed25519.decode(hex("5866666666666666666666666666666666666666666666666666666666666666"));
        Ed25519.Pt p = Ed25519.scalarMult(fromLe(ctx.privateKey), base);
        Ed25519.Pt maskBase = Ed25519.decode(ctx.alice ? M : N);
        Ed25519.Pt mask = Ed25519.scalarMult(fromLe(ctx.passwordScalar), maskBase);
        Ed25519.Pt pStar = Ed25519.add(p, mask);
        ctx.myMsg = Ed25519.encode(pStar);
        return ctx.myMsg;
    }

    static byte[] processMsg(Ctx ctx, byte[] theirMsg) throws Exception {
        Ed25519.Pt qStar = Ed25519.decode(theirMsg);
        if (qStar == null) throw new IllegalStateException("对方消息不是合法点");
        // 对方用的掩码点：alice 的对方是 bob（用 N），bob 的对方用 M
        Ed25519.Pt peerMaskBase = Ed25519.decode(ctx.alice ? N : M);
        Ed25519.Pt peerMask = Ed25519.scalarMult(fromLe(ctx.passwordScalar), peerMaskBase);
        // 减去对方掩码：用加法实现取负
        Ed25519.Pt negPeerMask = new Ed25519.Pt(
                peerMask.x.negate().mod(Ed25519.P), peerMask.y, peerMask.z, peerMask.t.negate().mod(Ed25519.P));
        Ed25519.Pt qExt = Ed25519.add(qStar, negPeerMask);
        Ed25519.Pt dh = Ed25519.scalarMult(fromLe(ctx.privateKey), qExt);
        byte[] dhEncoded = Ed25519.encode(dh);

        MessageDigest sha = MessageDigest.getInstance("SHA-512");
        if (ctx.alice) {
            updateWithLength(sha, CLIENT_NAME);
            updateWithLength(sha, SERVER_NAME);
            updateWithLength(sha, ctx.myMsg);
            updateWithLength(sha, theirMsg);
        } else {
            // BoringSSL 的 bob 侧：先对方名字(client)，再自己名字(server)，再对方消息，再自己消息
            updateWithLength(sha, CLIENT_NAME);
            updateWithLength(sha, SERVER_NAME);
            updateWithLength(sha, theirMsg);
            updateWithLength(sha, ctx.myMsg);
        }
        updateWithLength(sha, dhEncoded);
        updateWithLength(sha, ctx.passwordHash);
        return sha.digest();
    }

    static void updateWithLength(MessageDigest sha, byte[] data) {
        long len = data.length;
        byte[] lenLe = new byte[8];
        for (int i = 0; i < 8; i++) {
            lenLe[i] = (byte) (len & 0xff);
            len >>= 8;
        }
        sha.update(lenLe);
        sha.update(data);
    }

    /** 64 字节小端 → 对 L 取模，输出 32 字节小端。 */
    static byte[] scReduce(byte[] input) {
        return toLe(fromLe(input).mod(L), 32);
    }

    static byte[] leftShift3(byte[] value) {
        BigInteger v = fromLe(value).shiftLeft(3).mod(BigInteger.ONE.shiftLeft(256));
        return toLe(v, 32);
    }

    static BigInteger fromLe(byte[] data) {
        byte[] reversed = new byte[data.length];
        for (int i = 0; i < data.length; i++) reversed[i] = data[data.length - 1 - i];
        return new BigInteger(1, reversed);
    }

    static byte[] toLe(BigInteger value, int length) {
        byte[] out = new byte[length];
        BigInteger v = value;
        for (int i = 0; i < length; i++) {
            out[i] = v.and(BigInteger.valueOf(0xff)).byteValue();
            v = v.shiftRight(8);
        }
        return out;
    }

    static Ed25519.Pt negate(Ed25519.Pt p) {
        return new Ed25519.Pt(p.x.negate().mod(Ed25519.P), p.y, p.z, p.t.negate().mod(Ed25519.P));
    }

    static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    /** 自检：alice 与 bob 各自生成消息、互相处理，必须得到同一个密钥。 */
    public static void main(String[] args) throws Exception {
        byte[] password = "123456".getBytes();
        Ctx alice = init(true, password);
        Ctx bob = init(false, password);
        byte[] am = generateMsg(alice);
        byte[] bm = generateMsg(bob);
        byte[] ka = processMsg(alice, bm);
        byte[] kb = processMsg(bob, am);
        System.out.println("alice msg = " + bytesToHex(am));
        System.out.println("bob   msg = " + bytesToHex(bm));
        System.out.println("alice key = " + bytesToHex(ka).substring(0, 32));
        System.out.println("bob   key = " + bytesToHex(kb).substring(0, 32));
        System.out.println("KEYS MATCH = " + Arrays.equals(ka, kb));

        // 逐段定位
        Ed25519.Pt base = Ed25519.decode(hex("5866666666666666666666666666666666666666666666666666666666666666"));
        Ed25519.Pt pBob = Ed25519.scalarMult(fromLe(bob.privateKey), base);
        Ed25519.Pt sN = Ed25519.scalarMult(fromLe(bob.passwordScalar), Ed25519.decode(N));
        System.out.println("bob msg == P+sN      = " + Arrays.equals(Ed25519.encode(Ed25519.add(pBob, sN)), bm));

        Ed25519.Pt negSN = negate(sN);
        Ed25519.Pt qComplAlice = Ed25519.add(Ed25519.decode(bm), negSN);
        System.out.println("alice Q unmask == P  = " + Arrays.equals(Ed25519.encode(qComplAlice), Ed25519.encode(pBob)));

        Ed25519.Pt pAlice = Ed25519.scalarMult(fromLe(alice.privateKey), base);
        Ed25519.Pt sM = Ed25519.scalarMult(fromLe(bob.passwordScalar), Ed25519.decode(M));
        Ed25519.Pt qComplBob = Ed25519.add(Ed25519.decode(am), negate(sM));
        System.out.println("bob   Q unmask == P  = " + Arrays.equals(Ed25519.encode(qComplBob), Ed25519.encode(pAlice)));

        byte[] dhA = Ed25519.encode(Ed25519.scalarMult(fromLe(alice.privateKey), qComplAlice));
        byte[] dhB = Ed25519.encode(Ed25519.scalarMult(fromLe(bob.privateKey), qComplBob));
        System.out.println("dh equal             = " + Arrays.equals(dhA, dhB));

        Ctx mallory = init(true, "654321".getBytes());
        generateMsg(mallory);
        byte[] km = processMsg(mallory, bm);
        System.out.println("wrong password key differs = " + !Arrays.equals(km, kb));
    }

    static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
