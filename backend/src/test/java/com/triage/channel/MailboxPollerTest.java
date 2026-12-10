package com.triage.channel;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The part of mail handling that actually breaks: getting readable text out of
 * a MIME tree. Connecting to IMAP is the mail library's job and is not worth
 * mocking; picking the right part out of a phone's multipart message is ours.
 */
class MailboxPollerTest {

    private static MimeMessage message() {
        return new MimeMessage(Session.getInstance(new Properties()));
    }

    @Test
    @DisplayName("a plain-text email is taken as it is")
    void plainText() throws Exception {
        MimeMessage mail = message();
        mail.setText("Our checkout is down and customers cannot pay.");
        mail.saveChanges();

        assertThat(MailboxPoller.extractText(mail))
                .isEqualTo("Our checkout is down and customers cannot pay.");
    }

    @Test
    @DisplayName("a phone's multipart message prefers the plain part over the HTML one")
    void multipartPrefersPlain() throws Exception {
        MimeBodyPart plain = new MimeBodyPart();
        plain.setText("Payments are failing for every customer.", "utf-8", "plain");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent("<p>Payments are <b>failing</b></p>", "text/html; charset=utf-8");

        MimeMultipart body = new MimeMultipart("alternative");
        body.addBodyPart(html);     // deliberately first, as most clients send it
        body.addBodyPart(plain);

        MimeMessage mail = message();
        mail.setContent(body);
        mail.saveChanges();   // without this the Content-Type header is never written

        assertThat(MailboxPoller.extractText(mail))
                .isEqualTo("Payments are failing for every customer.");
    }

    @Test
    @DisplayName("HTML-only mail falls back to stripped text rather than nothing")
    void htmlOnly() throws Exception {
        MimeMessage mail = message();
        mail.setContent("<p>Checkout is broken.</p><p>Nobody can pay.</p>",
                "text/html; charset=utf-8");
        mail.saveChanges();

        assertThat(MailboxPoller.extractText(mail))
                .contains("Checkout is broken.")
                .contains("Nobody can pay.")
                .doesNotContain("<p>");
    }

    @Test
    @DisplayName("an attachment is skipped, not treated as the message body")
    void skipsAttachments() throws Exception {
        MimeBodyPart text = new MimeBodyPart();
        text.setText("See the log attached.", "utf-8", "plain");
        MimeBodyPart file = new MimeBodyPart();
        file.setContent("binary-ish log contents", "text/plain");
        file.setDisposition(jakarta.mail.Part.ATTACHMENT);
        file.setFileName("server.log");

        MimeMultipart body = new MimeMultipart("mixed");
        body.addBodyPart(file);
        body.addBodyPart(text);

        MimeMessage mail = message();
        mail.setContent(body);
        mail.saveChanges();

        assertThat(MailboxPoller.extractText(mail)).isEqualTo("See the log attached.");
    }

    @Test
    @DisplayName("a message whose header lies about its type does not throw")
    void toleratesMismatchedContentType() throws Exception {
        MimeBodyPart plain = new MimeBodyPart();
        plain.setText("Card declined again", "utf-8", "plain");
        MimeMultipart body = new MimeMultipart("alternative");
        body.addBodyPart(plain);

        MimeMessage mail = message();
        mail.setContent(body);
        // saveChanges() deliberately not called: the header still says
        // text/plain while the body is multipart, as malformed mail does.

        assertThat(MailboxPoller.extractText(mail)).isEqualTo("Card declined again");
    }

    @Test
    @DisplayName("stripping HTML drops scripts and styles, not the words")
    void stripsHtmlSafely() {
        String stripped = MailboxPoller.stripHtml(
                "<style>p{color:red}</style><p>Card declined</p>"
                        + "<script>alert(1)</script><p>since 2pm</p>");

        assertThat(stripped).contains("Card declined").contains("since 2pm");
        assertThat(stripped).doesNotContain("alert(1)").doesNotContain("color:red");
    }

    @Test
    @DisplayName("entities come back as the characters people wrote")
    void decodesEntities() {
        assertThat(MailboxPoller.stripHtml("<p>R&amp;D &lt;urgent&gt;&nbsp;now</p>"))
                .isEqualTo("R&D <urgent> now");
    }
}
