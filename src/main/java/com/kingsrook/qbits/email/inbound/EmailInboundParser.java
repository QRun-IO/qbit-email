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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import com.kingsrook.qbits.email.api.EmailInboundAttachment;
import com.kingsrook.qbits.email.api.EmailInboundIngestRequest;
import jakarta.mail.internet.InternetAddress;
import org.json.JSONArray;
import org.json.JSONObject;


/*******************************************************************************
 ** Inbound webhook payload normalization, reply quote stripping and
 ** auto-responder loop detection.
 *******************************************************************************/
public final class EmailInboundParser
{
   private static final Pattern ON_WROTE = Pattern.compile("^On .+wrote:\\s*$", Pattern.CASE_INSENSITIVE);
   private static final Pattern ORIGINAL_MESSAGE = Pattern.compile("^-{2,}\\s*(Original Message|Forwarded message)\\s*-{2,}\\s*$", Pattern.CASE_INSENSITIVE);
   private static final Pattern OUTLOOK_FROM = Pattern.compile("^From:\\s+.+$", Pattern.CASE_INSENSITIVE);
   private static final Pattern UNDERSCORE_DIVIDER = Pattern.compile("^_{6,}\\s*$");
   private static final Pattern AUTO_SENDER = Pattern.compile("^(mailer-daemon|postmaster|noreply|no-reply|auto-reply|autoreply|bounce|bounces)@", Pattern.CASE_INSENSITIVE);
   public static final int MAX_ATTACHMENTS = 20;
   public static final long MAX_ATTACHMENT_BYTES = 10L * 1024L * 1024L;



   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private EmailInboundParser()
   {
   }



   /*******************************************************************************
    ** Strip common quoted reply blocks and signatures from plain-text bodies.
    *******************************************************************************/
   public static String stripQuotedReply(String text)
   {
      if(text == null || text.isBlank())
      {
         return ("");
      }
      String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
      String[] lines = normalized.split("\n", -1);
      List<String> kept = new ArrayList<>();
      for(int i = 0; i < lines.length; i++)
      {
         String line = lines[i];
         String trimmed = line.trim();
         if(ON_WROTE.matcher(trimmed).matches() || ORIGINAL_MESSAGE.matcher(trimmed).matches() || UNDERSCORE_DIVIDER.matcher(trimmed).matches())
         {
            break;
         }
         if(OUTLOOK_FROM.matcher(trimmed).matches() && i + 1 < lines.length && lines[i + 1].trim().toLowerCase(Locale.ROOT).startsWith("sent:"))
         {
            break;
         }
         if("--".equals(trimmed) || "-- ".equals(line))
         {
            break;
         }
         if(trimmed.startsWith(">"))
         {
            continue;
         }
         kept.add(line);
      }
      String result = String.join("\n", kept).trim();
      return (result.isEmpty() ? normalized.trim() : result);
   }



   /*******************************************************************************
    ** Detect auto-generated/out-of-office/daemon mail to prevent reply loops.
    *******************************************************************************/
   public static boolean isAutoSubmitted(String fromAddress, Map<String, String> headers)
   {
      if(fromAddress != null && AUTO_SENDER.matcher(fromAddress.trim()).find())
      {
         return (true);
      }
      if(headers == null || headers.isEmpty())
      {
         return (false);
      }
      for(var entry : headers.entrySet())
      {
         String name = entry.getKey() == null ? "" : entry.getKey().trim().toLowerCase(Locale.ROOT);
         String value = entry.getValue() == null ? "" : entry.getValue().trim().toLowerCase(Locale.ROOT);
         if("auto-submitted".equals(name) && !value.isEmpty() && !"no".equals(value))
         {
            return (true);
         }
         if("x-auto-response-suppress".equals(name) && !value.isEmpty() && !"none".equals(value))
         {
            return (true);
         }
         if("precedence".equals(name) && (value.contains("bulk") || value.contains("junk") || value.contains("auto_reply") || value.contains("list")))
         {
            return (true);
         }
      }
      return (false);
   }



