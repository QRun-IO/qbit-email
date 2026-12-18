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


import java.util.Arrays;


/*******************************************************************************
 ** Inbound attachment metadata and optional in-memory bytes delivered to an
 ** {@link EmailInboundHandler}. Bytes are defensively copied on access.
 *******************************************************************************/
public final class EmailInboundAttachment
{
   private final String fileName;
   private final String contentType;
   private final long   sizeBytes;
   private final String contentId;
   private final String sha256;
   private final byte[] bytes;



   /*******************************************************************************
    ** Construct an immutable attachment value.
    *******************************************************************************/
   public EmailInboundAttachment(String fileName, String contentType, long sizeBytes, String contentId, String sha256, byte[] bytes)
   {
      this.fileName = fileName;
      this.contentType = contentType;
      this.sizeBytes = sizeBytes;
      this.contentId = contentId;
      this.sha256 = sha256;
      this.bytes = bytes == null ? null : Arrays.copyOf(bytes, bytes.length);
   }



   /*******************************************************************************
    ** Original sanitized filename.
    *******************************************************************************/
   public String fileName()
   {
      return (fileName);
   }



   /*******************************************************************************
    ** MIME content type.
    *******************************************************************************/
   public String contentType()
   {
      return (contentType);
   }



   /*******************************************************************************
    ** Declared or measured byte length.
    *******************************************************************************/
   public long sizeBytes()
   {
      return (sizeBytes);
   }



   /*******************************************************************************
    ** Optional inline MIME Content-ID.
    *******************************************************************************/
   public String contentId()
   {
      return (contentId);
   }



   /*******************************************************************************
    ** Lowercase hex SHA-256 digest when bytes were supplied.
    *******************************************************************************/
   public String sha256()
   {
      return (sha256);
   }



   /*******************************************************************************
    ** Defensive copy of the attachment bytes, or null if not retained in memory.
    *******************************************************************************/
   public byte[] bytes()
   {
      return (bytes == null ? null : Arrays.copyOf(bytes, bytes.length));
   }
}
