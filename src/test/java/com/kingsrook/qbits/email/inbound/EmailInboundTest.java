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
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import com.kingsrook.qbits.email.H2Support;
import com.kingsrook.qbits.email.api.EmailApi;
import com.kingsrook.qbits.email.api.EmailApiCategory;
import com.kingsrook.qbits.email.api.EmailApiRequest;
import com.kingsrook.qbits.email.api.EmailApiResult;
import com.kingsrook.qbits.email.api.EmailApiStatus;
import com.kingsrook.qbits.email.api.EmailInboundAttachment;
import com.kingsrook.qbits.email.api.EmailInboundIngestRequest;
import com.kingsrook.qbits.email.api.EmailInboundMessage;
import com.kingsrook.qbits.email.api.EmailInboundResult;
import com.kingsrook.qbits.email.api.EmailReplyTarget;
import com.kingsrook.qbits.email.delivery.EmailDispatcher;
import com.kingsrook.qbits.email.metadata.EmailTables;
import com.kingsrook.qbits.email.support.EmailStore;
import com.kingsrook.qbits.email.transport.EmailEnvelope;
import com.kingsrook.qbits.email.transport.EmailTransportRegistry;
import com.kingsrook.qbits.email.transport.EmailTransportResult;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** End-to-end tests for outbound threading headers, signed Reply-To tokens,
 ** quote stripping, loop detection, provider payload parsers, inbound routing
 ** and reprocessing.
 *******************************************************************************/
class EmailInboundTest
{
   /*******************************************************************************
    ** Clear thread-local QContext after each test.
    *******************************************************************************/
   @AfterEach
   void cleanup()
   {
      QContext.clear();
   }



   /*******************************************************************************
    ** Outbound requests persist In-Reply-To / References and emit them in the
    ** transport envelope; invalid multi-line headers are refused.
    *******************************************************************************/
   @Test
   void outboundThreadingHeadersArePersistedAndEmitted() throws Exception
   {
      List<EmailEnvelope> captured = new ArrayList<>();
      EmailTransportRegistry registry = new EmailTransportRegistry().withTransport("SMTP", (env, settings) ->
      {
         captured.add(env);
         return (new EmailTransportResult("smtp-1"));
      });
      H2Support.setup(config -> config.withTransportRegistryFactory(() -> registry)
         .withSecretResolver(name -> "QQQ_EMAIL_INBOUND_KEY".equals(name) ? "test-inbound-secret-key-32bytes!" : null)
         .withInboundDomain("inbound.example.com"));
      H2Support.insert(EmailTables.PROVIDER, new QRecord().withValue("name", "relay").withValue("kind", "SMTP")
         .withValue("host", "localhost").withValue("port", 2525).withValue("security", "NONE")
         .withValue("fromAddress", "support@example.com").withValue("enabled", true).withValue("isDefault", true));

      Optional<String> replyTo = EmailApi.buildReplyToAddress("support", "support_ticket", "42");
      assertThat(replyTo).isPresent();
      assertThat(replyTo.get()).startsWith("support+").endsWith("@inbound.example.com");
      assertThat(EmailApi.verifyReplyToAddress(replyTo.get())).contains(new EmailReplyTarget("support_ticket", "42"));
      assertThat(EmailApi.verifyReplyToAddress("support+tampered.sig@inbound.example.com")).isEmpty();

      EmailApiResult bad = EmailApi.send(new EmailApiRequest()
         .withTo("customer@example.com")
         .withSubject("Re: Broken")
         .withTextBody("Hi")
         .withInReplyTo("<bad\r\nheader@example.com>"));
      assertThat(bad.status()).isEqualTo(EmailApiStatus.REFUSED);

      EmailApiResult sent = EmailApi.send(new EmailApiRequest()
         .withTo("customer@example.com")
         .withReplyTo(replyTo.get())
         .withInReplyTo("<root-1@example.com>")
         .withReferences("<root-1@example.com> <prev-2@example.com>")
         .withSubject("Re: [SUP-42] Need help")
         .withTextBody("We are on it.")
         .withCategory(EmailApiCategory.TRANSACTIONAL)
         .withLinkedRecord("support_ticket", "42"));
      assertThat(sent.status()).isEqualTo(EmailApiStatus.QUEUED);

      new EmailDispatcher().runOnce();
      assertThat(captured).hasSize(1);
      assertThat(captured.getFirst().getHeaders())
         .containsEntry("In-Reply-To", "<root-1@example.com>")
         .containsEntry("References", "<root-1@example.com> <prev-2@example.com>");
      assertThat(captured.getFirst().getReplyTo()).isEqualTo(replyTo.get());
   }