   /*******************************************************************************
    ** Parse a Postmark inbound JSON webhook into an ingest request.
    *******************************************************************************/
   public static EmailInboundIngestRequest parsePostmark(String providerName, JSONObject json)
   {
      Map<String, String> headers = new LinkedHashMap<>();
      JSONArray rawHeaders = json.optJSONArray("Headers");
      if(rawHeaders != null)
      {
         for(int i = 0; i < rawHeaders.length(); i++)
         {
            JSONObject h = rawHeaders.optJSONObject(i);
            if(h != null && h.has("Name"))
            {
               headers.put(h.optString("Name"), h.optString("Value", ""));
            }
         }
      }
      String fromAddress = json.optJSONObject("FromFull") != null ? json.optJSONObject("FromFull").optString("Email", null) : EmailReplyToTokens.extractMailbox(json.optString("From", null));
      String fromName = json.optJSONObject("FromFull") != null ? json.optJSONObject("FromFull").optString("Name", json.optString("FromName", null)) : json.optString("FromName", null);
      List<String> to = extractAddressArray(json.optJSONArray("ToFull"), json.optString("To", null));
      List<String> cc = extractAddressArray(json.optJSONArray("CcFull"), json.optString("Cc", null));
      String messageId = headerIgnoreCase(headers, "Message-ID");
      if(messageId == null || messageId.isBlank())
      {
         messageId = json.optString("MessageID", null);
      }
      EmailInboundIngestRequest request = new EmailInboundIngestRequest()
         .withSourceKind("POSTMARK")
         .withProviderName(providerName)
         .withRfcMessageId(messageId)
         .withInReplyTo(headerIgnoreCase(headers, "In-Reply-To"))
         .withReferences(headerIgnoreCase(headers, "References"))
         .withFromAddress(fromAddress)
         .withFromName(blankToNull(fromName))
         .withToAddresses(to)
         .withCcAddresses(cc)
         .withSubject(json.optString("Subject", ""))
         .withTextBody(json.optString("TextBody", ""))
         .withStrippedTextBody(blankToNull(json.optString("StrippedTextReply", null)))
         .withHtmlBody(blankToNull(json.optString("HtmlBody", null)))
         .withAutoSubmitted(isAutoSubmitted(fromAddress, headers));
      JSONArray attachments = json.optJSONArray("Attachments");
      if(attachments != null)
      {
         int limit = Math.min(attachments.length(), MAX_ATTACHMENTS);
         for(int i = 0; i < limit; i++)
         {
            JSONObject att = attachments.optJSONObject(i);
            if(att != null && att.has("Name"))
            {
               byte[] decoded = decodeBase64(att.optString("Content", null));
               long size = decoded != null ? decoded.length : att.optLong("ContentLength", 0L);
               if(size > MAX_ATTACHMENT_BYTES)
               {
                  continue;
               }
               request.withAttachment(new EmailInboundAttachment(sanitizeFileName(att.optString("Name")),
                  sanitizeHeaderValue(att.optString("ContentType", "application/octet-stream"), "application/octet-stream"),
                  size, blankToNull(att.optString("ContentID", null)), sha256(decoded), decoded));
            }
         }
      }
      return (request);
   }



   /*******************************************************************************
    ** Parse a Mailgun inbound JSON payload into an ingest request.
    *******************************************************************************/
   public static EmailInboundIngestRequest parseMailgun(String providerName, JSONObject json)
   {
      Map<String, String> headers = new LinkedHashMap<>();
      JSONArray rawHeaders = json.optJSONArray("message-headers");
      if(rawHeaders != null)
      {
         for(int i = 0; i < rawHeaders.length(); i++)
         {
            JSONArray pair = rawHeaders.optJSONArray(i);
            if(pair != null && pair.length() >= 2)
            {
               headers.put(pair.optString(0), pair.optString(1));
            }
         }
      }
      copyHeaderIfPresent(json, headers, "Message-Id");
      copyHeaderIfPresent(json, headers, "In-Reply-To");
      copyHeaderIfPresent(json, headers, "References");
      copyHeaderIfPresent(json, headers, "Auto-Submitted");
      String rawFrom = json.optString("from", json.optString("sender", null));
      String fromAddress = EmailReplyToTokens.extractMailbox(rawFrom);
      String fromName = extractPersonal(rawFrom);
      List<String> to = parseAddressList(json.optString("To", json.optString("recipient", null)));
      List<String> cc = parseAddressList(json.optString("Cc", null));
      return (new EmailInboundIngestRequest()
         .withSourceKind("MAILGUN")
         .withProviderName(providerName)
         .withRfcMessageId(headerIgnoreCase(headers, "Message-Id"))
         .withInReplyTo(headerIgnoreCase(headers, "In-Reply-To"))
         .withReferences(headerIgnoreCase(headers, "References"))
         .withFromAddress(fromAddress)
         .withFromName(fromName)
         .withToAddresses(to)
         .withCcAddresses(cc)
         .withSubject(json.optString("subject", ""))
         .withTextBody(json.optString("body-plain", ""))
         .withStrippedTextBody(blankToNull(json.optString("stripped-text", null)))
         .withHtmlBody(blankToNull(json.optString("body-html", null)))
         .withAutoSubmitted(isAutoSubmitted(fromAddress, headers)));
   }



