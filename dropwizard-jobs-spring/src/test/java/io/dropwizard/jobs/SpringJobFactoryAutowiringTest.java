package io.dropwizard.jobs;

import org.junit.jupiter.api.Test;
import org.quartz.JobBuilder;
import org.quartz.JobExecutionContext;
import org.quartz.SchedulerException;
import org.quartz.spi.TriggerFiredBundle;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SpringJobFactoryAutowiringTest {

    @Test
    void autowiringFailureIsReportedInsteadOfCreatingAnUninjectedJob() throws Exception {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.refresh();
            SchedulerException failure = assertThrows(SchedulerException.class,
                    () -> new SpringJobFactory(context).newJob(bundleFor(FieldInjectedTestJob.class), null));
            assertInstanceOf(UnsatisfiedDependencyException.class, failure.getCause());
            assertTrue(failure.getMessage().contains(FieldInjectedTestJob.class.getName()));
        }
    }

    @Test
    void reflectionIsStillUsedWhenTheContextCannotAutowire() throws Exception {
        ApplicationContext context = mock(ApplicationContext.class);
        when(context.getBean(ReflectiveTestJob.class)).thenThrow(new NoSuchBeanDefinitionException(ReflectiveTestJob.class));
        when(context.getAutowireCapableBeanFactory()).thenThrow(new IllegalStateException("autowiring unavailable"));

        assertEquals(ReflectiveTestJob.class,
                new SpringJobFactory(context).newJob(bundleFor(ReflectiveTestJob.class), null).getClass());
    }

    private TriggerFiredBundle bundleFor(Class<? extends Job> jobClass) {
        TriggerFiredBundle bundle = mock(TriggerFiredBundle.class);
        when(bundle.getJobDetail()).thenReturn(JobBuilder.newJob(jobClass).withIdentity("factory-test").build());
        return bundle;
    }

    public static class ReflectiveTestJob extends Job {
        @Override
        public void doJob(JobExecutionContext context) {
        }
    }

    public static class FieldInjectedTestJob extends ReflectiveTestJob {
        @Autowired
        String dependency;
    }
}
