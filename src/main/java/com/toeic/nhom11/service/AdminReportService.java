package com.toeic.nhom11.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class AdminReportService {
    private final JdbcTemplate db;
    private final StudyTrackingService tracking;
    public AdminReportService(JdbcTemplate db, StudyTrackingService tracking) { this.db=db; this.tracking=tracking; }

    public record Report(String title, String period, String generated, String scope,
                         List<List<Object>> summary, List<List<Object>> skills,
                         List<List<Object>> daily, List<List<Object>> students) {}
    static List<Object> row(Object... values) { return Arrays.asList(values); }
    private static String skill(Object value) { return switch(String.valueOf(value)) {
        case "VOCAB" -> "Từ vựng"; case "GRAMMAR" -> "Ngữ pháp";
        case "LISTENING" -> "Listening"; case "READING" -> "Reading"; case "EXAM" -> "Thi thử";
        default -> String.valueOf(value); }; }
    private static List<Object> student(Map<String,Object> s, Map<String,Object> totals) {
        return row(s.get("id"),s.get("full_name"),s.get("email"),totals.get("attempts"),totals.get("accuracy"),totals.get("exam_average"));
    }
    @Transactional(readOnly=true)
    public Report build(int days, String query, Long userId) {
        days=days==7||days==30?days:0;
        String q=query==null?"":query.strip(); if(q.length()>100)q=q.substring(0,100);
        Map<String,Object> selected=null;
        if(userId!=null) selected=db.queryForList("SELECT u.id,u.email,COALESCE(p.full_name,u.email) full_name FROM users u LEFT JOIN user_profiles p ON p.user_id=u.id WHERE u.id=? AND u.role='STUDENT'",userId).stream().findFirst().orElseThrow(NoSuchElementException::new);
        var totals=tracking.totals(userId,days);
        var summary=new ArrayList<List<Object>>();
        if(userId==null) {
            var d=db.queryForMap("""
                SELECT (SELECT COUNT(*) FROM users WHERE role='STUDENT') students,
                       (SELECT COUNT(*) FROM users WHERE role='STUDENT' AND status='ACTIVE') active_students,
                       (SELECT COUNT(*) FROM users WHERE role='STUDENT' AND status='LOCKED') locked_students,
                       (SELECT COUNT(*) FROM vocabulary_topics WHERE is_published=1) vocabulary,
                       (SELECT COUNT(*) FROM grammar_lessons WHERE is_published=1) grammar,
                       (SELECT COUNT(*) FROM practice_sets WHERE skill='LISTENING' AND is_published=1) listening,
                       (SELECT COUNT(*) FROM practice_sets WHERE skill='READING' AND is_published=1) reading,
                       (SELECT COUNT(*) FROM exam_papers WHERE is_published=1) exams
                """);
            summary.add(row("Tổng học viên",d.get("students"))); summary.add(row("Học viên hoạt động",d.get("active_students"))); summary.add(row("Học viên bị khóa",d.get("locked_students")));
            summary.add(row("Chủ đề từ vựng đã công bố",d.get("vocabulary"))); summary.add(row("Bài ngữ pháp đã công bố",d.get("grammar"))); summary.add(row("Bộ luyện Listening đã công bố",d.get("listening"))); summary.add(row("Bộ luyện Reading đã công bố",d.get("reading"))); summary.add(row("Đề thi đã công bố",d.get("exams")));
        }
        summary.add(row("Lượt đã nộp",totals.get("attempts"))); summary.add(row("Học viên có lượt nộp",totals.get("active_students"))); summary.add(row("Tỷ lệ đúng luyện tập (%)",totals.get("accuracy"))); summary.add(row("Điểm thi thử trung bình",totals.get("exam_average")));
        var skills=new ArrayList<List<Object>>();
        for(var s:tracking.skills(userId,days)) skills.add(row(skill(s.get("skill")),s.get("attempts"),"EXAM".equals(s.get("skill"))?null:s.get("correct"),"EXAM".equals(s.get("skill"))?null:s.get("total"),s.get("accuracy"),s.get("exam_average")));
        var daily=new ArrayList<List<Object>>(); var dayMap=new HashMap<String,Object>();
        for(var d:tracking.daily(userId)) dayMap.put(String.valueOf(d.get("day")),d.get("attempts"));
        LocalDate today=LocalDate.now(); for(int i=6;i>=0;i--){String day=today.minusDays(i).toString();daily.add(row(day,dayMap.getOrDefault(day,0)));}
        var students=new ArrayList<List<Object>>();
        if(selected!=null) students.add(student(selected,totals)); else {
            for(int p=0;p<=100000;p++) {var batch=tracking.byStudent(days,q,p); for(var s:batch) students.add(student(s,s)); if(batch.size()<25)break; if(p==100000)throw new IllegalStateException("Báo cáo quá lớn.");}
        }
        String period=days==0?"Toàn bộ thời gian":today.minusDays(days-1L).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))+" – "+today.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String scope=selected!=null?"Học viên: "+selected.get("full_name")+" ("+selected.get("email")+")":q.isBlank()?"Toàn bộ học viên":"Tìm kiếm bảng học viên: "+q+"; tổng quan và kỹ năng vẫn tính toàn hệ thống";
        return new Report(selected==null?"BÁO CÁO THỐNG KÊ TOEIC":"BÁO CÁO KẾT QUẢ HỌC VIÊN",period,LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")),scope,summary,skills,daily,students);
    }
}