   /*******************************************************************************
    ** Parse a SendGrid or generic JSON inbound payload into an ingest request.
    *******************************************************************************/
   public static EmailInboundIngestRequest parseGenericJson(String sourceKind, String providerName, JSONObject json)
   {
      Map<String, String> headers = parseRawHeaders(json.optString("headers", null));
      JSONObject headersObj = json.optJSONObject("headers");
      if(headersObj != null)
      {
         for(String key : headersObj.keySet())
         {
            headers.put(key, headersObj.optString(key, ""));
         }
      }
      copyHeaderIfPresent(json, headers, "In-Reply-To");
      copyHeaderIfPresent(json, headers, "References");
      copyHeaderIfPresent(json, headers, "Auto-Submitted");
      String rawFrom = json.optString("from", json.optString("fromAddress", null));
      String fromAddress = EmailReplyToTokens.extractMailbox(rawFrom);
      String fromName = blankToNull(json.optString("fromName", extractPersonal(rawFrom)));
      List<String> to = json.optJSONArray("to") != null ? jsonStringList(json.optJSONArray("to")) : parseAddressList(json.optString("to", null));
      List<String> cc = json.optJSONArray("cc") != null ? jsonStringList(json.optJSONArray("cc")) : parseAddressList(json.optString("cc", null));
      String rfcMessageId = blankToNull(json.optString("rfcMessageId", json.optString("messageId", headerIgnoreCase(headers, "Message-ID"))));
      String inReplyTo = blankToNull(json.optString("inReplyTo", headerIgnoreCase(headers, "In-Reply-To")));
      String references = blankToNull(json.optString("references", headerIgnoreCase(headers, "References")));
      return (new EmailInboundIngestRequest()
         .withSourceKind(sourceKind)
         .withProviderName(providerName)
         .withRfcMessageId(rfcMessageId)
         .withInReplyTo(inReplyTo)
         .withReferences(references)
         .withFromAddress(fromAddress)
         .withFromName(fromName)
         .withToAddresses(to)
         .withCcAddresses(cc)
         .withSubject(json.optString("subject", ""))
         .withTextBody(json.optString("text", json.optString("textBody", "")))
         .withStrippedTextBody(blankToNull(json.optString("strippedTextBody", null)))
         .withHtmlBody(blankToNull(json.optString("html", json.optString("htmlBody", null))))
         .withAutoSubmitted(json.optBoolean("autoSubmitted", false) || isAutoSubmitted(fromAddress, headers)));
   }



