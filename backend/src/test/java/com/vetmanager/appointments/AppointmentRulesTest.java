package com.vetmanager.appointments;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import com.vetmanager.appointments.AppointmentDtos.Status;
import com.vetmanager.appointments.AppointmentDtos.Window;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppointmentRulesTest {
    @Test
    void adjacentAppointmentsAreCompatibleButOverlappingMinutesAreNot() {
        Instant start = Instant.parse("2026-11-04T15:00:00Z");
        var first = AppointmentRules.slot(start, 30);
        assertThat(AppointmentRules.overlaps(first, AppointmentRules.slot(start.plusSeconds(1800), 30))).isFalse();
        assertThat(AppointmentRules.overlaps(first, AppointmentRules.slot(start.plusSeconds(1740), 30))).isTrue();
    }

    @Test
    void requiresAWindowForTheEntireSlotAndRejectsAmbiguousLocalTimes() {
        var zone = ZoneId.of("America/Mexico_City");
        var day = LocalDate.of(2026, 11, 4);
        var start = AppointmentRules.resolve(day, LocalTime.of(11, 30), zone);
        var windows = List.of(new Window(3, LocalTime.of(9, 0), LocalTime.of(12, 0)));
        assertThat(AppointmentRules.covers(AppointmentRules.slot(start, 30), windows, zone)).isTrue();
        assertThat(AppointmentRules.covers(AppointmentRules.slot(start, 31), windows, zone)).isFalse();
        assertThatThrownBy(() -> AppointmentRules.resolve(LocalDate.of(2026, 11, 1),
                LocalTime.of(1, 30), ZoneId.of("America/New_York"))).isInstanceOf(AgendaError.class);
    }

    @Test
    void guardsTerminalStatesAndEarlyNoShows() {
        Instant start = Instant.parse("2026-11-04T15:00:00Z");
        assertThatThrownBy(() -> AppointmentRules.transition(Status.PENDING, Status.NO_SHOW, start, start.minusSeconds(1), null))
                .isInstanceOf(AgendaError.class);
        assertThatThrownBy(() -> AppointmentRules.transition(Status.CANCELLED, Status.CONFIRMED, start, start, null))
                .isInstanceOf(AgendaError.class);
        AppointmentRules.transition(Status.CHECKED_IN, Status.IN_PROGRESS, start, start, null);
    }
}
