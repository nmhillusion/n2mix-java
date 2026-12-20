package tech.nmhillusion.n2mix.helper.http;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONObject;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import tech.nmhillusion.n2mix.exception.ApiResponseException;
import tech.nmhillusion.n2mix.helper.log.LogHelper;
import tech.nmhillusion.n2mix.model.ApiErrorResponse;
import tech.nmhillusion.n2mix.validator.StringValidator;

import javax.net.ssl.*;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

public class Caller {
    static final Duration defaultTimeout = Duration.ofSeconds(60);
    private static final OkHttpClient __client = getDefaultOkHttpClient();
    private static final List<X509Certificate> ACCEPTED_UNSAFE_CERTIFICATE_LIST = new ArrayList<>();
    private static final OkHttpClient __unsafeClient = getUnsafeOkHttpClient();

    private final HttpHelper httpHelper;
    private Duration timeout = defaultTimeout;
    private boolean trustAllCertificates = false;

    Caller(HttpHelper httpHelper) {
        this.httpHelper = httpHelper;
    }

    static void addAcceptedUnsafeCertificate(X509Certificate certificate) {
        ACCEPTED_UNSAFE_CERTIFICATE_LIST.add(certificate);
    }

    private static OkHttpClient getDefaultOkHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(defaultTimeout)
                .readTimeout(defaultTimeout)
                .writeTimeout(defaultTimeout)
                .build();
    }

    private static OkHttpClient getUnsafeOkHttpClient() {
        try {
            // Create a trust manager that does not validate certificate chains
            final TrustManager[] trustAllCerts = new TrustManager[]{
                    new X509TrustManager() {
                        private void throwIfInvalidCertificateOfException(X509Certificate[] chain) throws CertificateException {
                            if (
                                    Arrays.stream(chain)
                                            .noneMatch(it ->
                                                    ACCEPTED_UNSAFE_CERTIFICATE_LIST.stream()
                                                            .anyMatch(accIt -> accIt.getIssuerX500Principal().equals(it.getIssuerX500Principal()))
                                            )
                                            && !ACCEPTED_UNSAFE_CERTIFICATE_LIST.isEmpty()
                            ) {
                                throw new CertificateException("This certificate is not invalid: " + Arrays.toString(chain));
                            }
                        }

                        @Override
                        public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType)
                                throws CertificateException {
                            throwIfInvalidCertificateOfException(chain);
                        }

                        @Override
                        public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType)
                                throws CertificateException {
                            throwIfInvalidCertificateOfException(chain);
                        }

                        @Override
                        public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                            return ACCEPTED_UNSAFE_CERTIFICATE_LIST.toArray(new X509Certificate[0]);
                        }
                    }
            };

            // Install the all-trusting trust manager
            final SSLContext sslContext = SSLContext.getInstance("SSL");
            sslContext.init(null, trustAllCerts, new java.security.SecureRandom());
            // Create an ssl socket factory with our all-trusting manager
            final SSLSocketFactory sslSocketFactory = sslContext.getSocketFactory();

            OkHttpClient.Builder builder = new OkHttpClient.Builder()
                    .sslSocketFactory(sslSocketFactory, (X509TrustManager) trustAllCerts[0])
                    .hostnameVerifier(new HostnameVerifier() {
                        @Override
                        public boolean verify(String hostname, SSLSession session) {
                            return true;
                        }
                    })
                    .connectTimeout(defaultTimeout)
                    .readTimeout(defaultTimeout)
                    .writeTimeout(defaultTimeout);

            return builder.build();
        } catch (Exception e) {
            LogHelper.getLogger(HttpHelper.class).error(e);
            throw new ApiResponseException(e);
        }
    }

    public Caller setTimeout(Duration timeout) {
        this.timeout = timeout != null ? timeout : defaultTimeout;
        return this;
    }

    public Caller setTrustAllCertificates(boolean trustAllCertificates) {
        this.trustAllCertificates = trustAllCertificates;
        return this;
    }

    public byte[] get(RequestHttpBuilder httpBuilder) throws Exception {
        return httpExecute(httpBuilder, GET);
    }

    public byte[] post(RequestHttpBuilder httpBuilder) throws Exception {
        return httpExecute(httpBuilder, POST);
    }

    public byte[] httpExecute(RequestHttpBuilder httpBuilder, HttpMethod httpMethod) throws Exception {
        final Request request = buildRequestFromMethod(httpMethod, httpBuilder);
        final OkHttpClient httpClient = buildClient();

        try (Response response = httpClient.newCall(request).execute()) {
            final ResponseBody responseBody = response.body();
            if (response.isSuccessful()) {
                return null != responseBody ? responseBody.bytes() : new byte[0];
            }

            //-- Mark: Resolve for case HTTP FAILED
            if (null == responseBody) {
                throw new ApiResponseException(
                        new ApiErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                                "Internal Server Error",
                                httpBuilder.getUrl() + ", method: " + httpMethod + ", responseBody is null"));
            } else {
                String rawResponse = responseBody.string();
                LogHelper.getLogger(httpHelper).debug(httpBuilder.getUrl() + " -> rawResponse: " + rawResponse + "; httpResponse: " + response);
                if (!StringValidator.isBlank(rawResponse)) {
                    JSONObject errorBody = new JSONObject(rawResponse);
                    throw new ApiResponseException(
                            new ApiErrorResponse(
                                    HttpStatus.valueOf(errorBody.getInt("status")),
                                    errorBody.getString("error"),
                                    httpBuilder.getUrl() + ", method: " + httpMethod + ",code: " + response.code() + "," + errorBody.getString("message")));
                } else {
                    throw new ApiResponseException(
                            new ApiErrorResponse(
                                    HttpStatus.valueOf(response.code()),
                                    response.message(),
                                    httpBuilder.getUrl() + ", method: " + httpMethod + ",code: " + response.code() + "," + response.message()));
                }
            }
        }
    }

    public InputStream httpExecuteStream(RequestHttpBuilder httpBuilder, HttpMethod httpMethod) throws Exception {
        final Request request = buildRequestFromMethod(httpMethod, httpBuilder);
        final OkHttpClient httpClient = buildClient();

        final Response response = httpClient.newCall(request).execute();
        final ResponseBody responseBody = response.body();
        if (response.isSuccessful()) {
            if (null == responseBody) {
                response.close();
                return InputStream.nullInputStream();
            }
            return new FilterInputStream(responseBody.byteStream()) {
                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        response.close();
                    }
                }
            };
        }

        try (Response ignored = response) {
            //-- Mark: Resolve for case HTTP FAILED
            if (null == responseBody) {
                throw new ApiResponseException(
                        new ApiErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                                "Internal Server Error",
                                httpBuilder.getUrl() + ", method: " + httpMethod + ", responseBody is null"));
            } else {
                String rawResponse = responseBody.string();
                LogHelper.getLogger(httpHelper).debug(httpBuilder.getUrl() + " -> rawResponse: " + rawResponse + "; httpResponse: " + response);
                if (!StringValidator.isBlank(rawResponse)) {
                    JSONObject errorBody = new JSONObject(rawResponse);
                    throw new ApiResponseException(
                            new ApiErrorResponse(
                                    HttpStatus.valueOf(errorBody.getInt("status")),
                                    errorBody.getString("error"),
                                    httpBuilder.getUrl() + ", method: " + httpMethod + ",code: " + response.code() + "," + errorBody.getString("message")));
                } else {
                    throw new ApiResponseException(
                            new ApiErrorResponse(
                                    HttpStatus.valueOf(response.code()),
                                    response.message(),
                                    httpBuilder.getUrl() + ", method: " + httpMethod + ",code: " + response.code() + "," + response.message()));
                }
            }
        }
    }

    private OkHttpClient buildClient() {
        OkHttpClient client = trustAllCertificates ? __unsafeClient : __client;
        Duration effectiveTimeout = timeout != null ? timeout : defaultTimeout;
        if (!effectiveTimeout.equals(defaultTimeout)) {
            client = client.newBuilder()
                    .connectTimeout(effectiveTimeout)
                    .readTimeout(effectiveTimeout)
                    .writeTimeout(effectiveTimeout)
                    .build();
        }
        return client;
    }

    private Request buildRequestFromMethod(HttpMethod httpMethod, RequestHttpBuilder requestHttpBuilder) {
        if (null == httpMethod) {
            throw new IllegalArgumentException("Unsupported HTTP method: null");
        }

        return requestHttpBuilder.build(httpMethod);
    }
}
