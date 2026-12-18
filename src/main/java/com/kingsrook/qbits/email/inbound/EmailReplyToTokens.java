/*
 * Copyright (c) 2021-2026 Kingsrook, LLC
 * SPDX-License-Identifier: Apache-2.0
 */

/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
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

package com.kingsrook.qbits.email.inbound;


import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import com.kingsrook.qbits.email.EmailQBitConfig;
import com.kingsrook.qbits.email.api.EmailReplyTarget;
import jakarta.mail.internet.InternetAddress;


/*******************************************************************************
 ** HMAC-SHA256 signed reply-to-record tokens formatted as
 ** {@code <prefix>+<payload>.<sig>@<inboundDomain>}.
 *******************************************************************************/
public final class EmailReplyToTokens
{
   private static final int SIGNATURE_BYTES = 12;



   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private EmailReplyToTokens()
   {
   }



   /*******************************************************************************
    ** Build a signed Reply-To address for the given table and record id, or empty
    ** when inboundDomain or the inbound signing key is not configured.
    *******************************************************************************/
   public static Optional<String> buildAddress(EmailQBitConfig config, String localPrefix, String linkedTableName, String linkedRecordId)
   {
      if(config == null || linkedTableName == null || linkedTableName.isBlank() || linkedRecordId == null || linkedRecordId.isBlank())
      {
         return (Optional.empty());
      }
      String domain = config.getInboundDomain();
      String secret = resolveSecret(config);
      if(domain == null || domain.isBlank() || secret == null || secret.isBlank())
      {
         return (Optional.empty());
      }
      String prefix = (localPrefix == null || localPrefix.isBlank()) ? "reply" : localPrefix.trim().toLowerCase(Locale.ROOT);
      if(!prefix.matches("[a-z0-9._-]{1,32}"))
      {
         throw (new IllegalArgumentException("Invalid reply-to local prefix"));
      }
      if(linkedTableName.length() > 128 || linkedRecordId.length() > 128
         || linkedTableName.contains("|") || linkedRecordId.contains("|")
         || hasControlChar(linkedTableName) || hasControlChar(linkedRecordId))
      {
         throw (new IllegalArgumentException("Linked table and record id cannot contain '|', control characters, or exceed 128 characters"));
      }
      String rawPayload = linkedTableName + "|" + linkedRecordId;
      String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(rawPayload.getBytes(StandardCharsets.UTF_8));
      String signature = sign(encodedPayload, secret);
      return (Optional.of(prefix + "+" + encodedPayload + "." + signature + "@" + domain.trim().toLowerCase(Locale.ROOT)));
   }



   /*******************************************************************************
    ** Verify a signed Reply-To address and decode its linked record target.
    *******************************************************************************/
   public static Optional<EmailReplyTarget> verifyAddress(EmailQBitConfig config, String address)
   {
      if(config == null || address == null || address.isBlank())
      {
         return (Optional.empty());
      }
      String secret = resolveSecret(config);
      if(secret == null || secret.isBlank())
      {
         return (Optional.empty());
      }
      String mailbox = extractMailbox(address);
      if(mailbox == null)
      {
         return (Optional.empty());
      }
      int at = mailbox.lastIndexOf('@');
      if(at <= 0)
      {
         return (Optional.empty());
      }
      String domain = mailbox.substring(at + 1).toLowerCase(Locale.ROOT);
      if(config.getInboundDomain() != null && !config.getInboundDomain().isBlank() && !config.getInboundDomain().trim().equalsIgnoreCase(domain))
      {
         return (Optional.empty());
      }
      String local = mailbox.substring(0, at);
      int plus = local.indexOf('+');
      if(plus < 0 || plus + 1 >= local.length())
      {
         return (Optional.empty());
      }
      String token = local.substring(plus + 1);
      int dot = token.lastIndexOf('.');
      if(dot <= 0 || dot + 1 >= token.length())
      {
         return (Optional.empty());
      }
      String encodedPayload = token.substring(0, dot);
      String suppliedSig = token.substring(dot + 1);
      String expectedSig = sign(encodedPayload, secret);
      if(!MessageDigest.isEqual(suppliedSig.getBytes(StandardCharsets.UTF_8), expectedSig.getBytes(StandardCharsets.UTF_8)))
      {
         return (Optional.empty());
      }
      try
      {
         String decoded = new String(Base64.getUrlDecoder().decode(encodedPayload), StandardCharsets.UTF_8);
         int sep = decoded.indexOf('|');
         if(sep <= 0 || sep + 1 >= decoded.length())
         {
            return (Optional.empty());
         }
         return (Optional.of(new EmailReplyTarget(decoded.substring(0, sep), decoded.substring(sep + 1))));
      }
      catch(IllegalArgumentException e)
      {
         return (Optional.empty());
      }
   }



   /*******************************************************************************
    ** Extract the bare addr-spec from a formatted RFC 5322 mailbox string.
    *******************************************************************************/
   public static String extractMailbox(String address)
   {
      if(address == null || address.isBlank())
      {
         return (null);
      }
      try
      {
         InternetAddress[] parsed = InternetAddress.parse(address, false);
         if(parsed.length > 0 && parsed[0].getAddress() != null)
         {
            return (parsed[0].getAddress().trim());
         }
      }
      catch(Exception e)
      {
         // Fallback to raw trimmed string when an angle-bracketed value is unusual.
      }
      return (address.trim());
   }



   /*******************************************************************************
    ** Resolve the inbound HMAC secret through the configured resolver.
    *******************************************************************************/
   private static String resolveSecret(EmailQBitConfig config)
   {
      String envName = config.getInboundSecretEnvName();
      if(envName == null || envName.isBlank())
      {
         return (null);
      }
      try
      {
         return (config.getSecretResolver().apply(envName));
      }
      catch(RuntimeException e)
      {
         return (null);
      }
   }



   /*******************************************************************************
    ** True when a string contains ASCII control characters.
    *******************************************************************************/
   private static boolean hasControlChar(String value)
   {
      for(int i = 0; i < value.length(); i++)
      {
         char c = value.charAt(i);
         if(c < 0x20 || c == 0x7F)
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    ** Compute a truncated URL-safe HMAC-SHA256 tag (96 bits).
    *******************************************************************************/
   private static String sign(String payload, String secret)
   {
      try
      {
         Mac mac = Mac.getInstance("HmacSHA256");
         mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
         byte[] digest = mac.doFinal(("qbit-email-reply-v1:" + payload).getBytes(StandardCharsets.UTF_8));
         byte[] truncated = new byte[SIGNATURE_BYTES];
         System.arraycopy(digest, 0, truncated, 0, SIGNATURE_BYTES);
         return (Base64.getUrlEncoder().withoutPadding().encodeToString(truncated));
      }
      catch(GeneralSecurityException e)
      {
         throw (new IllegalStateException("HmacSHA256 unavailable", e));
      }
   }
}
