package com.tandem.model;

import org.junit.jupiter.api.Test;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ScheduledActivityTest {
    private ScheduledActivity activity(ScheduledActivity.Recurrence recurrence,String days,LocalDate until){
        return new ScheduledActivity(mock(UserAccount.class),"Study","",LocalDate.of(2026,11,23),LocalTime.of(9,0),LocalTime.of(10,0),false,"Study",TaskRecord.Priority.HIGH,"",null,null,recurrence,days,until,-1);
    }
    @Test void weekdayRecurrenceSkipsWeekendAndStopsAtItsEndDate(){var a=activity(ScheduledActivity.Recurrence.WEEKDAYS,null,LocalDate.of(2026,11,27));assertTrue(a.occursOn(LocalDate.of(2026,11,24)));assertFalse(a.occursOn(LocalDate.of(2026,11,28)));assertFalse(a.occursOn(LocalDate.of(2026,11,30)));}
    @Test void customRecurrenceMatchesSelectedWeekdays(){var a=activity(ScheduledActivity.Recurrence.CUSTOM,"MONDAY,WEDNESDAY",null);assertTrue(a.occursOn(LocalDate.of(2026,11,25)));assertFalse(a.occursOn(LocalDate.of(2026,11,24)));}
    @Test void singleActivityDoesNotRepeat(){var a=activity(ScheduledActivity.Recurrence.NONE,null,null);assertTrue(a.occursOn(LocalDate.of(2026,11,23)));assertFalse(a.occursOn(LocalDate.of(2026,11,24)));}
}
