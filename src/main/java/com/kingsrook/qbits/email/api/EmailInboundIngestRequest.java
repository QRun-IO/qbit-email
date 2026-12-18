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

package com.kingsrook.qbits.email.api;


import java.time.Instant;
import java.util.ArrayList;
import java.util.List;


/*******************************************************************************
 ** Programmatic inbound email ingest request for custom webhooks, IMAP pollers
 ** and integration tests.
 *******************************************************************************/
public final class EmailInboundIngestRequest
{
   private String                       sourceKind = "API";
   private String                       providerName;
   private String                       rfcMessageId;
   private String                       inReplyTo;
   private String                       references;
   private String                       fromAddress;
   private String                       fromName;
   private List<String>                 toAddresses = new ArrayList<>();
   private List<String>                 ccAddresses = new ArrayList<>();
   private String                       subject;
   private String                       textBody;
   private String                       strippedTextBody;
   private String                       htmlBody;
   private boolean                      autoSubmitted;
   private String                       spamVerdict;
   private Instant                      receivedDate;
   private List<EmailInboundAttachment> attachments = new ArrayList<>();



   /*******************************************************************************
    ** Getter for sourceKind.
    *******************************************************************************/
   public String getSourceKind()
   {
      return (sourceKind);
   }



   /*******************************************************************************
    ** Fluent setter for sourceKind.
    *******************************************************************************/
   public EmailInboundIngestRequest withSourceKind(String sourceKind)
   {
      this.sourceKind = sourceKind;
      return (this);
   }



   /*******************************************************************************
    ** Getter for providerName.
    *******************************************************************************/
   public String getProviderName()
   {
      return (providerName);
   }



   /*******************************************************************************
    ** Fluent setter for providerName.
    *******************************************************************************/
   public EmailInboundIngestRequest withProviderName(String providerName)
   {
      this.providerName = providerName;
      return (this);
   }



   /*******************************************************************************
    ** Getter for rfcMessageId.
    *******************************************************************************/
   public String getRfcMessageId()
   {
      return (rfcMessageId);
   }



   /*******************************************************************************
    ** Fluent setter for rfcMessageId.
    *******************************************************************************/
   public EmailInboundIngestRequest withRfcMessageId(String rfcMessageId)
   {
      this.rfcMessageId = rfcMessageId;
      return (this);
   }



   /*******************************************************************************
    ** Getter for inReplyTo.
    *******************************************************************************/
   public String getInReplyTo()
   {
      return (inReplyTo);
   }



   /*******************************************************************************
    ** Fluent setter for inReplyTo.
    *******************************************************************************/
   public EmailInboundIngestRequest withInReplyTo(String inReplyTo)
   {
      this.inReplyTo = inReplyTo;
      return (this);
   }



   /*******************************************************************************
    ** Getter for references.
    *******************************************************************************/
   public String getReferences()
   {
      return (references);
   }



   /*******************************************************************************
    ** Fluent setter for references.
    *******************************************************************************/
   public EmailInboundIngestRequest withReferences(String references)
   {
      this.references = references;
      return (this);
   }



   /*******************************************************************************
    ** Getter for fromAddress.
    *******************************************************************************/
   public String getFromAddress()
   {
      return (fromAddress);
   }



   /*******************************************************************************
    ** Fluent setter for fromAddress.
    *******************************************************************************/
   public EmailInboundIngestRequest withFromAddress(String fromAddress)
   {
      this.fromAddress = fromAddress;
      return (this);
   }



   /*******************************************************************************
    ** Getter for fromName.
    *******************************************************************************/
   public String getFromName()
   {
      return (fromName);
   }



   /*******************************************************************************
    ** Fluent setter for fromName.
    *******************************************************************************/
   public EmailInboundIngestRequest withFromName(String fromName)
   {
      this.fromName = fromName;
      return (this);
   }



   /*******************************************************************************
    ** Getter for toAddresses.
    *******************************************************************************/
   public List<String> getToAddresses()
   {
      return (toAddresses);
   }



