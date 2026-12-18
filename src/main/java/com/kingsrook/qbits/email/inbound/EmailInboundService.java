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


import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import com.kingsrook.qbits.email.EmailQBitConfig;
import com.kingsrook.qbits.email.EmailRuntime;
import com.kingsrook.qbits.email.api.EmailInboundAttachment;
import com.kingsrook.qbits.email.api.EmailInboundHandler;
import com.kingsrook.qbits.email.api.EmailInboundIngestRequest;
import com.kingsrook.qbits.email.api.EmailInboundMessage;
import com.kingsrook.qbits.email.api.EmailInboundResult;
import com.kingsrook.qbits.email.api.EmailReplyTarget;
import com.kingsrook.qbits.email.metadata.EmailTables;
import com.kingsrook.qbits.email.support.EmailStore;
import com.kingsrook.qbits.email.support.SystemWrites;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.data.QRecord;


/*******************************************************************************
 ** Persists inbound emails into {@code email_inbound}, resolves threading via
 ** signed Reply-To tokens or RFC In-Reply-To / References headers, and invokes
 ** registered {@link EmailInboundHandler}s.
 *******************************************************************************/
public final class EmailInboundService
{
   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private EmailInboundService()
   {
   }



   /*******************************************************************************
    ** Persist an inbound email (deduplicating on rfcMessageId), resolve threading
    ** and route to registered handlers.
    *******************************************************************************/
   public static EmailInboundResult ingest(EmailInboundIngestRequest request) throws QException
   {
      EmailQBitConfig config = EmailRuntime.config();
      if(config == null)
      {
         throw (new QException("Email qbit is not installed"));
      }
      if(request == null || request.getFromAddress() == null || request.getFromAddress().isBlank())
      {
         throw (new IllegalArgumentException("Inbound email requires a sender address"));
      }
      String normalizedFrom = EmailReplyToTokens.extractMailbox(request.getFromAddress());
      if(normalizedFrom == null || normalizedFrom.isBlank() || containsControlChar(normalizedFrom))
      {
         throw (new IllegalArgumentException("Inbound email requires a valid sender address"));
      }
      String digest = EmailInboundParser.sha256((normalizedFrom + "\u0000" + nonNull(request.getSubject()) + "\u0000" + nonNull(request.getTextBody())).getBytes(StandardCharsets.UTF_8));
      String rfcMessageId = normalizeMessageId(request.getRfcMessageId(), digest);
      List<QRecord> existing = SystemWrites.query(EmailTables.INBOUND, EmailStore.equal("rfcMessageId", rfcMessageId));
      if(!existing.isEmpty())
      {
         QRecord row = existing.getFirst();
         return (new EmailInboundResult(row.getValueInteger("id"), EmailInboundResult.Outcome.DUPLICATE,
            row.getValueString("routedTableName"), row.getValueString("routedRecordId"), "Duplicate rfcMessageId"));
      }
      Integer providerId = null;
      if(request.getProviderName() != null && !request.getProviderName().isBlank())
      {
         List<QRecord> providers = SystemWrites.query(EmailTables.PROVIDER, EmailStore.equal("name", request.getProviderName()));
         if(!providers.isEmpty())
         {
            providerId = providers.getFirst().getValueInteger("id");
         }
      }
      String stripped = request.getStrippedTextBody() != null && !request.getStrippedTextBody().isBlank()
         ? request.getStrippedTextBody().trim() : EmailInboundParser.stripQuotedReply(request.getTextBody());
      Instant now = EmailRuntime.clock().instant();
      Instant received = request.getReceivedDate() == null ? now : request.getReceivedDate();
      QRecord row = new QRecord()
         .withValue("providerId", providerId)
         .withValue("sourceKind", request.getSourceKind() == null ? "API" : request.getSourceKind().toUpperCase(Locale.ROOT))
         .withValue("rfcMessageId", rfcMessageId)
         .withValue("inReplyTo", truncate(stripControlChars(request.getInReplyTo()), 500))
         .withValue("referencesHeader", stripControlChars(request.getReferences()))
         .withValue("fromAddress", truncate(normalizedFrom, 500))
         .withValue("fromName", truncate(stripControlChars(request.getFromName()), 500))
         .withValue("toAddresses", String.join(",", request.getToAddresses()))
         .withValue("ccAddresses", String.join(",", request.getCcAddresses()))
         .withValue("subject", request.getSubject() == null ? "" : stripControlChars(request.getSubject()))
         .withValue("textBody", request.getTextBody())
         .withValue("strippedTextBody", stripped)
         .withValue("htmlBody", request.getHtmlBody())
         .withValue("autoSubmitted", request.isAutoSubmitted())
         .withValue("spamVerdict", truncate(stripControlChars(request.getSpamVerdict()), 500))
         .withValue("status", "NEW")
         .withValue("payloadSha256", digest)
         .withValue("receivedDate", received);
      QRecord inserted;
      try
      {
         var insertOut = SystemWrites.insert(EmailTables.INBOUND, List.of(row), null);
         if(insertOut.getRecords() == null || insertOut.getRecords().isEmpty())
         {
            List<QRecord> race = SystemWrites.query(EmailTables.INBOUND, EmailStore.equal("rfcMessageId", rfcMessageId));
            if(!race.isEmpty())
            {
               QRecord winner = race.getFirst();
               return (new EmailInboundResult(winner.getValueInteger("id"), EmailInboundResult.Outcome.DUPLICATE,
                  winner.getValueString("routedTableName"), winner.getValueString("routedRecordId"), "Duplicate rfcMessageId"));
            }
            throw (new QException("Failed to persist inbound email"));
         }
         inserted = insertOut.getRecords().getFirst();
      }
      catch(QException | RuntimeException e)
      {
         List<QRecord> race = SystemWrites.query(EmailTables.INBOUND, EmailStore.equal("rfcMessageId", rfcMessageId));
         if(!race.isEmpty())
         {
            QRecord winner = race.getFirst();
            return (new EmailInboundResult(winner.getValueInteger("id"), EmailInboundResult.Outcome.DUPLICATE,
               winner.getValueString("routedTableName"), winner.getValueString("routedRecordId"), "Duplicate rfcMessageId"));
         }
         throw (e);
      }
      return (route(inserted, request.getProviderName(), request.getAttachments(), config));
   }



