/*
 * Copyright (c) 2021-2025 Kingsrook, LLC
 * SPDX-License-Identifier: Apache-2.0
 */

/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2025.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kingsrook.qbits.email.tracking;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLSession;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.kingsrook.qbits.email.H2Support;
import com.kingsrook.qbits.email.metadata.EmailTables;
import com.kingsrook.qbits.email.support.SystemWrites;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.json.JSONObject;

/*******************************************************************************
 ** Synthetic provider and crypto fixtures, always non-production.
 *******************************************************************************/
public final class TrackingTestSupport
{
   public static final Instant NOW = Instant.parse("2026-10-13T12:05:00Z");
   public static final String SECRET = "test-only-webhook-secret";
   public static final String TOPIC = "arn:aws:sns:us-east-1:123456789012:email-events";

   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private TrackingTestSupport()
   {
   }

   /*******************************************************************************
    ** Load a synthetic JSON fixture from the classpath.
    *******************************************************************************/
   public static String resource(String name) throws Exception
   {
      try(var stream = TrackingTestSupport.class.getResourceAsStream(name))
      {
         return (new String(stream.readAllBytes(), StandardCharsets.UTF_8));
      }
   }

   /*******************************************************************************
    ** Configure a fully valid provider row without resolving its sending key.
    *******************************************************************************/
   public static QRecord provider(String kind) throws Exception
   {
      return (H2Support.insert(EmailTables.PROVIDER, new QRecord().withValue("name", kind.toLowerCase(java.util.Locale.ROOT))
         .withValue("kind", kind).withValue("enabled", true).withValue("isDefault", H2Support.all(EmailTables.PROVIDER).isEmpty())
         .withValue("fromAddress", "sender@example.com").withValue("sendingDomain", "example.com").withValue("region", "SES".equals(kind) ? "us-east-1" : "US")
         .withValue("secretEnvName", switch(kind)
         {
            case "POSTMARK" -> "POSTMARK_SERVER_TOKEN";
            case "SENDGRID" -> "SENDGRID_API_KEY";
            case "MAILGUN" -> "MAILGUN_API_KEY";
            default -> null;
         })
         .withValue("webhookSecretEnvName", switch(kind)
         {
            case "POSTMARK" -> "POSTMARK_WEBHOOK_PASSWORD";
            case "SENDGRID" -> "SENDGRID_WEBHOOK_PUBLIC_KEY";
            case "MAILGUN" -> "MAILGUN_WEBHOOK_SIGNING_KEY";
            default -> null;
         })
         .withValue("snsTopicArn", TOPIC)));
   }

   /*******************************************************************************
    ** Persist an accepted outbox row through the same authorized scope as delivery.
    *******************************************************************************/
   public static QRecord message(QRecord provider) throws Exception
   {
      return (SystemWrites.insertOne(EmailTables.MESSAGE, new QRecord().withValue("providerId", provider.getValue("id"))
         .withValue("providerMessageId", "provider-message-1").withValue("status", "SENT").withValue("category", "MARKETING")
         .withValue("toAddresses", "recipient@example.com").withValue("sentDate", NOW.minusSeconds(600))));
   }

   /*******************************************************************************
    ** Generate the SNS fixture only for tests that need it. The key stays in memory.
    *******************************************************************************/
   private static class SnsCertificate
   {
      private static final PrivateKey KEY;
      private static final String     PEM;

      static
      {
         try
         {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            KEY = pair.getPrivate();
            X500Name name = new X500Name("CN=Synthetic SNS fixture");
            var builder = new JcaX509v3CertificateBuilder(name, BigInteger.ONE, Date.from(NOW.minusSeconds(3600)),
               Date.from(NOW.plusSeconds(3600)), name, pair.getPublic());
            byte[] certificate = builder.build(new JcaContentSignerBuilder("SHA256withRSA").build(KEY)).getEncoded();
            PEM = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(certificate) + "\n-----END CERTIFICATE-----\n";
         }
         catch(Exception e)
         {
            throw (new ExceptionInInitializerError(e));
         }
      }
   }



   /*******************************************************************************
    ** The fake HTTP endpoint supplies the public certificate to the verifier.
    *******************************************************************************/
   public static String certificatePem()
   {
      return (SnsCertificate.PEM);
   }



   /*******************************************************************************
    ** Verify against a fixed instant within the generated certificate's validity.
    *******************************************************************************/
   public static Instant certificateTime()
   {
      return (NOW);
   }

   /*******************************************************************************
    ** Sign independently using AWS's required order, not the implementation helper.
    *******************************************************************************/
   public static JSONObject signSns(JSONObject payload) throws Exception
   {
      return (signSns(payload, certificateTime()));
   }

   /*******************************************************************************
    ** Sign with an explicit envelope Timestamp (the verifier enforces freshness).
    *******************************************************************************/
   public static JSONObject signSns(JSONObject payload, Instant timestamp) throws Exception
   {
      payload.put("Timestamp", timestamp.toString());
      List<String> fields = "Notification".equals(payload.getString("Type")) ? List.of("Message", "MessageId", "Subject", "Timestamp", "TopicArn", "Type")
         : List.of("Message", "MessageId", "SubscribeURL", "Timestamp", "Token", "TopicArn", "Type");
      StringBuilder canonical = new StringBuilder();
      for(String field : fields)
      {
         if(payload.has(field))
         {
            canonical.append(field).append('\n').append(payload.getString(field)).append('\n');
         }
      }
      Signature signer = Signature.getInstance("1".equals(payload.getString("SignatureVersion")) ? "SHA1withRSA" : "SHA256withRSA");
      signer.initSign(SnsCertificate.KEY);
      signer.update(canonical.toString().getBytes(StandardCharsets.UTF_8));
      return (payload.put("Signature", Base64.getEncoder().encodeToString(signer.sign())));
   }

   /*******************************************************************************
    ** Sign Mailgun's timestamp and nonce with a clearly test-only HMAC key.
    *******************************************************************************/
   public static JSONObject signMailgun(JSONObject body, String nonce, Instant now) throws Exception
   {
      String timestamp = Long.toString(now.getEpochSecond());
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      body.put("signature", new JSONObject().put("timestamp", timestamp).put("token", nonce)
         .put("signature", java.util.HexFormat.of().formatHex(mac.doFinal((timestamp + nonce).getBytes(StandardCharsets.UTF_8)))));
      return (body);
   }

   /*******************************************************************************
    ** Memory-only HTTP response for the existing EmailHttp seam.
    *******************************************************************************/
   public static HttpResponse<String> response(HttpRequest request, int status, String body)
   {
      return (new HttpResponse<>()
      {
         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public int statusCode()
         {
            return (status);
         }

         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public HttpRequest request()
         {
            return (request);
         }

         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public Optional<HttpResponse<String>> previousResponse()
         {
            return (Optional.empty());
         }

         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public HttpHeaders headers()
         {
            return (HttpHeaders.of(Map.of(), (a, b) -> true));
         }

         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public String body()
         {
            return (body);
         }

         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public Optional<SSLSession> sslSession()
         {
            return (Optional.empty());
         }

         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public URI uri()
         {
            return (request.uri());
         }

         /*******************************************************************************
          ** Test adapter implementation.
          *******************************************************************************/
         @Override
         public java.net.http.HttpClient.Version version()
         {
            return (java.net.http.HttpClient.Version.HTTP_1_1);
         }

      });
   }
}
