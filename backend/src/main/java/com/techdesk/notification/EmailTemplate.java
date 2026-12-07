package com.techdesk.notification;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.util.HtmlUtils;

/**
 * Builds the HTML and plain-text body of every TechDesk e-mail with one consistent layout
 * (navy header, violet/blue accents, crimson for critical alerts). E-mail clients ignore
 * stylesheets, so all styles are inline. Every value is HTML-escaped.
 *
 * <p>Each message carries a banner that identifies it as a TechDesk test notification.
 */
public final class EmailTemplate {

    static final String SUBJECT_PREFIX = "[TechDesk Test] ";
    static final String DISCLAIMER =
            "TechDesk test notification from a student portfolio project. "
                    + "This is not an official university communication.";

    private static final String NAVY = "#192238";
    private static final String PRIMARY = "#5145A5";
    private static final String VIOLET = "#7562C8";
    private static final String CORPORATE = "#3564B8";
    private static final String CRIMSON = "#B9384B";
    private static final String CRIMSON_SOFT = "#FBEAEC";
    private static final String CANVAS = "#F5F6FA";
    private static final String LINE = "#E3E6EE";
    private static final String MUTED = "#5B6478";

    private final String eyebrow;
    private final String heading;
    private final List<String> paragraphs = new ArrayList<>();
    private final Map<String, String> details = new LinkedHashMap<>();
    private boolean critical;
    private String quoteLabel;
    private String quote;
    private String actionLabel;
    private String actionUrl;

    private EmailTemplate(String eyebrow, String heading) {
        this.eyebrow = eyebrow;
        this.heading = heading;
    }

    /** @param eyebrow short category line above the heading, e.g. "Ticket assigned" */
    public static EmailTemplate of(String eyebrow, String heading) {
        return new EmailTemplate(eyebrow, heading);
    }

    public EmailTemplate paragraph(String text) {
        paragraphs.add(text);
        return this;
    }

    /** Adds a row to the details table; {@code null} values are left out. */
    public EmailTemplate detail(String name, String value) {
        if (value != null) {
            details.put(name, value);
        }
        return this;
    }

    public EmailTemplate quote(String label, String text) {
        this.quoteLabel = label;
        this.quote = text;
        return this;
    }

    public EmailTemplate action(String label, String url) {
        this.actionLabel = label;
        this.actionUrl = url;
        return this;
    }

    /** Uses the crimson accent for urgent alerts. */
    public EmailTemplate critical() {
        this.critical = true;
        return this;
    }

    public EmailContent render(String subject) {
        return new EmailContent(SUBJECT_PREFIX + subject, html(), text());
    }

    private String html() {
        String accent = critical ? CRIMSON : VIOLET;
        StringBuilder body = new StringBuilder();
        body.append("<p style=\"margin:0 0 6px;font-size:12px;font-weight:600;letter-spacing:.06em;"
                + "text-transform:uppercase;color:").append(accent).append("\">").append(esc(eyebrow)).append("</p>");
        body.append("<h1 style=\"margin:0 0 16px;font-size:20px;line-height:1.3;color:").append(NAVY)
                .append("\">").append(esc(heading)).append("</h1>");
        for (String paragraph : paragraphs) {
            body.append("<p style=\"margin:0 0 14px;font-size:14px;line-height:1.6\">").append(esc(paragraph)).append("</p>");
        }
        if (!details.isEmpty()) {
            body.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" width=\"100%\" "
                    + "style=\"margin:6px 0 18px;border:1px solid ").append(LINE).append(";border-radius:6px;font-size:13px\">");
            details.forEach((name, value) -> body.append("<tr><td style=\"padding:8px 12px;width:34%;color:").append(MUTED)
                    .append(";border-bottom:1px solid ").append(LINE).append("\">").append(esc(name))
                    .append("</td><td style=\"padding:8px 12px;font-weight:600;border-bottom:1px solid ").append(LINE)
                    .append("\">").append(esc(value)).append("</td></tr>"));
            body.append("</table>");
        }
        if (quote != null) {
            body.append("<p style=\"margin:0 0 6px;font-size:12px;color:").append(MUTED).append("\">")
                    .append(esc(quoteLabel)).append("</p>");
            body.append("<div style=\"margin:0 0 18px;padding:10px 14px;border-left:3px solid ").append(CORPORATE)
                    .append(";background:").append(CANVAS).append(";font-size:14px;line-height:1.6;white-space:pre-line\">")
                    .append(esc(quote)).append("</div>");
        }
        if (actionUrl != null) {
            body.append("<a href=\"").append(esc(actionUrl)).append("\" style=\"display:inline-block;padding:10px 18px;"
                    + "border-radius:6px;background:").append(critical ? CRIMSON : PRIMARY)
                    .append(";color:#ffffff;font-size:14px;font-weight:600;text-decoration:none\">")
                    .append(esc(actionLabel)).append("</a>");
        }

        return "<!doctype html><html><body style=\"margin:0;padding:0;background:" + CANVAS + ";"
                + "font-family:'Segoe UI',Arial,Helvetica,sans-serif;color:" + NAVY + "\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr>"
                + "<td align=\"center\" style=\"padding:24px 12px\">"
                + "<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" "
                + "style=\"max-width:600px;width:100%;background:#ffffff;border:1px solid " + LINE + ";border-radius:8px\">"
                + "<tr><td style=\"background:" + NAVY + ";padding:16px 24px;border-radius:8px 8px 0 0;"
                + "border-bottom:3px solid " + accent + "\">"
                + "<span style=\"display:inline-block;padding:4px 7px;border-radius:5px;background:" + PRIMARY + ";"
                + "color:#ffffff;font-size:12px;font-weight:700\">TD</span>"
                + "<span style=\"margin-left:10px;color:#ffffff;font-size:15px;font-weight:600\">TechDesk</span>"
                + "<span style=\"margin-left:6px;color:#AFA6E6;font-size:13px\">Notifications</span></td></tr>"
                + "<tr><td style=\"background:" + CRIMSON_SOFT + ";color:" + CRIMSON + ";padding:8px 24px;font-size:12px\">"
                + esc(DISCLAIMER) + "</td></tr>"
                + "<tr><td style=\"padding:24px\">" + body + "</td></tr>"
                + "<tr><td style=\"padding:14px 24px;border-top:1px solid " + LINE + ";font-size:12px;color:" + MUTED + "\">"
                + "Automatic message from TechDesk. Please do not reply. "
                + "You receive it because you are a participant or administrator in the TechDesk test environment."
                + "</td></tr></table></td></tr></table></body></html>";
    }

    private String text() {
        StringBuilder text = new StringBuilder()
                .append(DISCLAIMER).append("\n\n")
                .append(eyebrow.toUpperCase()).append('\n')
                .append(heading).append("\n\n");
        paragraphs.forEach(paragraph -> text.append(paragraph).append("\n\n"));
        details.forEach((name, value) -> text.append(name).append(": ").append(value).append('\n'));
        if (quote != null) {
            text.append('\n').append(quoteLabel).append(":\n").append(quote).append('\n');
        }
        if (actionUrl != null) {
            text.append('\n').append(actionLabel).append(": ").append(actionUrl).append('\n');
        }
        return text.append("\n-- \nAutomatic message from TechDesk. Please do not reply.\n").toString();
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