   /*******************************************************************************
    ** Re-run routing for an existing NEW or UNMATCHED inbound row.
    *******************************************************************************/
   public static EmailInboundResult reprocess(Integer inboundId) throws QException
   {
      EmailQBitConfig config = EmailRuntime.config();
      if(config == null)
      {
         throw (new QException("Email qbit is not installed"));
      }
      QRecord row = EmailStore.get(EmailTables.INBOUND, inboundId, null);
      if(row == null)
      {
         return (new EmailInboundResult(inboundId, EmailInboundResult.Outcome.UNMATCHED, null, null, "Inbound row not found"));
      }
      String providerName = null;
      if(row.getValueInteger("providerId") != null)
      {
         QRecord provider = EmailStore.get(EmailTables.PROVIDER, row.getValueInteger("providerId"), null);
         providerName = provider == null ? null : provider.getValueString("name");
      }
      return (route(row, providerName, List.of(), config));
   }



   /*******************************************************************************
    ** Resolve threading and dispatch to table-specific then catch-all handlers.
    *******************************************************************************/
   private static EmailInboundResult route(QRecord row, String providerName, List<EmailInboundAttachment> attachments, EmailQBitConfig config) throws QException
   {
      Integer inboundId = row.getValueInteger("id");
      List<String> to = splitAddresses(row.getValueString("toAddresses"));
      List<String> cc = splitAddresses(row.getValueString("ccAddresses"));
      ThreadMatch match = matchThread(config, to, cc, row.getValueString("inReplyTo"), row.getValueString("referencesHeader"));
      EmailInboundMessage message = new EmailInboundMessage(
         inboundId,
         row.getValueString("sourceKind"),
         providerName,
         row.getValueString("rfcMessageId"),
         row.getValueString("inReplyTo"),
         row.getValueString("referencesHeader"),
         row.getValueString("fromAddress"),
         row.getValueString("fromName"),
         to,
         cc,
         row.getValueString("subject"),
         row.getValueString("textBody"),
         row.getValueString("strippedTextBody"),
         row.getValueString("htmlBody"),
         Boolean.TRUE.equals(row.getValueBoolean("autoSubmitted")),
         row.getValueInstant("receivedDate"),
         match.linkedTableName(),
         match.linkedRecordId(),
         match.outboundMessageId(),
         attachments);

      EmailInboundResult finalResult = null;
      List<EmailInboundHandler> candidates = new ArrayList<>();
      if(match.linkedTableName() != null)
      {
         candidates.addAll(config.getInboundHandlersForTable(match.linkedTableName()));
      }
      candidates.addAll(config.getCatchAllInboundHandlers());
      for(EmailInboundHandler handler : candidates)
      {
         try
         {
            EmailInboundResult result = handler.handle(message);
            if(result != null && result.outcome() != EmailInboundResult.Outcome.UNMATCHED)
            {
               finalResult = result.withInboundId(inboundId);
               break;
            }
         }
         catch(QException | RuntimeException e)
         {
            SystemWrites.updateOne(EmailTables.INBOUND, new QRecord()
               .withValue("id", inboundId)
               .withValue("status", "UNMATCHED")
               .withValue("matchedMessageId", match.outboundMessageId())
               .withValue("routeNote", truncate("Handler error: " + e.getClass().getSimpleName(), 500))
               .withValue("processedDate", EmailRuntime.clock().instant()));
            throw (e);
         }
      }
      if(finalResult == null)
      {
         finalResult = new EmailInboundResult(inboundId, EmailInboundResult.Outcome.UNMATCHED, match.linkedTableName(), match.linkedRecordId(),
            candidates.isEmpty() ? "No inbound handler registered" : "No handler matched this message");
      }
      String status = finalResult.outcome() == EmailInboundResult.Outcome.DUPLICATE ? "ROUTED" : finalResult.outcome().name();
      SystemWrites.updateOne(EmailTables.INBOUND, new QRecord()
         .withValue("id", inboundId)
         .withValue("status", status)
         .withValue("routedTableName", truncate(finalResult.routedTableName(), 500))
         .withValue("routedRecordId", truncate(finalResult.routedRecordId(), 500))
         .withValue("matchedMessageId", match.outboundMessageId())
         .withValue("routeNote", truncate(finalResult.note(), 500))
         .withValue("processedDate", EmailRuntime.clock().instant()));
      return (finalResult);
   }



