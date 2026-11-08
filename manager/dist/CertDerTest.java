import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** 用 JVM 验证 AdbClientCertificate 的 DER 结构：生成自签证书后交给 CertificateFactory 解析。 */
public class CertDerTest {

    static byte[] der(int tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int len = content.length;
        if (len < 0x80) out.write(len);
        else if (len < 0x100) { out.write(0x81); out.write(len); }
        else if (len < 0x10000) { out.write(0x82); out.write(len >> 8); out.write(len & 0xff); }
        else { out.write(0x83); out.write(len >> 16); out.write((len >> 8) & 0xff); out.write(len & 0xff); }
        byte[] header = out.toByteArray();
        byte[] result = new byte[header.length + content.length];
        System.arraycopy(header, 0, result, 0, header.length);
        System.arraycopy(content, 0, result, header.length, content.length);
        return result;
    }

    static byte[] seq(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.writeBytes(p);
        return der(0x30, out.toByteArray());
    }

    static byte[] utcTime(Date date) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return der(0x17, f.format(date).getBytes());
    }

    static byte[] selfSigned(PrivateKey key, byte[] publicKeyInfo) throws Exception {
        byte[] commonName = seq(der(0x06, new byte[]{0x55, 0x04, 0x03}), der(0x0c, "adb".getBytes()));
        byte[] name = seq(der(0x31, commonName));
        byte[] alg = seq(der(0x06, new byte[]{0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x0b}), new byte[]{0x05, 0x00});
        byte[] validity = seq(utcTime(new Date(System.currentTimeMillis() - 86400000L)), utcTime(new Date(System.currentTimeMillis() + 3650L * 86400000L)));
        byte[] tbs = seq(
                der(0xa0, der(0x02, BigInteger.valueOf(2).toByteArray())),
                der(0x02, BigInteger.valueOf(123456789L).toByteArray()),
                alg, name, validity, name, publicKeyInfo);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(tbs);
        byte[] signature = signer.sign();
        byte[] bitString = der(0x03, concat(new byte[]{0}, signature));
        return seq(tbs, alg, bitString);
    }

    static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    public static void main(String[] args) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        byte[] cert = selfSigned(pair.getPrivate(), pair.getPublic().getEncoded());
        X509Certificate parsed = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new java.io.ByteArrayInputStream(cert));
        System.out.println("subject = " + parsed.getSubjectX500Principal());
        System.out.println("issuer  = " + parsed.getIssuerX500Principal());
        System.out.println("sigAlg  = " + parsed.getSigAlgName());
        System.out.println("notAfter= " + parsed.getNotAfter());
        parsed.verify(pair.getPublic());
        System.out.println("SIGNATURE OK, cert bytes = " + cert.length);
    }
}
