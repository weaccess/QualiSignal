package fr.weaccess.terrain;

import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import org.jivesoftware.smack.util.TLSUtils;
import org.junit.Test;
import static org.junit.Assert.assertThrows;

public class SmackTlsTest {
    @Test public void debuggingTrustManagerCannotBypassCertificateChecks(){
        var manager=new TLSUtils.AcceptAllTrustManager();
        X509Certificate[] untrusted=new X509Certificate[0];
        assertThrows(CertificateException.class,()->manager.checkServerTrusted(untrusted,"RSA"));
        assertThrows(CertificateException.class,()->manager.checkClientTrusted(untrusted,"RSA"));
    }
}
