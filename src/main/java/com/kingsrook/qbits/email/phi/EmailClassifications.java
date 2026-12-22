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


import com.kingsrook.qbits.email.EmailQBitConfig;
import com.kingsrook.qqq.backend.core.actions.ai.AiDataClassifications;
import com.kingsrook.qqq.backend.core.model.metadata.security.DataClassification;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;


/*******************************************************************************
 ** Resolve Core metadata first, then the Email override and schema declaration.
 *******************************************************************************/
public final class EmailClassifications
{
   /*******************************************************************************
    ** Ordered data sensitivity.
    *******************************************************************************/
   public enum Level
   {
      PUBLIC, CONFIDENTIAL, PII, PHI
   }

   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private EmailClassifications()
   {
   }

   /*******************************************************************************
    ** Use the field classification or its inherited table classification when available.
    *******************************************************************************/
   public static Level ofField(QTableMetaData table, String field, String declared, EmailQBitConfig config)
   {
      if(table != null && field != null)
      {
         DataClassification classification = AiDataClassifications.ofField(table, field);
         if(classification != null)
         {
            return (Level.valueOf(classification.name()));
         }
         Level override = config.getClassificationOverrides().get(table.getName() + "." + field);
         if(override != null)
         {
            return (override);
         }
      }
      return (declared == null ? Level.PUBLIC : Level.valueOf(declared));
   }

   /*******************************************************************************
    ** Schema declarations alone cannot attest a record's classification source.
    *******************************************************************************/
   public static boolean hasSource(QTableMetaData table, String field, EmailQBitConfig config)
   {
      return (AiDataClassifications.ofField(table, field) != null || config.getClassificationOverrides().containsKey(table.getName() + "." + field));
   }

   /*******************************************************************************
    ** PII has the same email approval requirement as PHI.
    *******************************************************************************/
   public static boolean sensitive(Level level)
   {
      return (level == Level.PII || level == Level.PHI);
   }
}
