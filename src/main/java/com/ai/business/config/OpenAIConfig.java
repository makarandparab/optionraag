package com.ai.business.config;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.net.ssl.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

@Configuration
public class OpenAIConfig
{
    @Value("${spring.ai.openai-sdk.api-key}")
    private String apiKey;

    @Bean
    public OpenAIClient client()
    {
        OpenAIOkHttpClient.Builder builder = OpenAIOkHttpClient.builder()
                .apiKey(apiKey);

        try
        {
            // Trust all certificates to bypass SSL inspection / proxy issues
            X509TrustManager trustAllCerts = new X509TrustManager()
            {
                @Override
                public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException
                {
                }

                @Override
                public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException
                {
                }

                @Override
                public X509Certificate[] getAcceptedIssuers()
                {
                    return new X509Certificate[0];
                }
            };

            SSLContext sslContext = SSLContext.getInstance("SSL");
            sslContext.init(null, new TrustManager[]{trustAllCerts}, new java.security.SecureRandom());

            builder.sslSocketFactory(sslContext.getSocketFactory());
            builder.trustManager(trustAllCerts);
        builder.hostnameVerifier((hostname, session) -> true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return builder.build();
    }
}

