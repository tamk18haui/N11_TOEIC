package com.toeic.nhom11.exam.student;

/** Linear demonstration estimate, deliberately not an ETS conversion table. */
public final class ExamDisplayScore {
    private ExamDisplayScore(){}
    public static int estimate(int correct){
        int raw=Math.max(0,Math.min(100,correct));
        return 5 + 5*(int)Math.round(98.0*raw/100.0);
    }
}