   /*******************************************************************************
    ** Parse an SES inbound SNS Notification wrapping mail metadata and optional content.
    *******************************************************************************/
   public static EmailInboundIngestRequest parseSes(String providerName, JSONObject snsMessage)
   {
      JSONObject mail = snsMessage.optJSONObject("mail");
      if(mail == null)
      {
         return (parseGenericJson("SES", providerName, snsMessage));
      }
      Map<String, String> headers = new LinkedHashMap<>();
      JSONArray rawHeaders = mail.optJSONArray("headers");
      if(rawHeaders != null)
      {
         for(int i = 0; i < rawHeaders.length(); i++)
         {
            JSONObject h = rawHeaders.optJSONObject(i);
            if(h != null && h.has("name"))
            {
               headers.put(h.optString("name"), h.optString("value", ""));
            }
         }
      }
      JSONObject common = mail.optJSONObject("commonHeaders");
      String rawFrom = common != null && common.optJSONArray("from") != null && !common.optJSONArray("from").isEmpty()
         ? common.optJSONArray("from").optString(0) : mail.optString("source", null);
      String fromAddress = EmailReplyToTokens.extractMailbox(rawFrom);
      String fromName = extractPersonal(rawFrom);
      List<String> to = jsonStringList(mail.optJSONArray("destination"));
      String subject = common != null ? common.optString("subject", "") : "";
      String messageId = common != null ? blankToNull(common.optString("messageId", null)) : null;
      if(messageId == null)
      {
         messageId = headerIgnoreCase(headers, "Message-ID");
      }
      JSONObject receipt = snsMessage.optJSONObject("receipt");
      String spamVerdict = receipt != null && receipt.optJSONObject("spamVerdict") != null
         ? receipt.optJSONObject("spamVerdict").optString("status", null) : null;
      return (new EmailInboundIngestRequest()
         .withSourceKind("SES")
         .withProviderName(providerName)
         .withRfcMessageId(messageId)
         .withInReplyTo(headerIgnoreCase(headers, "In-Reply-To"))
         .withReferences(headerIgnoreCase(headers, "References"))
         .withFromAddress(fromAddress)
         .withFromName(fromName)
         .withToAddresses(to)
         .withSubject(subject)
         .withTextBody(snsMessage.optString("content", ""))
         .withSpamVerdict(spamVerdict)
         .withAutoSubmitted(isAutoSubmitted(fromAddress, headers)));
   }



   /*******************************************************************************
    ** Extract all RFC 5322 message-id tokens (bracketed) from In-Reply-To or References.
    *******************************************************************************/
   public static List<String> extractMessageIds(String header)
   {
      if(header == null || header.isBlank())
      {
         return (List.of());
      }
      List<String> ids = new ArrayList<>();
      for(String token : header.trim().split("\\s+"))
      {
         String cleaned = token.trim();
         if(!cleaned.isEmpty())
         {
            ids.add(cleaned.startsWith("<") && cleaned.endsWith(">") ? cleaned : "<" + cleaned + ">");
         }
      }
      return (ids);
   }



   /*******************************************************************************
    ** Parse raw RFC 822 header block lines.
    *******************************************************************************/
   static Map<String, String> parseRawHeaders(String raw)
   {
      Map<String, String> headers = new LinkedHashMap<>();
      if(raw == null || raw.isBlank())
      {
         return (headers);
      }
      String lastKey = null;
      for(String line : raw.replace("\r\n", "\n").split("\n"))
      {
         if((line.startsWith(" ") || line.startsWith("\t")) && lastKey != null)
         {
            headers.put(lastKey, headers.get(lastKey) + " " + line.trim());
         }
         else
         {
            int colon = line.indexOf(':');
            if(colon > 0)
            {
               lastKey = line.substring(0, colon).trim();
               headers.put(lastKey, line.substring(colon + 1).trim());
            }
         }
      }
      return (headers);
   }