   /*******************************************************************************
    ** Inbound replies match by signed Reply-To token or In-Reply-To header,
    ** deduplicate by rfcMessageId, and route to table-specific or catch-all handlers.
    *******************************************************************************/
   @Test
   void inboundRoutingThreadsByTokenAndMessageIdAndDeduplicates() throws Exception
   {
      QInstance instance = H2Support.setup(config -> config
         .withSecretResolver(name -> "QQQ_EMAIL_INBOUND_KEY".equals(name) ? "test-inbound-secret-key-32bytes!" : null)
         .withInboundDomain("inbound.example.com"));
      H2Support.insert(EmailTables.PROVIDER, new QRecord().withValue("name", "relay").withValue("kind", "SMTP")
         .withValue("host", "localhost").withValue("port", 2525).withValue("security", "NONE")
         .withValue("fromAddress", "support@example.com").withValue("enabled", true).withValue("isDefault", true));

      AtomicReference<EmailInboundMessage> ticketHandlerMsg = new AtomicReference<>();
      AtomicReference<EmailInboundMessage> catchAllMsg = new AtomicReference<>();
      EmailApi.registerInboundHandler(instance, "support_ticket", msg ->
      {
         ticketHandlerMsg.set(msg);
         return (EmailInboundResult.routed("support_ticket", msg.matchedLinkedRecordId(), "Appended reply"));
      });
      EmailApi.registerInboundHandler(instance, null, msg ->
      {
         catchAllMsg.set(msg);
         return (EmailInboundResult.routed("support_ticket", "999", "Created new ticket"));
      });

      // 1. Reply via signed Reply-To token
      String replyTo = EmailApi.buildReplyToAddress("support", "support_ticket", "42").orElseThrow();
      EmailInboundResult tokenResult = EmailApi.ingestInbound(new EmailInboundIngestRequest()
         .withRfcMessageId("<cust-reply-1@mail.example.com>")
         .withFromAddress("Alice <alice@customer.com>")
         .withFromName("Alice")
         .withTo(replyTo)
         .withSubject("Re: [SUP-42] Need help")
         .withTextBody("Thanks! Still seeing error 500.\n\nOn Mon, Jan 1, 2026 Support wrote:\n> We are on it."));
      assertThat(tokenResult.outcome()).isEqualTo(EmailInboundResult.Outcome.ROUTED);
      assertThat(tokenResult.routedTableName()).isEqualTo("support_ticket");
      assertThat(tokenResult.routedRecordId()).isEqualTo("42");
      assertThat(ticketHandlerMsg.get()).isNotNull();
      assertThat(ticketHandlerMsg.get().strippedTextBody()).isEqualTo("Thanks! Still seeing error 500.");
      assertThat(ticketHandlerMsg.get().matchedLinkedRecordId()).isEqualTo("42");

      // Duplicate replay of same rfcMessageId is ignored as DUPLICATE
      EmailInboundResult dup = EmailApi.ingestInbound(new EmailInboundIngestRequest()
         .withRfcMessageId("<cust-reply-1@mail.example.com>")
         .withFromAddress("alice@customer.com")
         .withTo(replyTo)
         .withSubject("Re: [SUP-42] Need help")
         .withTextBody("Duplicate"));
      assertThat(dup.outcome()).isEqualTo(EmailInboundResult.Outcome.DUPLICATE);

      // 2. Reply matched via outbound rfcMessageId in In-Reply-To
      EmailApiResult outbound = EmailApi.send(new EmailApiRequest()
         .withTo("bob@customer.com")
         .withSubject("[SUP-77] Billing question")
         .withTextBody("Checking your invoice.")
         .withLinkedRecord("support_ticket", "77"));
      String outboundRfcId = EmailApi.getMessage(outbound.messageId()).orElseThrow().rfcMessageId();

      ticketHandlerMsg.set(null);
      EmailInboundResult inReplyToResult = EmailApi.ingestInbound(new EmailInboundIngestRequest()
         .withRfcMessageId("<bob-reply-1@mail.example.com>")
         .withInReplyTo(outboundRfcId)
         .withFromAddress("bob@customer.com")
         .withTo("support@example.com")
         .withSubject("Re: [SUP-77] Billing question")
         .withTextBody("Invoice #1234"));
      assertThat(inReplyToResult.outcome()).isEqualTo(EmailInboundResult.Outcome.ROUTED);
      assertThat(inReplyToResult.routedRecordId()).isEqualTo("77");
      assertThat(ticketHandlerMsg.get().matchedOutboundMessageId()).isEqualTo(outbound.messageId());

      // 3. Unthreaded new email falls through to catch-all handler
      EmailInboundResult newMail = EmailApi.ingestInbound(new EmailInboundIngestRequest()
         .withRfcMessageId("<brand-new@mail.example.com>")
         .withFromAddress("carol@customer.com")
         .withTo("support@example.com")
         .withSubject("New feature request")
         .withTextBody("Please add dark mode."));
      assertThat(newMail.outcome()).isEqualTo(EmailInboundResult.Outcome.ROUTED);
      assertThat(newMail.routedRecordId()).isEqualTo("999");
      assertThat(catchAllMsg.get()).isNotNull();
   }