   /*******************************************************************************
    ** Append toAddresses.
    *******************************************************************************/
   public EmailInboundIngestRequest withTo(String... addresses)
   {
      if(addresses != null)
      {
         toAddresses.addAll(List.of(addresses));
      }
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for toAddresses.
    *******************************************************************************/
   public EmailInboundIngestRequest withToAddresses(List<String> toAddresses)
   {
      this.toAddresses = toAddresses == null ? new ArrayList<>() : new ArrayList<>(toAddresses);
      return (this);
   }



   /*******************************************************************************
    ** Getter for ccAddresses.
    *******************************************************************************/
   public List<String> getCcAddresses()
   {
      return (ccAddresses);
   }



   /*******************************************************************************
    ** Append ccAddresses.
    *******************************************************************************/
   public EmailInboundIngestRequest withCc(String... addresses)
   {
      if(addresses != null)
      {
         ccAddresses.addAll(List.of(addresses));
      }
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for ccAddresses.
    *******************************************************************************/
   public EmailInboundIngestRequest withCcAddresses(List<String> ccAddresses)
   {
      this.ccAddresses = ccAddresses == null ? new ArrayList<>() : new ArrayList<>(ccAddresses);
      return (this);
   }



   /*******************************************************************************
    ** Getter for subject.
    *******************************************************************************/
   public String getSubject()
   {
      return (subject);
   }



   /*******************************************************************************
    ** Fluent setter for subject.
    *******************************************************************************/
   public EmailInboundIngestRequest withSubject(String subject)
   {
      this.subject = subject;
      return (this);
   }



   /*******************************************************************************
    ** Getter for textBody.
    *******************************************************************************/
   public String getTextBody()
   {
      return (textBody);
   }



   /*******************************************************************************
    ** Fluent setter for textBody.
    *******************************************************************************/
   public EmailInboundIngestRequest withTextBody(String textBody)
   {
      this.textBody = textBody;
      return (this);
   }



   /*******************************************************************************
    ** Getter for strippedTextBody.
    *******************************************************************************/
   public String getStrippedTextBody()
   {
      return (strippedTextBody);
   }



   /*******************************************************************************
    ** Fluent setter for strippedTextBody.
    *******************************************************************************/
   public EmailInboundIngestRequest withStrippedTextBody(String strippedTextBody)
   {
      this.strippedTextBody = strippedTextBody;
      return (this);
   }



   /*******************************************************************************
    ** Getter for htmlBody.
    *******************************************************************************/
   public String getHtmlBody()
   {
      return (htmlBody);
   }



   /*******************************************************************************
    ** Fluent setter for htmlBody.
    *******************************************************************************/
   public EmailInboundIngestRequest withHtmlBody(String htmlBody)
   {
      this.htmlBody = htmlBody;
      return (this);
   }



   /*******************************************************************************
    ** Getter for autoSubmitted.
    *******************************************************************************/
   public boolean isAutoSubmitted()
   {
      return (autoSubmitted);
   }



   /*******************************************************************************
    ** Fluent setter for autoSubmitted.
    *******************************************************************************/
   public EmailInboundIngestRequest withAutoSubmitted(boolean autoSubmitted)
   {
      this.autoSubmitted = autoSubmitted;
      return (this);
   }



   /*******************************************************************************
    ** Getter for spamVerdict.
    *******************************************************************************/
   public String getSpamVerdict()
   {
      return (spamVerdict);
   }



   /*******************************************************************************
    ** Fluent setter for spamVerdict.
    *******************************************************************************/
   public EmailInboundIngestRequest withSpamVerdict(String spamVerdict)
   {
      this.spamVerdict = spamVerdict;
      return (this);
   }



   /*******************************************************************************
    ** Getter for receivedDate.
    *******************************************************************************/
   public Instant getReceivedDate()
   {
      return (receivedDate);
   }



   /*******************************************************************************
    ** Fluent setter for receivedDate.
    *******************************************************************************/
   public EmailInboundIngestRequest withReceivedDate(Instant receivedDate)
   {
      this.receivedDate = receivedDate;
      return (this);
   }



   /*******************************************************************************
    ** Getter for attachments.
    *******************************************************************************/
   public List<EmailInboundAttachment> getAttachments()
   {
      return (attachments);
   }



   /*******************************************************************************
    ** Append one attachment.
    *******************************************************************************/
   public EmailInboundIngestRequest withAttachment(EmailInboundAttachment attachment)
   {
      if(attachment != null)
      {
         attachments.add(attachment);
      }
      return (this);
   }



   /*******************************************************************************
    ** Fluent setter for attachments.
    *******************************************************************************/
   public EmailInboundIngestRequest withAttachments(List<EmailInboundAttachment> attachments)
   {
      this.attachments = attachments == null ? new ArrayList<>() : new ArrayList<>(attachments);
      return (this);
   }
}
