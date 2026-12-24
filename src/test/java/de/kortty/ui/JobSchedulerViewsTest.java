package de.kortty.ui;

import de.kortty.jobscheduler.JobSchedule;
import org.testng.annotations.Test;
import java.util.List;

import static com.google.common.truth.Truth.assertThat;

class JobSchedulerViewsTest {
    @Test
    void dragRespectsOvernightWindowsAndOtherFixedStarts() {
        JobSchedule schedule = new JobSchedule();
        schedule.setWindowStartTime("22:00");
        schedule.setWindowEndTime("03:00");
        schedule.setFixedTimes(List.of("22:30", "02:00"));
        assertThat(JobSchedulerViews.canMove(schedule, "22:30", "01:00")).isTrue();
        assertThat(JobSchedulerViews.canMove(schedule, "22:30", "03:30")).isFalse();
        assertThat(JobSchedulerViews.canMove(schedule, "22:30", "02:00")).isFalse();
        assertThat(JobSchedulerViews.canMove(schedule, "23:00", "01:30")).isFalse();
    }

    @Test
    void onlySimpleStartsAndFixedTimesCanMove() {
        JobSchedule schedule = new JobSchedule();
        assertThat(JobSchedulerViews.canMove(schedule, "00:00", "13:00")).isTrue();
        schedule.setIntervalMinutes(10);
        assertThat(JobSchedulerViews.canMove(schedule, "00:00", "13:00")).isFalse();
    }
}