   /*******************************************************************************
    ** Unmatched inbound emails stay UNMATCHED and can be reprocessed once a
    ** handler is registered.
    *******************************************************************************/
   @Test
   void unmatchedInboundCanBeReprocessed() throws Exception
   {
      QInstance instance = H2Support.setup(config ->
      {
      });

      EmailInboundResult initial = EmailApi.ingestInbound(new EmailInboundIngestRequest()
         .withRfcMessageId("<orphan-1@mail.example.com>")
         .withFromAddress("dave@customer.com")
         .withTo("support@example.com")
         .withSubject("Hello")
         .withTextBody("Anyone there?"));
      assertThat(initial.outcome()).isEqualTo(EmailInboundResult.Outcome.UNMATCHED);

      EmailApi.registerInboundHandler(instance, null, msg -> EmailInboundResult.routed("support_ticket", "55", "Reprocessed"));
      EmailInboundResult reprocessed = EmailApi.reprocessInbound(initial.inboundId());
      assertThat(reprocessed.outcome()).isEqualTo(EmailInboundResult.Outcome.ROUTED);
      assertThat(reprocessed.routedRecordId()).isEqualTo("55");

      QRecord stored = EmailStore.get(EmailTables.INBOUND, initial.inboundId(), null);
      assertThat(stored.getValueString("status")).isEqualTo("ROUTED");
      assertThat(stored.getValueString("routedRecordId")).isEqualTo("55");
   }



   /*******************************************************************************
    ** Parser normalizes Postmark, Mailgun, SES and generic payloads, strips quotes
    ** and detects auto-responder headers.
    *******************************************************************************/
   @Test
   void parsesProviderPayloadsStripsQuotesAndDetectsAutoResponders()
   {
      assertThat(EmailInboundParser.stripQuotedReply("Hello!\n> quoted line\n-- \nSignature")).isEqualTo("Hello!");
      assertThat(EmailInboundParser.stripQuotedReply("Looks good.\n-----Original Message-----\nFrom: a@b.com")).isEqualTo("Looks good.");
      assertThat(EmailInboundParser.isAutoSubmitted("mailer-daemon@example.com", Map.of())).isTrue();
      assertThat(EmailInboundParser.isAutoSubmitted("user@example.com", Map.of("Auto-Submitted", "auto-replied"))).isTrue();
      assertThat(EmailInboundParser.isAutoSubmitted("user@example.com", Map.of("Auto-Submitted", "no"))).isFalse();

      JSONObject postmark = new JSONObject()
         .put("FromFull", new JSONObject().put("Email", "pat@example.com").put("Name", "Pat"))
         .put("ToFull", new JSONArray().put(new JSONObject().put("Email", "support@example.com")))
         .put("Subject", "Help")
         .put("TextBody", "Body\n> old")
         .put("StrippedTextReply", "Body")
         .put("Headers", new JSONArray()
            .put(new JSONObject().put("Name", "Message-ID").put("Value", "<pm-1@example.com>"))
            .put(new JSONObject().put("Name", "In-Reply-To").put("Value", "<out-1@example.com>")))
         .put("Attachments", new JSONArray().put(new JSONObject()
            .put("Name", "log.txt")
            .put("ContentType", "text/plain")
            .put("Content", Base64.getEncoder().encodeToString("hello".getBytes(StandardCharsets.UTF_8)))));
      EmailInboundIngestRequest pmReq = EmailInboundParser.parsePostmark("pm", postmark);
      assertThat(pmReq.getFromAddress()).isEqualTo("pat@example.com");
      assertThat(pmReq.getRfcMessageId()).isEqualTo("<pm-1@example.com>");
      assertThat(pmReq.getInReplyTo()).isEqualTo("<out-1@example.com>");
      assertThat(pmReq.getAttachments()).hasSize(1);
      EmailInboundAttachment att = pmReq.getAttachments().getFirst();
      assertThat(att.fileName()).isEqualTo("log.txt");
      assertThat(att.sizeBytes()).isEqualTo(5L);

      JSONObject mailgun = new JSONObject()
         .put("from", "Sam <sam@example.com>")
         .put("recipient", "support@example.com")
         .put("subject", "MG test")
         .put("body-plain", "Line 1")
         .put("Message-Id", "<mg-1@example.com>");
      EmailInboundIngestRequest mgReq = EmailInboundParser.parseMailgun("mg", mailgun);
      assertThat(mgReq.getFromAddress()).isEqualTo("sam@example.com");
      assertThat(mgReq.getFromName()).isEqualTo("Sam");

      JSONObject ses = new JSONObject()
         .put("mail", new JSONObject()
            .put("source", "eve@example.com")
            .put("destination", new JSONArray().put("support@example.com"))
            .put("commonHeaders", new JSONObject().put("subject", "SES test").put("messageId", "<ses-1@example.com>")))
         .put("receipt", new JSONObject().put("spamVerdict", new JSONObject().put("status", "PASS")))
         .put("content", "SES body");
      EmailInboundIngestRequest sesReq = EmailInboundParser.parseSes("ses", ses);
      assertThat(sesReq.getFromAddress()).isEqualTo("eve@example.com");
      assertThat(sesReq.getSpamVerdict()).isEqualTo("PASS");
   }



