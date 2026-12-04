import java.io.File;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

public final class TrustStore17Smoke {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            throw new IllegalArgumentException("Expected the path to the target JDK's cacerts file");
        }

        KeyStore cacerts = KeyStore.getInstance(new File(args[0]), (char[]) null);
        Set<X509Certificate> expected = new HashSet<>();
        for (Enumeration<String> aliases = cacerts.aliases(); aliases.hasMoreElements();) {
            String alias = aliases.nextElement();
            if (cacerts.isCertificateEntry(alias) && cacerts.getCertificate(alias) instanceof X509Certificate certificate) {
                expected.add(certificate);
            }
        }

        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init((KeyStore) null);
        Set<X509Certificate> actual = new HashSet<>();
        for (TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509TrustManager trustManager) {
                actual.addAll(Arrays.asList(trustManager.getAcceptedIssuers()));
            }
        }
        if (expected.isEmpty() || !actual.equals(expected)) {
            throw new AssertionError("Expected " + expected.size() + " trust anchors from the target JDK, found " + actual.size());
        }
        System.out.println("Java 17 default trust store matches the target JDK");
    }
}
