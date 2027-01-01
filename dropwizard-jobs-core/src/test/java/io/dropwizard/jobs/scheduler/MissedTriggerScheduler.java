package io.dropwizard.jobs.scheduler;

import io.dropwizard.jobs.DefaultQuartzConfiguration;
import io.dropwizard.jobs.ScheduledJob;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.Trigger;
import org.quartz.impl.StdSchedulerFactory;

import java.util.Date;
import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Starts an in-memory scheduler after a strategy-built trigger has missed its first fire time.
 */
final class MissedTriggerScheduler implements AutoCloseable {
    private final Scheduler scheduler;
    private final Trigger trigger;

    MissedTriggerScheduler(ScheduledJob scheduled, Job job, Date missedStart) throws SchedulerException {
        Properties properties = new Properties();
        properties.putAll(DefaultQuartzConfiguration.get());
        properties.setProperty("org.quartz.scheduler.instanceName", "missed-trigger-" + UUID.randomUUID());
        properties.setProperty("org.quartz.threadPool.threadCount", "1");
        scheduler = new StdSchedulerFactory(properties).getScheduler();
        try {
            trigger = scheduled.getTrigger().getTriggerBuilder().startAt(missedStart).build();
            assertEquals(scheduled.getTrigger().getMisfireInstruction(), trigger.getMisfireInstruction());
            scheduler.setJobFactory((bundle, ignored) -> job);
            scheduler.scheduleJob(JobBuilder.newJob(scheduled.getClazz()).withIdentity(scheduled.getJobKey()).build(), trigger);
            scheduler.start();
        } catch (Throwable failure) {
            scheduler.shutdown(false);
            throw failure;
        }
    }

    Trigger currentTrigger() throws SchedulerException {
        return scheduler.getTrigger(trigger.getKey());
    }

    Trigger.TriggerState state() throws SchedulerException {
        return scheduler.getTriggerState(trigger.getKey());
    }

    @Override
    public void close() throws SchedulerException {
        scheduler.shutdown(true);
    }
}
