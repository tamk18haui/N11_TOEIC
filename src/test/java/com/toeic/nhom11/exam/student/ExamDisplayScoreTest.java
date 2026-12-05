package com.toeic.nhom11.exam.student;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ExamDisplayScoreTest {
    @Test void endpoints(){assertEquals(5,ExamDisplayScore.estimate(0));assertEquals(495,ExamDisplayScore.estimate(100));}
    @Test void monotonicAndBounded(){int last=0;for(int i=0;i<=100;i++){int s=ExamDisplayScore.estimate(i);assertTrue(s>=last&&s<=495&&s%5==0);last=s;}}
    @Test void clamps(){assertEquals(5,ExamDisplayScore.estimate(-1));assertEquals(495,ExamDisplayScore.estimate(101));}
}
