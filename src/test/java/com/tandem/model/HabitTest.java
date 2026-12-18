package com.tandem.model;

import org.junit.jupiter.api.Test;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class HabitTest {
    @Test void selectedDayHabitUsesItsWeekdayRules(){Habit habit=new Habit(mock(UserAccount.class),"Read",null,"Personal",Habit.Frequency.SELECTED_DAYS,"MONDAY,FRIDAY",2,LocalDate.of(2026,11,1),null);assertTrue(habit.scheduledOn(LocalDate.of(2026,11,23)));assertFalse(habit.scheduledOn(LocalDate.of(2026,11,24)));assertFalse(habit.scheduledOn(LocalDate.of(2026,10,30)));}
    @Test void dailyHabitCanResumeAfterAnUnscheduledStartDate(){Habit habit=new Habit(mock(UserAccount.class),"Walk",null,"Health",Habit.Frequency.DAILY,null,7,LocalDate.of(2026,11,23),null);assertFalse(habit.scheduledOn(LocalDate.of(2026,11,22)));assertTrue(habit.scheduledOn(LocalDate.of(2026,11,23)));}
}
