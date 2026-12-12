package io.dropwizard.jobs.scheduler;

import io.dropwizard.jobs.MutableJobConfiguration;
import org.junit.jupiter.api.Test;
import org.quartz.CronTrigger;
import org.quartz.TriggerBuilder;

import java.text.ParseException;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;

class CronExpressionParserTest {

    private static final String TIMEZONE_PROPERTY = "io.github.dropwizard-jobs.timezone";

    private final CronExpressionParser parser = new CronExpressionParser(new MutableJobConfiguration());

    @Test
    void configuredTimezoneAppliesWhenExpressionHasNoSuffix() {
        CronTrigger trigger = build(londonParser(), "0 15 10 ? * *");
        assertEquals("Europe/London", trigger.getTimeZone().getID());
        assertEquals("0 15 10 ? * *", trigger.getCronExpression());
    }

    @Test
    void inlineTimezoneOverridesConfigurationAndIsRemovedFromExpression() {
        CronTrigger trigger = build(londonParser(), "  0 15 10 ? * *  [America/Los_Angeles]  ");
        assertEquals("America/Los_Angeles", trigger.getTimeZone().getID());
        assertEquals("0 15 10 ? * *", trigger.getCronExpression());
    }

    @Test
    void missingConfigurationUsesJvmTimezone() {
        assertEquals(TimeZone.getDefault(), build(new CronExpressionParser(null), "0 15 10 ? * *").getTimeZone());
    }

    @Test
    void rejectsMissingExpressionsWithAClearMessage() {
        for (String expression : Arrays.asList(null, "", " ")) {
            IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () -> parser.parse(expression));
            assertEquals("Cron expression must not be null or blank", failure.getMessage());
        }
    }

    @Test
    void rejectsMalformedTimezoneSuffixes() {
        for (String expression : List.of("0 15 10 ? * * ]UTC[", "0 15 10 ? * * [UTC] trailing",
                "0 15 10 ? * * [UTC][UTC]", "0 15 10 ? * * [UTC", "0 15 10 ? * * UTC]")) {
            IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () -> parser.parse(expression),
                    expression);
            assertTrue(failure.getMessage().startsWith("Invalid timezone suffix"), expression);
        }
    }

    @Test
    void rejectsUnknownTimezonesWithTheirCause() {
        for (String expression : List.of("0 15 10 ? * * []", "0 15 10 ? * * [Mars/Olympus]")) {
            IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () -> parser.parse(expression),
                    expression);
            assertInstanceOf(DateTimeException.class, failure.getCause(), expression);
        }
        IllegalArgumentException configured = assertThrows(IllegalArgumentException.class, () -> new CronExpressionParser(
                new MutableJobConfiguration().withQuartzProperty(TIMEZONE_PROPERTY, "Mars/Olympus")));
        assertInstanceOf(DateTimeException.class, configured.getCause());
    }

    @Test
    void invalidCronExpressionsKeepTheQuartzParseError() {
        RuntimeException failure = assertThrows(RuntimeException.class, () -> parser.parse("not a cron"));
        assertInstanceOf(ParseException.class, failure.getCause());
    }

    @Test
    void daylightSavingChangesUtcFireTimeWithoutChangingLocalSchedule() {
        CronTrigger trigger = (CronTrigger) TriggerBuilder.newTrigger()
                .startAt(Date.from(Instant.parse("2026-01-01T00:00:00Z")))
                .withSchedule(parser.parse("0 0 12 ? * * [Europe/Stockholm]")).build();
        assertEquals(Instant.parse("2026-03-28T11:00:00Z"), fireTimeAfter(trigger, "2026-03-28T00:00:00Z"));
        assertEquals(Instant.parse("2026-03-29T10:00:00Z"), fireTimeAfter(trigger, "2026-03-29T00:00:00Z"));
        assertEquals(Instant.parse("2026-10-24T10:00:00Z"), fireTimeAfter(trigger, "2026-10-24T00:00:00Z"));
        assertEquals(Instant.parse("2026-10-25T11:00:00Z"), fireTimeAfter(trigger, "2026-10-25T00:00:00Z"));
    }

    private static CronExpressionParser londonParser() {
        return new CronExpressionParser(new MutableJobConfiguration().withQuartzProperty(TIMEZONE_PROPERTY, "Europe/London"));
    }

    private static CronTrigger build(CronExpressionParser parser, String expression) {
        return (CronTrigger) TriggerBuilder.newTrigger().withSchedule(parser.parse(expression)).build();
    }

    private static Instant fireTimeAfter(CronTrigger trigger, String instant) {
        return trigger.getFireTimeAfter(Date.from(Instant.parse(instant))).toInstant();
    }
}
