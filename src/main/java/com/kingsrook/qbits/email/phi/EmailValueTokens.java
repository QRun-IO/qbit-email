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

package com.kingsrook.qbits.email.phi;


import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import com.kingsrook.qbits.email.EmailRuntime;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.ClassifiedValueKeySourceMetaData;
import com.kingsrook.qqq.backend.core.actions.permissions.fieldaccess.ClassifiedValueTokens;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;


/*******************************************************************************
 ** Use the instance audit policy when installed, otherwise preserve the Email secret resolver.
 ** Tokens are comparisons, never recoverable snapshots. No secret is retained.
 *******************************************************************************/
public final class EmailValueTokens
{
   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private EmailValueTokens()
   {
   }

   /*******************************************************************************
    ** Core selects the per-record key when a wipe rule applies.
    *******************************************************************************/
   public static String forRecordField(QTableMetaData table, QFieldMetaData field, Serializable pk, Serializable value)
   {
      if(hasAuditPolicy())
      {
         return (ClassifiedValueTokens.forRecordField(table, field, pk, value));
      }
      return (resolverToken(List.of(table.getName(), field.getName(), String.valueOf(pk)), value));
   }

   /*******************************************************************************
    ** Non-record low-entropy inputs cannot yield dictionary-testable tokens.
    *******************************************************************************/
   public static String forContext(List<String> bindingParts, Serializable value)
   {
      if(lowEntropy(value))
      {
         return (changed());
      }
      return (hasAuditPolicy() ? ClassifiedValueTokens.forContext(bindingParts, value) : resolverToken(bindingParts, value));
   }

   /*******************************************************************************
    ** Deliberately non-verifiable marker.
    *******************************************************************************/
   public static String changed()
   {
      return (ClassifiedValueTokens.changed());
   }

   /*******************************************************************************
    ** Verify only a genuine keyed token, with constant-time comparison.
    *******************************************************************************/
   public static boolean verifyRecordField(QTableMetaData table, QFieldMetaData field, Serializable pk, Serializable value, String token)
   {
      if(hasAuditPolicy())
      {
         return (ClassifiedValueTokens.verifyRecordField(table, field, pk, value, token));
      }
      return (matches(token, resolverToken(List.of(table.getName(), field.getName(), String.valueOf(pk)), value)));
   }

   /*******************************************************************************
    ** Verify a context token, never changed or shred markers.
    *******************************************************************************/
   public static boolean verifyContext(List<String> bindingParts, Serializable value, String token)
   {
      if(lowEntropy(value))
      {
         return (false);
      }
      return (hasAuditPolicy() ? ClassifiedValueTokens.verifyContext(bindingParts, value, token) : matches(token, resolverToken(bindingParts, value)));
   }

   /*******************************************************************************
    ** Use the same value representation as the audit log.
    *******************************************************************************/
   public static String canonical(Serializable value)
   {
      return (ClassifiedValueTokens.canonical(value));
   }



   /*******************************************************************************
    ** Never replace a configured instance policy with an Email-specific key.
    *******************************************************************************/
   private static boolean hasAuditPolicy()
   {
      return (ClassifiedValueKeySourceMetaData.of(QContext.getQInstance()) != null);
   }



   /*******************************************************************************
    ** Keep predictable context inputs out of snapshots even when Core has a key.
    *******************************************************************************/
   private static boolean lowEntropy(Serializable value)
   {
      return (value == null || value instanceof Boolean || canonical(value).codePoints().distinct().count() < 4);
   }

   /*******************************************************************************
    ** Construct the versioned HMAC without logging key or input.
    *******************************************************************************/
   private static String resolverToken(List<String> parts, Serializable value)
   {
      try
      {
         String secret = EmailRuntime.config().getSecretResolver().apply("QQQ_AUDIT_HMAC_KEY");
         if(secret == null || secret.isBlank())
         {
            return (changed());
         }
         byte[] key = Base64.getDecoder().decode(secret);
         String keyId = EmailRuntime.config().getSecretResolver().apply("QQQ_AUDIT_HMAC_KEY_ID");
         if(keyId == null || keyId.isBlank())
         {
            keyId = "env1";
         }
         Mac mac = Mac.getInstance("HmacSHA256");
         mac.init(new SecretKeySpec(key, "HmacSHA256"));
         List<String> binding = new ArrayList<>(parts);
         binding.add(canonical(value));
         return ("hmac:v1:" + keyId + ":" + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(mac.doFinal(String.join("\u001f", binding).getBytes(StandardCharsets.UTF_8))));
      }
      catch(Exception e)
      {
         // An unavailable or malformed audit key must not reveal the value.
         return (changed());
      }
   }

   /*******************************************************************************
    ** Compare only HMAC tokens, never sentinel strings.
    *******************************************************************************/
   private static boolean matches(String supplied, String computed)
   {
      return (supplied != null && supplied.startsWith("hmac:v1:") && computed.startsWith("hmac:v1:")
         && MessageDigest.isEqual(supplied.getBytes(StandardCharsets.UTF_8), computed.getBytes(StandardCharsets.UTF_8)));
   }
}