   /*******************************************************************************
    ** Security edge cases: attachment filename path traversal sanitization,
    ** attachment count cap, control char rejection, auto-responder variants,
    ** and safe error handling when a downstream handler throws.
    *******************************************************************************/
   @Test
   void sanitizesAttachmentsRejectsControlCharsAndHandlesHandlerFailure() throws Exception
   {
      assertThat(EmailInboundParser.sanitizeFileName("../../etc/passwd")).isEqualTo("passwd");
      assertThat(EmailInboundParser.sanitizeFileName("C:\\Windows\\System32\\..\\cmd.exe")).isEqualTo("cmd.exe");
      assertThat(EmailInboundParser.sanitizeFileName("...hidden\0\r\n.txt")).isEqualTo("hidden_.txt");
      assertThat(EmailInboundParser.sanitizeFileName("   ")).isEqualTo("attachment.bin");
      assertThat(EmailInboundParser.isAutoSubmitted("user@example.com", Map.of("X-Auto-Response-Suppress", "All"))).isTrue();
      assertThat(EmailInboundParser.isAutoSubmitted("user@example.com", Map.of("Precedence", "bulk"))).isTrue();
      assertThat(EmailInboundParser.isAutoSubmitted("noreply@example.com", Map.of())).isTrue();

      JSONArray many = new JSONArray();
      for(int i = 0; i < EmailInboundParser.MAX_ATTACHMENTS + 5; i++)
      {
         many.put(new JSONObject().put("Name", "../../dir/file-" + i + ".txt").put("ContentType", "text/plain\r\nX-Injected: 1")
            .put("Content", Base64.getEncoder().encodeToString("ok".getBytes(StandardCharsets.UTF_8))));
      }
      EmailInboundIngestRequest parsed = EmailInboundParser.parsePostmark("pm", new JSONObject()
         .put("FromFull", new JSONObject().put("Email", "pat@example.com"))
         .put("Subject", "Many").put("TextBody", "Hi").put("Attachments", many));
      assertThat(parsed.getAttachments()).hasSize(EmailInboundParser.MAX_ATTACHMENTS);
      assertThat(parsed.getAttachments().getFirst().fileName()).isEqualTo("file-0.txt");
      assertThat(parsed.getAttachments().getFirst().contentType()).doesNotContain("\r", "\n");

      QInstance instance = H2Support.setup(config -> config
         .withSecretResolver(name -> "QQQ_EMAIL_INBOUND_KEY".equals(name) ? "test-inbound-secret-key-32bytes!" : null)
         .withInboundDomain("inbound.example.com"));
      org.assertj.core.api.Assertions.assertThatThrownBy(() -> EmailApi.buildReplyToAddress("support", "bad\ntable", "1"))
         .isInstanceOf(IllegalArgumentException.class);
      org.assertj.core.api.Assertions.assertThatThrownBy(() -> EmailApi.ingestInbound(new EmailInboundIngestRequest()
         .withFromAddress("bad\r\n@example.com").withSubject("Bad").withTextBody("Hi")))
         .isInstanceOf(IllegalArgumentException.class);

      EmailApi.registerInboundHandler(instance, null, msg ->
      {
         throw (new IllegalStateException("downstream boom"));
      });
      org.assertj.core.api.Assertions.assertThatThrownBy(() -> EmailApi.ingestInbound(new EmailInboundIngestRequest()
         .withRfcMessageId("<boom-1@example.com>").withFromAddress("alice@example.com").withSubject("Fail").withTextBody("Hi")))
         .isInstanceOf(IllegalStateException.class);

      QRecord stored = H2Support.all(EmailTables.INBOUND).getFirst();
      assertThat(stored.getValueString("status")).isEqualTo("UNMATCHED");
      assertThat(stored.getValueString("routeNote")).contains("IllegalStateException");
   }
}
