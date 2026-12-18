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


import com.kingsrook.qbits.email.outbox.EmailCategory;
import com.kingsrook.qbits.email.template.EmailTemplateEngine;
import com.kingsrook.qbits.email.template.VariableSchema;
import com.kingsrook.qqq.backend.core.model.data.QRecord;


/*******************************************************************************
 ** Single-column, 600px email shell with inline fallbacks and dark-mode hooks.
 *******************************************************************************/
public final class EmailLayout
{
   /*******************************************************************************
    ** Utility class.
    *******************************************************************************/
   private EmailLayout()
   {
   }

   /*******************************************************************************
    ** Render both schemes from the same validated brand.
    *******************************************************************************/
   public static String render(String body, String preheader, QRecord brand, EmailCategory category, String unsubscribe)
   {
      EmailBrands.validate(brand);
      String bg = ContrastCheck.color(brand, "backgroundColor");
      String text = ContrastCheck.color(brand, "textColor");
      String darkBg = ContrastCheck.color(brand, "darkBackgroundColor");
      String darkText = ContrastCheck.color(brand, "darkTextColor");
      String darkPrimary = ContrastCheck.color(brand, "darkPrimaryColor");
      String canvas = ContrastCheck.mix(bg, "#000000", 0.05);
      String darkCanvas = ContrastCheck.mix(darkBg, "#000000", 0.4);
      String line = ContrastCheck.mix(bg, text, 0.15);
      String darkLine = ContrastCheck.mix(darkBg, darkText, 0.2);
      String darkTint = ContrastCheck.mix(darkBg, darkPrimary, 0.18);
      String darkButtonText = ContrastCheck.color(brand, "darkButtonTextColor");
      String dark = ".email-shell{background-color:" + darkCanvas + "!important;color:" + darkText + "!important}.email-card,.email-content{background-color:" + darkBg
         + "!important;color:" + darkText + "!important}.email-card{border-color:" + darkLine + "!important}.email-rule{border-color:" + darkLine + "!important}.email-button{background-color:"
         + darkPrimary + "!important}.email-button a{color:" + darkButtonText + "!important}.email-callout-cell{background-color:" + darkTint
         + "!important;border-left-color:" + darkPrimary + "!important}.email-kicker{color:" + ContrastCheck.accent(brand, true)
         + "!important}.email-logo-light{display:none!important}.email-logo-dark{display:block!important}";
      String outlook = "[data-ogsc] .email-content,[data-ogsc] .email-card,[data-ogsb] .email-content,[data-ogsb] .email-card{background-color:" + darkBg + "!important;color:" + darkText
         + "!important}[data-ogsc] .email-shell,[data-ogsb] .email-shell{background-color:" + darkCanvas + "!important}[data-ogsc] .email-button,[data-ogsb] .email-button{background-color:"
         + darkPrimary + "!important}[data-ogsc] .email-button a,[data-ogsb] .email-button a{color:" + darkButtonText
         + "!important}[data-ogsc] .email-callout-cell,[data-ogsb] .email-callout-cell{background-color:" + darkTint + "!important}[data-ogsc] .email-logo-light,[data-ogsb] .email-logo-light{display:none!important}"
         + "[data-ogsc] .email-logo-dark,[data-ogsb] .email-logo-dark{display:block!important}";
      String typography = ".email-content h1{font-size:26px;line-height:1.25;margin:0 0 16px}.email-content h2{font-size:21px;line-height:1.3;margin:0 0 12px}"
         + ".email-content p{margin:0 0 16px}.email-content ul,.email-content ol{margin:0 0 16px;padding-left:22px}.email-content li{margin:0 0 10px}.email-footer p{margin:0 0 8px}";
      return ("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
         + "<meta name=\"color-scheme\" content=\"light dark\"><meta name=\"supported-color-schemes\" content=\"light dark\">"
         + "<style>:root{color-scheme:light dark;supported-color-schemes:light dark}" + typography + "@media(max-width:640px){.email-outer{padding:12px 8px!important}.email-content{padding:22px 18px!important;width:100%!important}}"
         + "@media(prefers-color-scheme:dark){" + dark + "}" + outlook + "</style></head><body class=\"email-shell\" style=\"margin:0;padding:0;background-color:"
         + canvas + ";color:" + text + "\">"
         + "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;mso-hide:all\">" + EmailTemplateEngine.escape(preheader) + "</div>"
         + "<table role=\"presentation\" class=\"email-shell\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" bgcolor=\"" + canvas + "\" style=\"background-color:" + canvas
         + "\"><tr><td align=\"center\" class=\"email-outer\" style=\"padding:28px 12px\">"
         + "<!--[if mso]><table role=\"presentation\" width=\"600\"><tr><td><![endif]-->"
         + "<table role=\"presentation\" class=\"email-card\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" bgcolor=\"" + bg + "\" style=\"max-width:600px;table-layout:fixed;background-color:" + bg
         + ";border:1px solid " + line + ";border-radius:8px\"><tr>"
         + "<td class=\"email-content\" style=\"padding:32px 32px 28px;font-family:Arial,sans-serif;font-size:16px;line-height:1.6;overflow-wrap:anywhere;word-break:break-word;background-color:"
         + bg + ";color:" + text + "\">" + logos(brand, line)
         + body + footer(brand, category, unsubscribe, line) + "</td></tr></table><!--[if mso]></td></tr></table><![endif]--></td></tr></table></body></html>");
   }

