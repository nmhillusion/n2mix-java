package tech.nmhillusion.n2mix.helper.http;

import org.springframework.http.HttpMethod;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.Map;

public class HttpHelper {

    public static void addAcceptedUnsafeCertificate(X509Certificate certificate) {
        Caller.addAcceptedUnsafeCertificate(certificate);
    }

    public static String buildParamsStringFromMap(Map<String, String> params) {
        String data = "";
        StringBuilder stringBuilder = new StringBuilder();
        params.forEach((key, value) -> {
            String strValue = String.valueOf(value);
            String encodedValue = null == value ? "" : URLEncoder.encode(strValue, StandardCharsets.UTF_8);
            stringBuilder.append(key).append("=").append(encodedValue).append("&");
        });

        if (!stringBuilder.isEmpty()) {
            data = stringBuilder.substring(0, stringBuilder.length() - 1);
        }

        return data;
    }

    public Caller newCaller() {
        return new Caller(this);
    }

    /**
     * Default must be verify certificates
     */
    public byte[] post(RequestHttpBuilder httpBuilder) throws Exception {
        return post(httpBuilder, false);
    }

    public byte[] post(RequestHttpBuilder httpBuilder, boolean trustAllCertificates) throws Exception {
        return newCaller().setTrustAllCertificates(trustAllCertificates).post(httpBuilder);
    }

    public byte[] get(RequestHttpBuilder httpBuilder) throws Exception {
        return get(httpBuilder, false);
    }

    public byte[] get(RequestHttpBuilder httpBuilder, boolean trustAllCertificates) throws Exception {
        return newCaller().setTrustAllCertificates(trustAllCertificates).get(httpBuilder);
    }

    public byte[] httpExecute(RequestHttpBuilder httpBuilder, HttpMethod httpMethod, boolean trustAllCertificates) throws Exception {
        return newCaller().setTrustAllCertificates(trustAllCertificates).httpExecute(httpBuilder, httpMethod);
    }

    public InputStream httpExecuteStream(RequestHttpBuilder httpBuilder, HttpMethod httpMethod, boolean trustAllCertificates) throws Exception {
        return newCaller().setTrustAllCertificates(trustAllCertificates).httpExecuteStream(httpBuilder, httpMethod);
    }
}
