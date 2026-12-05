package com.toeic.nhom11.service;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
class RoadmapRulesTest {
    @Test void exactReadingMarker() {
        assertEquals(3,RoadmapRules.readingLevel(7,"[READING_PART7_LEVEL:3] text"));
        assertEquals(0,RoadmapRules.readingLevel(7,"[READING_PART6_LEVEL:3]"));
        assertEquals(0,RoadmapRules.readingLevel(5,"draft [READING_PART5_LEVEL:2]"));
    }
    @Test void scheduleWithinDates() {
        var a=LocalDate.of(2026,11,27); var b=a.plusDays(28);
        assertEquals(a.plusDays(7),RoadmapRules.due(a,b,0,4));
        assertEquals(b,RoadmapRules.due(a,b,3,4));
        assertEquals(a,RoadmapRules.due(a,a,0,1));
        assertThrows(IllegalArgumentException.class,()->RoadmapRules.due(b,a,0,1));
    }
}