   /*******************************************************************************
    ** Match a reply via verified Reply-To token first, then In-Reply-To / References
    ** against outbound email_message.rfcMessageId.
    *******************************************************************************/
   private static ThreadMatch matchThread(EmailQBitConfig config, List<String> to, List<String> cc, String inReplyTo, String references) throws QException
   {
      List<String> recipients = new ArrayList<>(to);
      recipients.addAll(cc);
      for(String recipient : recipients)
      {
         Optional<EmailReplyTarget> target = EmailReplyToTokens.verifyAddress(config, recipient);
         if(target.isPresent())
         {
            return (new ThreadMatch(target.get().linkedTableName(), target.get().linkedRecordId(), null));
         }
      }
      List<String> candidateIds = new ArrayList<>(EmailInboundParser.extractMessageIds(inReplyTo));
      List<String> refIds = EmailInboundParser.extractMessageIds(references);
      for(int i = refIds.size() - 1; i >= 0; i--)
      {
         if(!candidateIds.contains(refIds.get(i)))
         {
            candidateIds.add(refIds.get(i));
         }
      }
      for(String candidateId : candidateIds)
      {
         List<QRecord> matched = SystemWrites.query(EmailTables.MESSAGE, EmailStore.equal("rfcMessageId", candidateId));
         if(!matched.isEmpty())
         {
            QRecord out = matched.getFirst();
            return (new ThreadMatch(out.getValueString("linkedTableName"), out.getValueString("linkedRecordId"), out.getValueInteger("id")));
         }
      }
      return (new ThreadMatch(null, null, null));
   }



   /*******************************************************************************
    ** Resolved thread match.
    *******************************************************************************/
   private record ThreadMatch(String linkedTableName, String linkedRecordId, Integer outboundMessageId)
   {
   }



   /*******************************************************************************
    ** Ensure every inbound message has a unique non-blank RFC Message-ID.
    *******************************************************************************/
   private static String normalizeMessageId(String supplied, String digest)
   {
      if(supplied != null && !supplied.isBlank())
      {
         String trimmed = supplied.trim();
         return (truncate(trimmed.startsWith("<") && trimmed.endsWith(">") ? trimmed : "<" + trimmed + ">", 500));
      }
      return ("<inbound-" + (digest == null ? UUID.randomUUID() : digest.substring(0, 32)) + "@qbit-email.local>");
   }



   /*******************************************************************************
    ** Split comma-separated stored address lists.
    *******************************************************************************/
   private static List<String> splitAddresses(String raw)
   {
      if(raw == null || raw.isBlank())
      {
         return (List.of());
      }
      List<String> result = new ArrayList<>();
      for(String part : raw.split(","))
      {
         if(!part.isBlank())
         {
            result.add(part.trim());
         }
      }
      return (result);
   }



   /*******************************************************************************
    ** Cap string length to match column limits.
    *******************************************************************************/
   private static String truncate(String value, int max)
   {
      if(value == null)
      {
         return (null);
      }
      return (value.length() <= max ? value : value.substring(0, max));
   }



   /*******************************************************************************
    ** True when a string contains ASCII control characters.
    *******************************************************************************/
   private static boolean containsControlChar(String value)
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
    ** Strip CR, LF and NUL from stored single-line header metadata.
    *******************************************************************************/
   private static String stripControlChars(String value)
   {
      if(value == null)
      {
         return (null);
      }
      return (value.replace("\r", "").replace("\n", "").replace("\0", ""));
   }



   /*******************************************************************************
    ** Replace null with empty string.
    *******************************************************************************/
   private static String nonNull(String value)
   {
      return (value == null ? "" : value);
   }
}
