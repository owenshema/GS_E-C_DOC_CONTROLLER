package com.company.portal.service;

import java.util.List;
import java.util.Map;

import org.springframework.web.util.HtmlUtils;

/** One branded email layout, rendered as HTML and as plain text for mail apps that do not show HTML. */
record EmailTemplate(
        String heading,
        String greetingName,
        List<String> paragraphs,
        Map<String, String> details,
        String buttonLabel,
        String buttonUrl,
        List<String> notes) {

    private static final String FOOTER =
            "This is an automated message from the GS E&C Document Portal. Please do not reply.";

    String text() {
        StringBuilder text = new StringBuilder("Hello " + greetingName + ",\n\n");
        paragraphs.forEach(paragraph -> text.append(paragraph).append("\n\n"));
        details.forEach((label, value) -> text.append(label).append(": ").append(value).append('\n'));
        text.append('\n').append(buttonLabel).append(":\n").append(buttonUrl).append("\n\n");
        notes.forEach(note -> text.append(note).append("\n\n"));
        return text.append("--\n").append(FOOTER).toString();
    }

    // Mail apps ignore most stylesheets, so the layout uses tables and inline styles.
    String html() {
        StringBuilder rows = new StringBuilder();
        details.forEach((label, value) -> rows.append("""
                <tr><td style="padding:10px 16px;color:#56627a;font-size:13px;white-space:nowrap">%s</td>\
                <td style="padding:10px 16px;color:#172033;font-size:14px;font-weight:bold;word-break:break-word">%s</td></tr>
                """.formatted(escape(label), escape(value))));
        StringBuilder body = new StringBuilder();
        paragraphs.forEach(paragraph -> body.append(paragraph("#172033", "15px", escape(paragraph))));
        StringBuilder small = new StringBuilder();
        notes.forEach(note -> small.append(paragraph("#56627a", "13px", escape(note))));
        return """
                <!DOCTYPE html>
                <html lang="en"><head><meta charset="utf-8">\
                <meta name="viewport" content="width=device-width,initial-scale=1"><title>%1$s</title></head>
                <body style="margin:0;padding:0;background:#eef2f7;font-family:'Segoe UI',Arial,sans-serif">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#eef2f7">
                <tr><td align="center" style="padding:32px 12px">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" \
                style="max-width:560px;background:#ffffff;border:1px solid #dbe2eb;border-radius:12px">
                <tr><td style="padding:22px 32px;background:#0c4c7b;border-radius:12px 12px 0 0;color:#ffffff">\
                <div style="font-size:20px;font-weight:bold">GS E&amp;C</div>\
                <div style="font-size:13px;color:#dbe9f5">Document Portal</div></td></tr>
                <tr><td style="padding:32px">
                <h1 style="margin:0 0 20px;font-size:22px;line-height:1.3;color:#172033">%1$s</h1>
                %2$s%3$s
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" \
                style="margin:4px 0 24px;background:#f5f8fc;border:1px solid #dbe2eb;border-radius:8px">
                %4$s</table>
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:0 0 24px"><tr>\
                <td style="background:#0c4c7b;border-radius:8px"><a href="%5$s" \
                style="display:inline-block;padding:13px 28px;color:#ffffff;font-size:15px;font-weight:bold;\
                text-decoration:none">%6$s</a></td></tr></table>
                %7$s
                <p style="margin:0;font-size:12px;line-height:1.5;color:#6f7b8e">If the button does not work, copy \
                this address into your browser:<br><a href="%5$s" style="color:#0c4c7b;word-break:break-all">%5$s</a></p>
                </td></tr>
                <tr><td style="padding:18px 32px;border-top:1px solid #e3e7ed;font-size:12px;color:#6f7b8e">%8$s</td></tr>
                </table></td></tr></table></body></html>
                """.formatted(
                escape(heading),
                paragraph("#172033", "15px", "Hello " + escape(greetingName) + ","),
                body,
                rows,
                escape(buttonUrl),
                escape(buttonLabel),
                small,
                escape(FOOTER));
    }

    private static String paragraph(String color, String size, String escapedText) {
        return "<p style=\"margin:0 0 16px;font-size:" + size + ";line-height:1.6;color:" + color + "\">"
                + escapedText + "</p>\n";
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }
}
