package io.dropwizard.jobs;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.glassfish.hk2.api.Filter;
import org.glassfish.hk2.api.ServiceHandle;
import org.glassfish.hk2.api.ServiceLocator;
import org.glassfish.hk2.api.ServiceLocatorFactory;
import org.glassfish.hk2.utilities.BuilderHelper;
import org.glassfish.hk2.utilities.ServiceLocatorUtilities;
import org.glassfish.hk2.utilities.binding.AbstractBinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.quartz.JobDetail;
import org.quartz.JobBuilder;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.spi.TriggerFiredBundle;

import java.util.ArrayList;
import java.util.List;

public class Hk2JobFactoryTest {

    private ServiceLocator locator;
    private Filter jobFilter;
    private Hk2JobFactory jobFactory;
    private ServiceLocator emptyLocator;

    @AfterEach
    public void destroyLocators() {
        if (emptyLocator != null) {
            ServiceLocatorFactory.getInstance().destroy(emptyLocator);
        }
        if (locator != null) {
            ServiceLocatorFactory.getInstance().destroy(locator);
        }
    }

    @BeforeEach
    public void setUp() {
        locator = ServiceLocatorUtilities.createAndPopulateServiceLocator("testLocatorFactory" + System.nanoTime());
        
        // Bind jobs with Job.class as contract - this is required for Hk2JobFactory to find them
        ServiceLocatorUtilities.bind(locator, new AbstractBinder() {
            @Override
            protected void configure() {
                bind(ApplicationStartTestJob.class).to(Job.class);
                bind(ApplicationStopTestJob.class).to(Job.class).in(jakarta.inject.Singleton.class);
            }
        });
        
        // Force reification by getting all services handles - this initializes the descriptors properly
        locator.getAllServiceHandles(Job.class);
        
        jobFilter = BuilderHelper.createContractFilter(Job.class.getName());
        jobFactory = new Hk2JobFactory(locator, jobFilter);
    }

    @Test
    public void testNewJobReturnsServiceFromLocator() throws Exception {
        TriggerFiredBundle bundle = mock(TriggerFiredBundle.class);
        Scheduler scheduler = mock(Scheduler.class);
        JobDetail jobDetail = mock(JobDetail.class);
        
        when(bundle.getJobDetail()).thenReturn(jobDetail);
        when(jobDetail.getKey()).thenReturn(JobKey.jobKey("testJob"));
        when(jobDetail.getJobClass()).thenReturn((Class) ApplicationStartTestJob.class);
        
        org.quartz.Job job = jobFactory.newJob(bundle, scheduler);
        
        assertThat(job, is(instanceOf(ApplicationStartTestJob.class)));
    }

    @Test
    public void factoryCallsRespectSingletonAndPerLookupScopes() {
        TriggerFiredBundle perLookup = mock(TriggerFiredBundle.class);
        when(perLookup.getJobDetail()).thenReturn(JobBuilder.newJob(ApplicationStartTestJob.class).build());
        assertNotSame(jobFactory.newJob(perLookup, null), jobFactory.newJob(perLookup, null));

        TriggerFiredBundle singleton = mock(TriggerFiredBundle.class);
        when(singleton.getJobDetail()).thenReturn(JobBuilder.newJob(ApplicationStopTestJob.class).build());
        assertSame(jobFactory.newJob(singleton, null), jobFactory.newJob(singleton, null));
    }

    @Test
    public void skipsHandlesWithoutActiveDescriptor() {
        List<ServiceHandle<?>> handles = new ArrayList<>();
        handles.add(mock(ServiceHandle.class));
        handles.addAll(locator.getAllServiceHandles(jobFilter));
        ServiceLocator mixedLocator = mock(ServiceLocator.class);
        when(mixedLocator.getAllServiceHandles(jobFilter)).thenReturn(handles);
        TriggerFiredBundle bundle = mock(TriggerFiredBundle.class);
        when(bundle.getJobDetail()).thenReturn(JobBuilder.newJob(ApplicationStartTestJob.class).build());

        assertThat(new Hk2JobFactory(mixedLocator, jobFilter).newJob(bundle, null), is(instanceOf(ApplicationStartTestJob.class)));
    }

    @Test
    public void testNewJobThrowsWhenJobNotFound() throws Exception {
        // Create a new factory with an empty locator
        emptyLocator = ServiceLocatorUtilities.createAndPopulateServiceLocator("emptyLocator" + System.nanoTime());
        Hk2JobFactory emptyFactory = new Hk2JobFactory(emptyLocator, jobFilter);
        
        TriggerFiredBundle bundle = mock(TriggerFiredBundle.class);
        Scheduler scheduler = mock(Scheduler.class);
        JobDetail jobDetail = mock(JobDetail.class);
        
        when(bundle.getJobDetail()).thenReturn(jobDetail);
        when(jobDetail.getKey()).thenReturn(JobKey.jobKey("testJob"));
        when(jobDetail.getJobClass()).thenReturn((Class) ApplicationStartTestJob.class);
        
        assertThrows(IllegalStateException.class, () -> {
            emptyFactory.newJob(bundle, scheduler);
        });
    }
}
