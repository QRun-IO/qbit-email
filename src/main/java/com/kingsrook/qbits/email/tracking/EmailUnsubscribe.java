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


import java.nio.charset.StandardCharsets;
import com.kingsrook.qbits.email.EmailRuntime;
import com.kingsrook.qbits.email.metadata.EmailTables;
import com.kingsrook.qbits.email.render.EmailUnsubscribeLinks;
import com.kingsrook.qbits.email.support.EmailStore;
import com.kingsrook.qbits.email.template.EmailTemplateEngine;
import com.kingsrook.qqq.backend.core.actions.QBackendTransaction;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.update.UpdateInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import org.json.JSONObject;


/*******************************************************************************
 ** Stateless token validation and atomic, idempotent category opt-out.
 *******************************************************************************/
public final class EmailUnsubscribe
{
   /*******************************************************************************
    ** Resolve the signed message and its single recipient, without writes.
    *******************************************************************************/
   public QRecord resolve(String token) throws QException
   {
      return (resolve(token, null));
   }

   /*******************************************************************************
    ** Recheck the binding against the same transaction used for suppression.
    *******************************************************************************/
   private QRecord resolve(String token, QBackendTransaction transaction) throws QException
   {
      JSONObject payload = EmailUnsubscribeLinks.verify(token);
      if(payload == null)
      {
         return (null);
      }
      try
      {
         QRecord message = EmailStore.get(EmailTables.MESSAGE, Integer.valueOf(payload.getString("messageId")), transaction);
         if(message == null || !payload.getString("category").equals(message.getValueString("category")))
         {
            return (null);
         }
         String recipient = EmailUnsubscribeLinks.recipient(message.getValueString("toAddresses"), message.getValueString("ccAddresses"), message.getValueString("bccAddresses"));
         String hash = payload.getString("addressHash");
         // Safe legacy links remain valid only after the single-mailbox check above.
         String legacyEnvelope = message.getValueString("toAddresses") + "," + message.getValueString("ccAddresses") + "," + message.getValueString("bccAddresses");
         boolean matches = WebhookVerification.equal(hash, WebhookVerification.hash(recipient.getBytes(StandardCharsets.UTF_8)))
            || WebhookVerification.equal(hash, WebhookVerification.hash(legacyEnvelope.getBytes(StandardCharsets.UTF_8)));
         return (matches ? message : null);
      }
      catch(IllegalArgumentException | org.json.JSONException e)
      {
         return (null);
      }
   }

   /*******************************************************************************
    ** Opt out only the signed mailbox; reject changed or multi-recipient envelopes.
    ** Never display those addresses on the public page or emit them to logs.
    *******************************************************************************/
   public void unsubscribe(String token) throws QException
   {
      QRecord initial = resolve(token);
      if(initial == null)
      {
         throw (new IllegalArgumentException("Invalid unsubscribe link"));
      }
      try(QBackendTransaction tx = QBackendTransaction.openFor(new UpdateInput(EmailTables.PROVIDER)))
      {
         EmailTrackingStore.lock(initial.getValueInteger("providerId"), tx);
         QRecord message = resolve(token, tx);
         if(message == null || !initial.getValueInteger("providerId").equals(message.getValueInteger("providerId")))
         {
            throw (new IllegalArgumentException("Invalid unsubscribe link"));
         }
         String recipient = EmailUnsubscribeLinks.recipient(message.getValueString("toAddresses"), message.getValueString("ccAddresses"), message.getValueString("bccAddresses"));
         String key = "unsubscribe:" + message.getValueInteger("id") + ":" + WebhookVerification.hash(recipient.getBytes(StandardCharsets.UTF_8));
         var event = new EmailEventParser.Event(key, message.getValueString("id"), null, "UNSUBSCRIBED", null, recipient, EmailRuntime.clock().instant(), null, null);
         QRecord stored = EmailTrackingStore.event(message, event, key, tx);
         if(stored == null)
         {
            stored = com.kingsrook.qbits.email.support.SystemWrites.query(EmailTables.EVENT, EmailStore.equal("eventKey", key), tx).getFirst();
         }
         EmailTrackingStore.suppress(message, stored, message.getValueString("category"), "UNSUBSCRIBE", tx);
         tx.commit();
      }
   }

   /*******************************************************************************
    ** Self-contained accessible, brand-styled page; an empty form action posts to this same URL.
    *******************************************************************************/
   public String page(QRecord message, boolean confirmed) throws QException
   {
      QRecord brand = message.getValueInteger("brandId") == null ? null : EmailStore.get(EmailTables.BRAND, message.getValueInteger("brandId"), null);
      if(brand == null)
      {
         brand = com.kingsrook.qbits.email.render.EmailBrands.resolve(null, null);
      }
      String label = brand.getValueString("label") == null || brand.getValueString("label").isBlank()
         ? EmailRuntime.config().getAppLabel() : brand.getValueString("label");
      String bg = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "backgroundColor");
      String fg = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "textColor");
      String primary = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "primaryColor");
      String btnText = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "buttonTextColor");
      String darkBg = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "darkBackgroundColor");
      String darkFg = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "darkTextColor");
      String darkPrimary = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "darkPrimaryColor");
      String darkBtnText = com.kingsrook.qbits.email.render.ContrastCheck.color(brand, "darkButtonTextColor");
      String postal = brand.getValueString("postalAddress");
      String category = "MARKETING".equals(message.getValueString("category")) ? "Marketing" : "Notification";
      String question = confirmed ? "You are unsubscribed from " + category + " email from " + label + "."
         : "Unsubscribe from " + category + " email from " + label + "?";
      String postalHtml = (postal == null || postal.isBlank()) ? ""
         : "<footer style=\"margin-top:32px;padding-top:16px;border-top:1px solid currentColor;opacity:0.7;font-size:13px\">"
            + EmailTemplateEngine.escape(postal) + "</footer>";
      return ("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
         + "<meta name=\"color-scheme\" content=\"light dark\"><title>Email preferences</title><style>"
         + ":root{color-scheme:light dark}*{box-sizing:border-box}body{margin:0;padding:20px;font:18px/1.5 system-ui;background:" + bg + ";color:" + fg + "}"
         + "main{max-width:560px;margin:40px auto;overflow-wrap:anywhere}h1{font-size:1.5rem}button{max-width:100%;padding:12px 20px;font:inherit;background:" + primary + ";color:" + btnText + ";border:0;border-radius:6px;cursor:pointer}"
         + "@media(prefers-color-scheme:dark){body{background:" + darkBg + ";color:" + darkFg + "}button{background:" + darkPrimary + ";color:" + darkBtnText + "}}</style></head><body><main><p><strong>"
         + EmailTemplateEngine.escape(label) + "</strong></p><h1>" + EmailTemplateEngine.escape(question) + "</h1>"
         + (confirmed ? "" : "<form method=\"post\"><input type=\"hidden\" name=\"confirm\" value=\"unsubscribe\"><button type=\"submit\">Unsubscribe</button></form>")
         + postalHtml + "</main></body></html>");
   }
}
