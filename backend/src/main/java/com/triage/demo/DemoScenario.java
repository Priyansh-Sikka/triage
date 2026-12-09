package com.triage.demo;

import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import java.util.List;

/** Sample traffic for the demo, written to exercise every path through triage. */
public record DemoScenario(String name, String description, List<DemoMessage> messages) {

    public record DemoMessage(Channel channel, CustomerPlan plan, String customer, String subject, String text) {}

    private static DemoMessage msg(Channel c, CustomerPlan p, String who, String subject, String text) {
        return new DemoMessage(c, p, who, subject, text);
    }

    /**
     * The headline scenario: twelve messages about the same payment outage
     * arriving across four channels inside a few seconds. One incident, one
     * page — rather than twelve.
     */
    public static DemoScenario outage() {
        return new DemoScenario(
                "outage",
                "A payment outage reported across every channel at once",
                List.of(
                        msg(Channel.EMAIL, CustomerPlan.ENTERPRISE, "ops@northwind.example",
                                "Payments failing",
                                "Our customers cannot complete checkout. Every payment attempt has failed "
                                        + "for the last 20 minutes. This is costing us money right now."),
                        msg(Channel.WHATSAPP, CustomerPlan.PREMIUM, "+44 7700 900123", null,
                                "Payment failing on checkout!! none of our orders are going through"),
                        msg(Channel.EMAIL, CustomerPlan.STANDARD, "finance@acme.example",
                                "Cannot take payments",
                                "We can't take any payments since about 2pm. Customers are calling us. "
                                        + "Is there an outage?"),
                        msg(Channel.CHAT_HANDOFF, CustomerPlan.PREMIUM, "visitor-8812", null,
                                "Bot could not resolve: customer says checkout broken, card declined "
                                        + "repeatedly, payment failing for all their buyers"),
                        msg(Channel.VOICE, CustomerPlan.ENTERPRISE, "+91 98100 11223", null,
                                "Transcript: Hi, yes, we have a problem, the checkout is broken. "
                                        + "Payments are failing for every customer. We need this fixed urgently."),
                        msg(Channel.WHATSAPP, CustomerPlan.STANDARD, "+1 415 555 0132", null,
                                "checkout broken, payment failed 5 times"),

                        // Unrelated traffic arriving at the same time: must NOT be
                        // swept into the incident.
                        msg(Channel.EMAIL, CustomerPlan.FREE, "hello@startup.example",
                                "Pricing question",
                                "Hi! Loving the product. Could you send over your enterprise pricing tiers? "
                                        + "No rush at all."),
                        msg(Channel.EMAIL, CustomerPlan.STANDARD, "marketing@spam.example",
                                "GROW YOUR BUSINESS 10X",
                                "Dear Sir/Madam, we offer guaranteed SEO backlinks. Reply STOP to opt out."),
                        msg(Channel.CHAT_HANDOFF, CustomerPlan.STANDARD, "visitor-4410", null,
                                "Bot could not resolve: how do I export my invoices to CSV?"),
                        msg(Channel.EMAIL, CustomerPlan.PREMIUM, "cto@bigco.example",
                                "Considering alternatives",
                                "We've been patient about the reporting delays but we're now evaluating your "
                                        + "competitor and will decide at the end of the month."),
                        msg(Channel.EMAIL, CustomerPlan.STANDARD, "dev@acme.example",
                                "Minor UI glitch",
                                "The date picker is one pixel off on Safari. Not urgent, just noting it."),
                        msg(Channel.VOICE, CustomerPlan.STANDARD, "+44 20 7946 0000", null,
                                "Transcript: Hello, I wanted to say the new dashboard is excellent. "
                                        + "That is all, thank you.")));
    }

    /** Everyday traffic with no incident in it, for the quiet-queue view. */
    public static DemoScenario mixed() {
        return new DemoScenario(
                "mixed",
                "Ordinary day: questions, a bug, a lead, some spam",
                List.of(
                        msg(Channel.EMAIL, CustomerPlan.STANDARD, "sam@acme.example",
                                "Reset link not arriving",
                                "I've requested a password reset four times and nothing arrives. "
                                        + "My address is sam@acme.example and my number is +44 7700 900555."),
                        msg(Channel.WHATSAPP, CustomerPlan.FREE, "+91 99999 88888", null,
                                "how much is the pro plan?"),
                        msg(Channel.EMAIL, CustomerPlan.ENTERPRISE, "security@bank.example",
                                "Possible data leak",
                                "One of our analysts can see another tenant's records in the export. "
                                        + "Please treat as a potential data leak."),
                        msg(Channel.CHAT_HANDOFF, CustomerPlan.STANDARD, "visitor-2201", null,
                                "Bot could not resolve: customer asking for a refund on a double charge, "
                                        + "card ending 4242, charged twice on the 3rd"),
                        msg(Channel.EMAIL, CustomerPlan.FREE, "noreply@newsletter.example",
                                "This week in tech",
                                "Your weekly digest of industry news. Unsubscribe any time."),
                        msg(Channel.VOICE, CustomerPlan.PREMIUM, "+1 202 555 0144", null,
                                "Transcript: the reports page has been slow all week, takes about "
                                        + "thirty seconds to load. We can still use it but it's painful.")));
    }

    public static DemoScenario byName(String name) {
        return "mixed".equalsIgnoreCase(name) ? mixed() : outage();
    }
}