   /*******************************************************************************
    ** Logo alternatives, centered above a hairline, with dimensions that never
    ** force horizontal overflow.
    *******************************************************************************/
   private static String logos(QRecord brand, String line)
   {
      String light = brand.getValueString("logoUrl");
      String wrapper = "<div class=\"email-rule\" style=\"text-align:center;margin:0 0 28px;padding:0 0 22px;border-bottom:1px solid " + line + "\">";
      if(light == null || light.isBlank())
      {
         return (wrapper + "<strong style=\"font-size:20px\">" + EmailTemplateEngine.escape(brand.getValueString("label")) + "</strong></div>");
      }
      String dark = brand.getValueString("logoDarkUrl");
      return (wrapper + logo(light, brand.getValueString("logoAlt"), dark == null ? "" : "email-logo-light", "block")
         + (dark == null ? "" : logo(dark, brand.getValueString("logoAlt"), "email-logo-dark", "none")) + "</div>");
   }

   /*******************************************************************************
    ** Escaped logo element.
    *******************************************************************************/
   private static String logo(String url, String alt, String css, String display)
   {
      return ("<img class=\"" + css + "\" src=\"" + EmailTemplateEngine.escape(VariableSchema.url(url)) + "\" alt=\""
         + EmailTemplateEngine.escape(alt) + "\" width=\"220\" style=\"display:" + display + ";max-width:100%;height:auto;margin:0 auto\">");
   }

   /*******************************************************************************
    ** Category-specific footer, including postal address for marketing.
    *******************************************************************************/
   public static String footer(QRecord brand, EmailCategory category, String unsubscribe)
   {
      return (footer(brand, category, unsubscribe, ContrastCheck.mix(ContrastCheck.color(brand, "backgroundColor"), ContrastCheck.color(brand, "textColor"), 0.15)));
   }

   /*******************************************************************************
    ** Footer set apart from the body by a hairline; a div, because some clients
    ** drop the footer element's styling.
    *******************************************************************************/
   private static String footer(QRecord brand, EmailCategory category, String unsubscribe, String line)
   {
      StringBuilder footer = new StringBuilder("<div class=\"email-footer email-rule\" style=\"margin-top:32px;padding-top:18px;border-top:1px solid " + line
         + ";font-size:12px;line-height:1.6;text-align:center;overflow-wrap:anywhere\">");
      footer.append(EmailMarkdown.render(brand.getValueString("footerMarkdown"), brand));
      if(category == EmailCategory.MARKETING)
      {
         String address = brand.getValueString("postalAddress");
         if(address == null || address.isBlank())
         {
            throw (new IllegalArgumentException("Marketing email needs a brand postal address"));
         }
         footer.append("<p>").append(EmailTemplateEngine.escape(address)).append("</p>");
      }
      for(var link : EmailBrands.social(brand))
      {
         footer.append("<a style=\"color:inherit\" href=\"").append(EmailTemplateEngine.escape(link.get("url"))).append("\">")
            .append(EmailTemplateEngine.escape(link.get("label"))).append("</a> ");
      }
      if((category == EmailCategory.NOTIFICATION || category == EmailCategory.MARKETING) && unsubscribe != null && !unsubscribe.isBlank())
      {
         footer.append("<p><a style=\"color:inherit\" href=\"").append(EmailTemplateEngine.escape(unsubscribe)).append("\">Unsubscribe</a></p>");
      }
      return (footer.append("</div>").toString());
   }

   /*******************************************************************************
    ** HTML and compiled MJML retain their shell; append opt-out before body end.
    *******************************************************************************/
   public static String appendFooter(String html, QRecord brand, EmailCategory category, String unsubscribe)
   {
      if(category != EmailCategory.NOTIFICATION && category != EmailCategory.MARKETING)
      {
         return (html);
      }
      String footer = footer(brand, category, unsubscribe);
      java.util.regex.Matcher end = java.util.regex.Pattern.compile("</body\\s*>", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(html);
      return (end.find() ? html.substring(0, end.start()) + footer + html.substring(end.start()) : html + footer);
   }
}