   /*******************************************************************************
    ** Compute SHA-256 hex digest for nullable bytes.
    *******************************************************************************/
   public static String sha256(byte[] bytes)
   {
      if(bytes == null)
      {
         return (null);
      }
      try
      {
         return (HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
      }
      catch(NoSuchAlgorithmException e)
      {
         throw (new IllegalStateException("SHA-256 unavailable", e));
      }
   }



   /*******************************************************************************
    ** Parse comma-separated RFC 5322 addresses into bare mailboxes.
    *******************************************************************************/
   private static List<String> parseAddressList(String raw)
   {
      if(raw == null || raw.isBlank())
      {
         return (List.of());
      }
      List<String> result = new ArrayList<>();
      try
      {
         for(InternetAddress address : InternetAddress.parse(raw, false))
         {
            if(address.getAddress() != null && !address.getAddress().isBlank())
            {
               result.add(address.getAddress().trim());
            }
         }
      }
      catch(Exception e)
      {
         result.add(raw.trim());
      }
      return (result);
   }



   /*******************************************************************************
    ** Extract Postmark ToFull/CcFull arrays with fallback to comma strings.
    *******************************************************************************/
   private static List<String> extractAddressArray(JSONArray full, String fallback)
   {
      if(full != null && !full.isEmpty())
      {
         List<String> result = new ArrayList<>();
         for(int i = 0; i < full.length(); i++)
         {
            JSONObject item = full.optJSONObject(i);
            if(item != null && !item.optString("Email", "").isBlank())
            {
               result.add(item.optString("Email").trim());
            }
         }
         return (result);
      }
      return (parseAddressList(fallback));
   }



   /*******************************************************************************
    ** Read a JSON string array into a list of non-blank strings.
    *******************************************************************************/
   private static List<String> jsonStringList(JSONArray array)
   {
      if(array == null)
      {
         return (List.of());
      }
      List<String> result = new ArrayList<>();
      for(int i = 0; i < array.length(); i++)
      {
         String value = array.optString(i, "");
         if(!value.isBlank())
         {
            result.add(value.trim());
         }
      }
      return (result);
   }



   /*******************************************************************************
    ** Extract display name from an RFC 5322 mailbox string when present.
    *******************************************************************************/
   private static String extractPersonal(String raw)
   {
      if(raw == null || raw.isBlank())
      {
         return (null);
      }
      try
      {
         InternetAddress[] parsed = InternetAddress.parse(raw, false);
         if(parsed.length > 0 && parsed[0].getPersonal() != null && !parsed[0].getPersonal().isBlank())
         {
            return (parsed[0].getPersonal().trim());
         }
      }
      catch(Exception e)
      {
         // Ignore malformed display name.
      }
      return (null);
   }



   /*******************************************************************************
    ** Copy top-level JSON header fields into the map if present.
    *******************************************************************************/
   private static void copyHeaderIfPresent(JSONObject json, Map<String, String> headers, String name)
   {
      String value = json.optString(name, null);
      if(value != null && !value.isBlank())
      {
         headers.putIfAbsent(name, value);
      }
   }



   /*******************************************************************************
    ** Case-insensitive header lookup.
    *******************************************************************************/
   private static String headerIgnoreCase(Map<String, String> headers, String name)
   {
      for(var entry : headers.entrySet())
      {
         if(entry.getKey() != null && entry.getKey().equalsIgnoreCase(name))
         {
            return (blankToNull(entry.getValue()));
         }
      }
      return (null);
   }



   /*******************************************************************************
    ** Decode optional base64 attachment content.
    *******************************************************************************/
   private static byte[] decodeBase64(String content)
   {
      if(content == null || content.isBlank())
      {
         return (null);
      }
      try
      {
         return (Base64.getMimeDecoder().decode(content));
      }
      catch(IllegalArgumentException e)
      {
         return (null);
      }
   }



   /*******************************************************************************
    ** Sanitize an attachment filename to a safe basename without path traversal or
    ** control characters.
    *******************************************************************************/
   public static String sanitizeFileName(String raw)
   {
      if(raw == null || raw.isBlank())
      {
         return ("attachment.bin");
      }
      String cleaned = raw.replace('\0', '_');
      int lastSlash = Math.max(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'));
      if(lastSlash >= 0)
      {
         cleaned = cleaned.substring(lastSlash + 1);
      }
      StringBuilder safe = new StringBuilder();
      for(int i = 0; i < cleaned.length(); i++)
      {
         char c = cleaned.charAt(i);
         if(c >= 0x20 && c != 0x7F && c != ':' && c != '*' && c != '?' && c != '"' && c != '<' && c != '>' && c != '|')
         {
            safe.append(c);
         }
      }
      String result = safe.toString().trim();
      while(result.startsWith("."))
      {
         result = result.substring(1).trim();
      }
      if(result.isEmpty())
      {
         return ("attachment.bin");
      }
      return (result.length() > 255 ? result.substring(0, 255) : result);
   }



   /*******************************************************************************
    ** Strip CR, LF and NUL characters from single-line header values.
    *******************************************************************************/
   private static String sanitizeHeaderValue(String value, String fallback)
   {
      if(value == null || value.isBlank())
      {
         return (fallback);
      }
      String cleaned = value.replace("\r", "").replace("\n", "").replace("\0", "").trim();
      return (cleaned.isEmpty() ? fallback : cleaned);
   }



   /*******************************************************************************
    ** Normalize blank strings to null.
    *******************************************************************************/
   private static String blankToNull(String value)
   {
      return (value == null || value.isBlank() ? null : value.trim());
   }
}
