package com.triage.channel;

import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import com.triage.service.TriageService;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.FlagTerm;
import java.time.Instant;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reads a real mailbox over IMAP and feeds anything new into triage.
 *
 * <p>The other way in is a provider webhook ({@code /channels/email}), which is
 * what production should use: lower latency, no credentials to store, and the
 * provider handles retries. This exists because a webhook needs a domain whose
 * MX records you control, and a demo often has neither. Point this at any
 * mailbox — a spare Gmail account is enough — and messages sent to that address
 * appear on the dashboard within one polling interval.
 *
 * <p>Off unless {@code triage.mailbox.enabled} is true, so the application
 * starts normally with no mail configuration at all.
 *
 * <p>Already-read mail is skipped: the poller asks only for UNSEEN messages and
 * marks each one SEEN as it goes. That makes the mailbox itself the record of
 * what has been handled, so a restart does not re-ingest the inbox. The
 * Message-ID still guards against duplicates if a message is marked unread by
 * hand.
 */
@Component
@ConditionalOnProperty(name = "triage.mailbox.enabled", havingValue = "true")
public class MailboxPoller {

    private static final Logger log = LoggerFactory.getLogger(MailboxPoller.class);

    /** Never pull more than this in one pass, however full the inbox is. */
    private static final int BATCH = 25;

    private final TriageService triageService;
    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final String folderName;
    private final String tenantId;
    private final CustomerPlan defaultPlan;

    public MailboxPoller(
            TriageService triageService,
            @Value("${triage.mailbox.host:imap.gmail.com}") String host,
            @Value("${triage.mailbox.port:993}") int port,
            @Value("${triage.mailbox.username:}") String username,
            @Value("${triage.mailbox.password:}") String password,
            @Value("${triage.mailbox.folder:INBOX}") String folderName,
            @Value("${triage.mailbox.tenant:default}") String tenantId,
            @Value("${triage.mailbox.default-plan:STANDARD}") CustomerPlan defaultPlan) {
        this.triageService = triageService;
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
        this.folderName = folderName;
        this.tenantId = tenantId;
        this.defaultPlan = defaultPlan;
    }

    @Scheduled(
            initialDelayString = "${triage.mailbox.initial-delay-ms:10000}",
            fixedDelayString = "${triage.mailbox.poll-interval-ms:20000}")
    public void poll() {
        if (username.isBlank() || password.isBlank()) {
            log.warn("Mailbox polling is enabled but no username/password is set — skipping");
            return;
        }

        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");
        props.put("mail.imaps.host", host);
        props.put("mail.imaps.port", String.valueOf(port));
        props.put("mail.imaps.ssl.enable", "true");
        props.put("mail.imaps.connectiontimeout", "10000");
        props.put("mail.imaps.timeout", "15000");

        Store store = null;
        Folder folder = null;
        try {
            store = Session.getInstance(props).getStore("imaps");
            store.connect(host, port, username, password);

            folder = store.getFolder(folderName);
            folder.open(Folder.READ_WRITE);

            Message[] unread = folder.search(new FlagTerm(new Flags(Flags.Flag.SEEN), false));
            int taken = Math.min(unread.length, BATCH);
            if (taken > 0) {
                log.info("Mailbox {}: {} unread message(s), ingesting {}", username, unread.length, taken);
            }

            for (int i = 0; i < taken; i++) {
                Message message = unread[i];
                try {
                    ingest(message);
                    message.setFlag(Flags.Flag.SEEN, true);
                } catch (Exception e) {
                    // Leave it unread so the next pass retries it, but do not
                    // let one unreadable message stall the whole mailbox.
                    log.warn("Could not ingest a message: {}", e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("Mailbox poll failed ({}): {}", host, e.getMessage());
        } finally {
            close(folder, store);
        }
    }

    private void ingest(Message message) throws Exception {
        String body = extractText(message);
        if (body == null || body.isBlank()) {
            body = message.getSubject() == null ? "(empty message)" : message.getSubject();
        }

        triageService.triage(new InboundMessage(
                tenantId,
                Channel.EMAIL,
                messageId(message),
                sender(message),
                defaultPlan,
                message.getSubject(),
                body,
                message.getReceivedDate() == null ? Instant.now() : message.getReceivedDate().toInstant(),
                "imap"));
    }

    /** The RFC 822 Message-ID, which is what makes re-ingestion a no-op. */
    private static String messageId(Message message) throws Exception {
        if (message instanceof MimeMessage mime && mime.getMessageID() != null) {
            return mime.getMessageID();
        }
        String[] header = message.getHeader("Message-ID");
        return header != null && header.length > 0 ? header[0] : null;
    }

    private static String sender(Message message) throws Exception {
        var from = message.getFrom();
        return from != null && from.length > 0 ? from[0].toString() : null;
    }

    /**
     * Pull the readable text out of a MIME tree.
     *
     * <p>Real mail is rarely one flat string: phones send multipart/alternative
     * with a plain part and an HTML part, and anything with an attachment nests
     * further. Plain text is preferred; HTML is stripped only when there is
     * nothing else, because tag-stripping is lossy.
     */
    static String extractText(Part part) throws Exception {
        Object content = part.getContent();

        // Trust the payload over the header. A malformed message can declare
        // text/plain and carry a multipart body, and a blind cast there turns
        // one bad email into a stack trace.
        if (part.isMimeType("text/plain") && content instanceof String text) {
            return text;
        }
        if (content instanceof Multipart multipart) {
            String html = null;
            for (int i = 0; i < multipart.getCount(); i++) {
                Part child = multipart.getBodyPart(i);
                if (Part.ATTACHMENT.equalsIgnoreCase(child.getDisposition())) {
                    continue;
                }
                String text = extractText(child);
                if (text == null || text.isBlank()) {
                    continue;
                }
                if (child.isMimeType("text/plain")) {
                    return text;            // the good case: take it and stop
                }
                html = text;
            }
            return html;
        }
        if (part.isMimeType("text/html") && content instanceof String html) {
            return stripHtml(html);
        }
        return content instanceof String text ? text : null;
    }

    /** Last resort for HTML-only mail: enough to triage, not a renderer. */
    static String stripHtml(String html) {
        return html
                .replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</p>", "\n\n")
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replaceAll("[ \\t]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private static void close(Folder folder, Store store) {
        try {
            if (folder != null && folder.isOpen()) {
                folder.close(false);
            }
        } catch (Exception ignored) {
            // closing a broken connection is not worth reporting
        }
        try {
            if (store != null && store.isConnected()) {
                store.close();
            }
        } catch (Exception ignored) {
            // same
        }
    }
}
