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

package com.kingsrook.qbits.email.render;


import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;


/*******************************************************************************
 ** CommonMark with GFM tables, autolinks and a constrained button attribute.
 *******************************************************************************/
public final class EmailMarkdown
{
   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private EmailMarkdown()
   {
   }

   /*******************************************************************************
    ** Raw HTML is escaped and URLs sanitized before adding table buttons.
    *******************************************************************************/
   public static String render(String markdown, QRecord brand)
   {
      var extensions = List.of(TablesExtension.create(), AutolinkExtension.create());
      String html = HtmlRenderer.builder().escapeHtml(true).sanitizeUrls(true).extensions(extensions).build()
         .render(Parser.builder().extensions(extensions).build().parse(markdown == null ? "" : markdown))
         .replace("<a ", "<a style=\"color:inherit;text-decoration:underline\" ");
      Matcher links = Pattern.compile("<a[^>]* href=\"([^\"]*)\"[^>]*>((?:(?!</?a\\b)[^\\r\\n])*)</a>\\{\\.button}").matcher(html);
      StringBuilder result = new StringBuilder();
      while(links.find())
      {
         String button = "<table role=\"presentation\" cellspacing=\"0\" cellpadding=\"0\" style=\"margin:4px 0 20px\"><tr><td class=\"email-button\" bgcolor=\""
            + ContrastCheck.color(brand, "primaryColor") + "\" style=\"border-radius:4px;padding:12px 20px;background-color:"
            + ContrastCheck.color(brand, "primaryColor") + "\"><a href=\"" + links.group(1) + "\" style=\"display:inline-block;text-decoration:none;color:"
            + ContrastCheck.color(brand, "buttonTextColor") + ";font-weight:bold\">" + links.group(2) + "</a></td></tr></table>";
         links.appendReplacement(result, Matcher.quoteReplacement(button));
      }
      links.appendTail(result);
      String body = callouts(result.toString(), brand).replace("<p><table", "<table").replace("</table></p>", "</table>")
         .replace("<table>", "<table style=\"width:100%;table-layout:fixed;border-collapse:collapse\">")
         .replace("<td>", "<td style=\"padding:6px;border:1px solid #888;overflow-wrap:anywhere\">")
         .replace("<th>", "<th style=\"padding:6px;border:1px solid #888;overflow-wrap:anywhere\">")
         .replace("<img ", "<img style=\"max-width:100%;height:auto\" ").replace("<pre>", "<pre style=\"white-space:pre-wrap;overflow-wrap:anywhere\">");
      return (heroes(kickers(body, brand)));
   }

   private static final Pattern CALLOUT = Pattern.compile("<table>\\s*<thead>\\s*<tr>\\s*<th>((?:(?!</?(?:th|td|tr)\\b).)*)</th>\\s*</tr>\\s*</thead>\\s*<tbody>\\s*<tr>\\s*<td>((?:(?!</?(?:th|td|tr)\\b).)*)</td>\\s*</tr>\\s*</tbody>\\s*</table>", Pattern.DOTALL);
   private static final Pattern KICKER  = Pattern.compile("<p><strong>([^<]+)</strong></p>");
   private static final Pattern HERO    = Pattern.compile("<p><img style=\"max-width:100%;height:auto\" ([^>]*?)\\s*/?>\\{\\.hero}</p>");

   /*******************************************************************************
    ** A table with one header cell and one body cell becomes a callout card:
    ** the header is the title, the body is the text.
    *******************************************************************************/
   private static String callouts(String html, QRecord brand)
   {
      String primary = ContrastCheck.color(brand, "primaryColor");
      String tint = ContrastCheck.mix(ContrastCheck.color(brand, "backgroundColor"), primary, 0.08);
      Matcher matcher = CALLOUT.matcher(html);
      StringBuilder result = new StringBuilder();
      while(matcher.find())
      {
         String callout = "<table role=\"presentation\" class=\"email-callout\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" style=\"margin:8px 0 20px;border-collapse:separate\"><tr>"
            + "<td class=\"email-callout-cell\" bgcolor=\"" + tint + "\" style=\"background-color:" + tint + ";border-left:4px solid " + primary
            + ";border-radius:4px;padding:14px 18px;font-size:15px;line-height:1.55;overflow-wrap:anywhere\"><div style=\"font-weight:bold;margin:0 0 6px\">"
            + matcher.group(1) + "</div>" + matcher.group(2) + "</td></tr></table>";
         matcher.appendReplacement(result, Matcher.quoteReplacement(callout));
      }
      matcher.appendTail(result);
      return (result.toString());
   }

   /*******************************************************************************
    ** A paragraph that is only bold text is an eyebrow label above a headline.
    *******************************************************************************/
   private static String kickers(String html, QRecord brand)
   {
      String accent = ContrastCheck.accent(brand, false);
      return (KICKER.matcher(html).replaceAll(match -> Matcher.quoteReplacement("<p class=\"email-kicker\" style=\"margin:0 0 10px;font-size:12px;font-weight:bold;letter-spacing:1.5px;text-transform:uppercase;color:"
         + accent + "\">" + match.group(1) + "</p>")));
   }

   /*******************************************************************************
    ** An image followed by {.hero} fills the column; the width attribute keeps
    ** clients that ignore max-width (desktop Outlook) from showing it at full size.
    *******************************************************************************/
   private static String heroes(String html)
   {
      return (HERO.matcher(html).replaceAll(match -> Matcher.quoteReplacement("<img " + match.group(1)
         + " width=\"552\" style=\"display:block;width:100%;max-width:552px;height:auto;border-radius:6px;margin:0 0 20px\">")));
   }
}
