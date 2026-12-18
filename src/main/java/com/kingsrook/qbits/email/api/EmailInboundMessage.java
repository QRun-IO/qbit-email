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
import java.util.List;


/*******************************************************************************
 ** Normalized inbound email message delivered to registered handlers.
 ** Matched threading fields are populated when a verified reply-to token or
 ** RFC In-Reply-To / References header links back to an outbound message.
 *******************************************************************************/
public record EmailInboundMessage(
   Integer inboundId,
   String sourceKind,
   String providerName,
   String rfcMessageId,
   String inReplyTo,
   String references,
   String fromAddress,
   String fromName,
   List<String> toAddresses,
   List<String> ccAddresses,
   String subject,
   String textBody,
   String strippedTextBody,
   String htmlBody,
   boolean autoSubmitted,
   Instant receivedDate,
   String matchedLinkedTableName,
   String matchedLinkedRecordId,
   Integer matchedOutboundMessageId,
   List<EmailInboundAttachment> attachments)
{
   /*******************************************************************************
    ** Ensure list fields are immutable and non-null.
    *******************************************************************************/
   public EmailInboundMessage
   {
      toAddresses = toAddresses == null ? List.of() : List.copyOf(toAddresses);
      ccAddresses = ccAddresses == null ? List.of() : List.copyOf(ccAddresses);
      attachments = attachments == null ? List.of() : List.copyOf(attachments);
   }
}
