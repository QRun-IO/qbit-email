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


/*******************************************************************************
 ** Outcome of routing an inbound email message.
 *******************************************************************************/
public record EmailInboundResult(
   Integer inboundId,
   Outcome outcome,
   String routedTableName,
   String routedRecordId,
   String note)
{
   /*******************************************************************************
    ** Terminal or retryable inbound routing states.
    *******************************************************************************/
   public enum Outcome
   {
      ROUTED,
      UNMATCHED,
      IGNORED,
      REJECTED,
      DUPLICATE
   }



   /*******************************************************************************
    ** Mark an inbound email as handled and linked to a domain record.
    *******************************************************************************/
   public static EmailInboundResult routed(String tableName, Object recordId, String note)
   {
      return (new EmailInboundResult(null, Outcome.ROUTED, tableName, recordId == null ? null : String.valueOf(recordId), note));
   }



   /*******************************************************************************
    ** Decline handling so subsequent handlers may inspect the message.
    *******************************************************************************/
   public static EmailInboundResult unmatched(String note)
   {
      return (new EmailInboundResult(null, Outcome.UNMATCHED, null, null, note));
   }



   /*******************************************************************************
    ** Ignore an inbound email (e.g. out-of-office or auto-responder loop).
    *******************************************************************************/
   public static EmailInboundResult ignored(String note)
   {
      return (new EmailInboundResult(null, Outcome.IGNORED, null, null, note));
   }



   /*******************************************************************************
    ** Reject an inbound email as unauthorized or spam.
    *******************************************************************************/
   public static EmailInboundResult rejected(String note)
   {
      return (new EmailInboundResult(null, Outcome.REJECTED, null, null, note));
   }



   /*******************************************************************************
    ** Attach the persisted email_inbound primary key.
    *******************************************************************************/
   public EmailInboundResult withInboundId(Integer id)
   {
      return (new EmailInboundResult(id, outcome, routedTableName, routedRecordId, note));
   }
}
