package com.intra.wellness.network;

import android.os.Build;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import okhttp3.ConnectionSpec;
import okhttp3.OkHttpClient;
import okhttp3.TlsVersion;
import okhttp3.logging.HttpLoggingInterceptor;

public class SupabaseConfig {
    public static final String PROJECT_REF = "txihgtzhiovkkrqjziwf";
    public static final String SUPABASE_BASE_URL = "https://txihgtzhiovkkrqjziwf.supabase.co";
    public static final String REST_URL = "https://txihgtzhiovkkrqjziwf.supabase.co/rest/v1/";
    public static final String SUPABASE_URL = "https://txihgtzhiovkkrqjziwf.supabase.co";

    public static final String SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InR4aWhndHpoaW92a2tycWp6aXdmIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODk5OTU1NTIsImV4cCI6MjEwNTU3MTU1Mn0.nXJ_ZEDiyX1Ofcs4zHhBAq7MAeLgQ5fN2N6bAvPA8us";

    private static OkHttpClient client;

    public static synchronized OkHttpClient getClient() {
        if (client == null) {
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.setLevel(HttpLoggingInterceptor.Level.BODY);

            OkHttpClient.Builder builder = new OkHttpClient.Builder()
                    .addInterceptor(logging)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS);

            if (Build.VERSION.SDK_INT >= 21 && Build.VERSION.SDK_INT <= 22) {
                try {
                    SSLContext sc = SSLContext.getInstance("TLSv1.2");
                    sc.init(null, null, null);
                    TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                    tmf.init((KeyStore) null);
                    TrustManager[] trustManagers = tmf.getTrustManagers();
                    if (trustManagers.length > 0 && trustManagers[0] instanceof X509TrustManager) {
                        builder.sslSocketFactory(new TLSSocketFactory(sc.getSocketFactory()), (X509TrustManager) trustManagers[0]);
                    }
                } catch (Exception ignored) {}
            }

            client = builder.build();
        }
        return client;
    }
}
