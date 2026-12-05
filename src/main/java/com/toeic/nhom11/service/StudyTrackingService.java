package com.toeic.nhom11.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;

/** Lộ trình cá nhân và thống kê từ dữ liệu đã nộp; không tạo số liệu minh họa. */
@Service
public class StudyTrackingService {
    private final JdbcTemplate db;
    public StudyTrackingService(JdbcTemplate db) { this.db = db; }
    private static final String ACTIVITIES = """
        SELECT user_id, 'VOCAB' skill, correct_count correct, question_count total, submitted_at, NULL exam_score FROM vocabulary_quiz_attempts
        UNION ALL SELECT user_id, 'GRAMMAR', correct_count, total_questions, submitted_at, NULL FROM grammar_attempts
        UNION ALL SELECT a.user_id, s.skill, a.correct_count, a.total_questions, a.submitted_at, NULL FROM practice_attempts a JOIN practice_sets s ON s.id=a.practice_set_id WHERE a.submitted_at IS NOT NULL
        UNION ALL SELECT user_id, 'EXAM', NULL, NULL, submitted_at, total_scaled FROM exam_attempts WHERE status IN ('SUBMITTED','EXPIRED') AND submitted_at IS NOT NULL
        """;
    private static final String COUNTS = "COUNT(a.submitted_at) attempts, COUNT(DISTINCT a.user_id) active_students, COALESCE(SUM(a.correct),0) correct, COALESCE(SUM(a.total),0) total, ROUND(100.0*SUM(a.correct)/NULLIF(SUM(a.total),0),1) accuracy, ROUND(AVG(a.exam_score),1) exam_average";
    // N11 V2: derive completion from persisted attempts without writing on GET.
    private static final String ROADMAP_EVIDENCE = """
        (i.item_type='VOCAB_TOPIC' AND EXISTS(SELECT 1 FROM vocabulary_quiz_attempts a WHERE a.user_id=p.user_id AND a.topic_id=i.vocabulary_topic_id AND a.quiz_type='TOPIC' AND a.passed=1 AND a.submitted_at>=p.start_date)) OR
        (i.item_type='VOCAB_TOPIC' AND EXISTS(SELECT 1 FROM vocabulary_lessons l WHERE l.topic_id=i.vocabulary_topic_id AND l.is_published=1) AND NOT EXISTS(SELECT 1 FROM vocabulary_lessons l WHERE l.topic_id=i.vocabulary_topic_id AND l.is_published=1 AND NOT EXISTS(SELECT 1 FROM vocabulary_quiz_attempts a WHERE a.user_id=p.user_id AND a.lesson_id=l.id AND a.quiz_type='LESSON' AND a.passed=1 AND a.submitted_at>=p.start_date))) OR
        (i.item_type='GRAMMAR_LESSON' AND EXISTS(SELECT 1 FROM grammar_attempts a WHERE a.user_id=p.user_id AND a.lesson_id=i.grammar_lesson_id AND a.total_questions>0 AND a.submitted_at>=p.start_date)) OR
        (i.item_type='PRACTICE_SET' AND EXISTS(SELECT 1 FROM practice_attempts a WHERE a.user_id=p.user_id AND a.practice_set_id=i.practice_set_id AND a.total_questions>0 AND a.submitted_at>=p.start_date)) OR
        (i.item_type='EXAM' AND EXISTS(SELECT 1 FROM exam_attempts a WHERE a.user_id=p.user_id AND a.exam_paper_id=i.exam_paper_id AND a.status IN ('SUBMITTED','EXPIRED') AND a.submitted_at>=p.start_date))
        """;
    private static String completion(String sql) {return sql.replace("N11_ROADMAP_DONE", "(i.is_completed=1 OR ("+ROADMAP_EVIDENCE+"))");}
    // Exact routes: Reading serves one published set per Part/level, smallest ID.
    private Map<Long,String> practiceLinks() {
        Map<Long,String> links=new LinkedHashMap<>(); Set<String> seen=new HashSet<>();
        for (var r:db.queryForList("SELECT s.id,s.skill,s.part_no,s.instructions,(SELECT COUNT(*) FROM practice_questions q WHERE q.practice_set_id=s.id) AS question_count FROM practice_sets s WHERE s.is_published=1 ORDER BY s.id")) {
            long id=((Number)r.get("id")).longValue(); int part=((Number)r.get("part_no")).intValue();
            boolean nonempty=((Number)r.get("question_count")).longValue()>0;
            if ("LISTENING".equals(r.get("skill")) && part>=1 && part<=4 && nonempty) links.put(id,"/listening/practice/"+id);
            if ("READING".equals(r.get("skill"))) {
                int lv=RoadmapRules.readingLevel(part,(String)r.get("instructions"));
                if(lv>0 && seen.add(part+":"+lv) && nonempty) links.put(id,"/reading/part"+part+"/"+lv+"/ready");
            }
        }
        return links;
    }
    /** Học viên tự tạo kế hoạch; không sửa hoặc thay thế kế hoạch Admin đã giao. */
    @Transactional public long createPersonal(long user,int score,LocalDate start,LocalDate end) {
        validate("TOEIC "+score,score,start,end);
        if(start.isBefore(LocalDate.now()) || end.isAfter(start.plusYears(1))) throw new IllegalArgumentException("Chọn ngày bắt đầu từ hôm nay, thời hạn tối đa một năm.");
        if(db.queryForList("SELECT id FROM users WHERE id=? AND role='STUDENT' AND status='ACTIVE' FOR UPDATE",user).isEmpty()) throw new IllegalArgumentException("Học viên không hợp lệ.");
        if(db.queryForObject("SELECT COUNT(*) FROM study_plans WHERE user_id=? AND status='ACTIVE'",Long.class,user)>0) throw new IllegalArgumentException("Bạn đã có lộ trình đang hoạt động. Hãy hoàn thành hoặc liên hệ Admin trước khi tạo mới.");
        var key=new org.springframework.jdbc.support.GeneratedKeyHolder();
        db.update(c->{var s=c.prepareStatement("INSERT INTO study_plans(user_id,title,target_score,start_date,target_date,status) VALUES(?,?,?,?,?,'ACTIVE')",java.sql.Statement.RETURN_GENERATED_KEYS);s.setLong(1,user);s.setString(2,"TOEIC "+score+" - Lộ trình cá nhân");s.setInt(3,score);s.setObject(4,start);s.setObject(5,end);return s;},key);
        long id=Objects.requireNonNull(key.getKey()).longValue();
        generateTasks(id);
        return id;
    }
    /** Generate a balanced schedule from reachable, published learning material. */
    @Transactional public int generateTasks(long planId) {
        lockActive(planId); var p=plan(planId);
        LocalDate start=asDate(p.get("start_date")), end=asDate(p.get("target_date"));
        if(start==null||end==null||end.isBefore(start)) throw new IllegalArgumentException("Lộ trình cần ngày bắt đầu và kết thúc hợp lệ.");
        if(!items(planId).isEmpty()) throw new IllegalArgumentException("Chỉ sinh nhiệm vụ tự động cho lộ trình chưa có nhiệm vụ.");
        int weeks=RoadmapRules.weeks(start,end);
        List<Map<String,Object>> catalog=catalog();
        List<Map<String,Object>> vocab=new ArrayList<>(), grammar=new ArrayList<>(), listening=new ArrayList<>(), reading=new ArrayList<>(), exams=new ArrayList<>();
        for(var c:catalog) {
            String type=String.valueOf(c.get("type")), category=String.valueOf(c.get("category"));
            switch(type) {
                case "VOCAB_TOPIC" -> vocab.add(c);
                case "GRAMMAR_LESSON" -> grammar.add(c);
                case "PRACTICE_SET" -> {if(category.startsWith("LISTENING"))listening.add(c);else if(category.startsWith("READING"))reading.add(c);}
                case "EXAM" -> exams.add(c);
            }
        }
        // Cover different Parts before repeating a Part; no claim of calibrated difficulty.
        var byPart=Comparator.comparingInt((Map<String,Object> c)->partIndex(String.valueOf(c.get("category")))).thenComparingLong(c->((Number)c.get("id")).longValue());
        listening.sort(byPart);reading.sort(byPart);
        List<Map<String,Object>> l=spreadParts(listening), r=spreadParts(reading);
        List<Map<String,Object>> selected=new ArrayList<>();
        int rounds=Math.max(weeks,Math.max(Math.min(4,l.size()),Math.min(3,r.size())));
        for(int i=0;i<rounds;i++) {
            if(i<weeks && i<vocab.size()) selected.add(vocab.get(i));
            if(i<weeks && i<grammar.size()) selected.add(grammar.get(i));
            if(i<l.size()) selected.add(l.get(i));
            if(i<r.size()) selected.add(r.get(i));
        }
        for(int i=0;i<Math.min(Math.max(1,weeks/4),exams.size());i++) selected.add(exams.get(i));
        if(selected.isEmpty()) throw new IllegalArgumentException("Chưa có học liệu đã công bố và có thể học. Admin cần bổ sung học liệu trước.");
        for(int i=0;i<selected.size();i++) {
            var c=selected.get(i);add(planId,c.get("type")+":"+c.get("id"),(i+1)*10,RoadmapRules.due(start,end,i,selected.size()));
        }
        return selected.size();
    }
    private static int partIndex(String category) {char last=category.isEmpty()?'0':category.charAt(category.length()-1);return Character.isDigit(last)?last-'0':0;}
    private static List<Map<String,Object>> spreadParts(List<Map<String,Object>> rows) {
        Map<Integer,ArrayDeque<Map<String,Object>>> queues=new TreeMap<>();
        for(var c:rows) queues.computeIfAbsent(partIndex(String.valueOf(c.get("category"))),x->new ArrayDeque<>()).add(c);
        List<Map<String,Object>> out=new ArrayList<>();boolean found;
        do {found=false;for(var q:queues.values()) if(!q.isEmpty()){out.add(q.removeFirst());found=true;}} while(found);
        return out;
    }
    private static LocalDate asDate(Object value) {if(value instanceof LocalDate d)return d;if(value instanceof java.sql.Date d)return d.toLocalDate();return value==null?null:LocalDate.parse(value.toString());}
    @Transactional public int generatePersonal(long user,long planId) {
        lockActive(planId);var p=plan(planId);
        if(((Number)p.get("user_id")).longValue()!=user) throw new IllegalArgumentException("Lộ trình không thuộc tài khoản của bạn.");
        return generateTasks(planId);
    }
    @Transactional public void finishPersonal(long user,long planId) {
        lockActive(planId);var p=plan(planId);
        if(((Number)p.get("user_id")).longValue()!=user) throw new IllegalArgumentException("Lộ trình không thuộc tài khoản của bạn.");
        long total=((Number)p.get("item_count")).longValue(),done=((Number)p.get("done_count")).longValue();
        if(total==0||total!=done) throw new IllegalArgumentException("Cần hoàn thành tất cả nhiệm vụ trước.");
        db.update("UPDATE study_plan_items i JOIN study_plans p ON p.id=i.plan_id SET i.is_completed=1,i.completed_at=CURRENT_TIMESTAMP WHERE p.id=? AND p.user_id=? AND i.is_completed=0 AND ("+ROADMAP_EVIDENCE+")",planId,user);
        db.update("UPDATE study_plans SET status='COMPLETED' WHERE id=? AND user_id=? AND status='ACTIVE'",planId,user);
    }

    private static final String PLAN = """
        SELECT p.*, u.email, COALESCE(up.full_name,u.email) full_name,
        (SELECT COUNT(*) FROM study_plan_items i WHERE i.plan_id=p.id) item_count,
        (SELECT COUNT(*) FROM study_plan_items i WHERE i.plan_id=p.id AND N11_ROADMAP_DONE) done_count
        FROM study_plans p JOIN users u ON u.id=p.user_id LEFT JOIN user_profiles up ON up.user_id=u.id
        """;
    private static final String ITEMS = """
        SELECT i.*, COALESCE(v.title,g.title,s.title,e.title) title, s.skill, s.part_no, CASE WHEN N11_ROADMAP_DONE THEN TRUE ELSE FALSE END effective_completed, CASE WHEN N11_ROADMAP_EVIDENCE THEN TRUE ELSE FALSE END evidence_completed,
        CASE WHEN i.item_type='VOCAB_TOPIC' THEN v.is_published WHEN i.item_type='GRAMMAR_LESSON' THEN g.is_published WHEN i.item_type='PRACTICE_SET' THEN s.is_published ELSE e.is_published END published,
        CASE WHEN i.item_type='VOCAB_TOPIC' THEN CONCAT('/vocabulary/',v.id) WHEN i.item_type='GRAMMAR_LESSON' THEN CONCAT('/grammar/',g.id) WHEN s.skill='LISTENING' THEN CONCAT('/listening/practice/',s.id) WHEN s.skill='READING' THEN CONCAT('/reading/part',s.part_no) ELSE CONCAT('/exams/',e.id,'/ready') END link
        FROM study_plan_items i JOIN study_plans p ON p.id=i.plan_id LEFT JOIN vocabulary_topics v ON v.id=i.vocabulary_topic_id LEFT JOIN grammar_lessons g ON g.id=i.grammar_lesson_id LEFT JOIN practice_sets s ON s.id=i.practice_set_id LEFT JOIN exam_papers e ON e.id=i.exam_paper_id
        WHERE i.plan_id=? ORDER BY i.item_order,i.id
        """;
    public long studentId(String email) {
        return db.query("SELECT id FROM users WHERE email=? AND role='STUDENT' AND status='ACTIVE'", (rs,n)->rs.getLong(1), email).stream().findFirst().orElseThrow(()->new IllegalArgumentException("Không tìm thấy học viên đang hoạt động."));
    }
    public List<Map<String,Object>> students() { return db.queryForList("SELECT u.id,u.email,COALESCE(p.full_name,u.email) full_name FROM users u LEFT JOIN user_profiles p ON p.user_id=u.id WHERE u.role='STUDENT' AND u.status='ACTIVE' ORDER BY u.email"); }
    public List<Map<String,Object>> plans(Long userId) { return userId==null?db.queryForList(completion(PLAN)+" ORDER BY p.id DESC"):db.queryForList(completion(PLAN)+" WHERE p.user_id=? AND p.status<>'ARCHIVED' ORDER BY p.id DESC",userId); }
    public Map<String,Object> plan(long id) { return db.queryForList(completion(PLAN)+" WHERE p.id=?",id).stream().findFirst().orElseThrow(()->new IllegalArgumentException("Không tìm thấy lộ trình.")); }
    public List<Map<String,Object>> items(long id) {
        var rows=db.queryForList(completion(ITEMS).replace("N11_ROADMAP_EVIDENCE","("+ROADMAP_EVIDENCE+")"),id);
        var links=practiceLinks();
        for(var row:rows){
            row.put("is_completed",truth(row.get("effective_completed")));
            row.put("evidence_completed",truth(row.get("evidence_completed")));
            row.put("published",truth(row.get("published")));
            if("PRACTICE_SET".equals(row.get("item_type"))){
                Object sid=row.get("practice_set_id");String link=sid instanceof Number n?links.get(n.longValue()):null;
                if(link==null){row.put("published",false);row.put("unavailableReason","Bộ luyện không còn khả dụng hoặc chưa gán cấp độ Reading đúng. Liên hệ Admin.");}
                else row.put("link",link);
            }
        }
        return rows;
    }
    public List<Map<String,Object>> catalog() { var rows=db.queryForList("""
        SELECT 'VOCAB_TOPIC' type,id, title, 'Từ vựng' category FROM vocabulary_topics v WHERE is_published=1 AND EXISTS(SELECT 1 FROM vocabulary_lessons l WHERE l.topic_id=v.id AND l.is_published=1)
        UNION ALL SELECT 'GRAMMAR_LESSON',id,title,'Ngữ pháp' FROM grammar_lessons g WHERE is_published=1 AND EXISTS(SELECT 1 FROM grammar_questions q WHERE q.lesson_id=g.id)
        UNION ALL SELECT 'PRACTICE_SET',id,title,CONCAT(skill,' Part ',part_no) FROM practice_sets WHERE is_published=1
        UNION ALL SELECT 'EXAM',id,title,'Thi thử' FROM exam_papers e WHERE is_published=1 AND EXISTS(SELECT 1 FROM exam_paper_questions x WHERE x.exam_paper_id=e.id) ORDER BY category,title,id
        """);
        var links=practiceLinks();
        return rows.stream().filter(c->!"PRACTICE_SET".equals(c.get("type"))||links.containsKey(((Number)c.get("id")).longValue())).toList();
    }
    private void validate(String title,int score,LocalDate start,LocalDate end) {
        if(title==null||title.isBlank()||title.strip().length()>200||score<10||score>990||score%5!=0||start==null||end==null||end.isBefore(start)) throw new IllegalArgumentException("Kiểm tra tên, điểm mục tiêu (10–990, bội số 5) và thời gian.");
    }
    @Transactional public void create(long user,String title,int score,LocalDate start,LocalDate end) {
        validate(title,score,start,end);
        if(db.queryForObject("SELECT COUNT(*) FROM users WHERE id=? AND role='STUDENT' AND status='ACTIVE'",Integer.class,user)!=1) throw new IllegalArgumentException("Học viên không hợp lệ.");
        db.update("INSERT INTO study_plans(user_id,title,target_score,start_date,target_date,status) VALUES(?,?,?,?,?,'ACTIVE')",user,title.strip(),score,start,end);
    }
    @Transactional public void edit(long id,String title,int score,LocalDate start,LocalDate end,String status) {
        validate(title,score,start,end);
        if(!Set.of("ACTIVE","COMPLETED","ARCHIVED").contains(status)) throw new IllegalArgumentException("Trạng thái không hợp lệ.");
        if(db.update("UPDATE study_plans SET title=?,target_score=?,start_date=?,target_date=?,status=? WHERE id=?",title.strip(),score,start,end,status,id)==0) plan(id);
    }
    private void lockActive(long id) {
        if(db.queryForList("SELECT id FROM study_plans WHERE id=? AND status='ACTIVE' FOR UPDATE",id).isEmpty()) throw new IllegalArgumentException("Chỉ chỉnh nhiệm vụ của lộ trình đang hoạt động.");
    }
    @Transactional public void add(long plan,String choice,int order,LocalDate due) {
        lockActive(plan);
        if(choice==null||!choice.matches("(VOCAB_TOPIC|GRAMMAR_LESSON|PRACTICE_SET|EXAM):[1-9][0-9]{0,17}")||order<0||order>100000) throw new IllegalArgumentException("Nhiệm vụ hoặc thứ tự không hợp lệ.");
        String[] parts=choice.split(":"); long id=Long.parseLong(parts[1]);
        String[] fields=switch(parts[0]) {case "VOCAB_TOPIC" -> new String[]{"vocabulary_topics","vocabulary_topic_id"};case "GRAMMAR_LESSON" -> new String[]{"grammar_lessons","grammar_lesson_id"};case "PRACTICE_SET" -> new String[]{"practice_sets","practice_set_id"};default -> new String[]{"exam_papers","exam_paper_id"};};
        if(db.queryForObject("SELECT COUNT(*) FROM "+fields[0]+" WHERE id=? AND is_published=1",Integer.class,id)!=1) throw new IllegalArgumentException("Học liệu chưa công bố hoặc không tồn tại.");
        if("PRACTICE_SET".equals(parts[0])&&!practiceLinks().containsKey(id)) throw new IllegalArgumentException("Bộ luyện chưa có đường dẫn học hợp lệ.");
        if(due!=null&&db.queryForObject("SELECT COUNT(*) FROM study_plans WHERE id=? AND ? BETWEEN start_date AND target_date",Integer.class,plan,due)!=1) throw new IllegalArgumentException("Hạn nhiệm vụ phải nằm trong thời gian lộ trình.");
        if(db.queryForObject("SELECT COUNT(*) FROM study_plan_items WHERE plan_id=? AND "+fields[1]+"=?",Integer.class,plan,id)>0) throw new IllegalArgumentException("Nhiệm vụ đã tồn tại.");
        db.update("INSERT INTO study_plan_items(plan_id,item_type,"+fields[1]+",item_order,due_date) VALUES(?,?,?,?,?)",plan,parts[0],id,order,due);
    }
    @Transactional public void remove(long plan,long item) { lockActive(plan); if(items(plan).stream().anyMatch(i->((Number)i.get("id")).longValue()==item && truth(i.get("is_completed")))) throw new IllegalArgumentException("Không thể bỏ nhiệm vụ đã hoàn thành."); if(db.update("DELETE FROM study_plan_items WHERE id=? AND plan_id=? AND is_completed=0",item,plan)!=1) throw new IllegalArgumentException("Chỉ bỏ được nhiệm vụ chưa hoàn thành."); }
    @Transactional public void reorder(long plan,long item,int order) { lockActive(plan); if(order<0||order>100000) throw new IllegalArgumentException("Thứ tự không hợp lệ."); db.update("UPDATE study_plan_items SET item_order=? WHERE id=? AND plan_id=?",order,item,plan); }
    @Transactional public void mark(long user,long item,boolean done) {
        // Kiểm tra quyền sở hữu ở ngay câu SQL; không lấy userId từ trình duyệt.
        if(db.update("UPDATE study_plan_items i JOIN study_plans p ON p.id=i.plan_id SET i.completed_at=CASE WHEN ?=1 THEN COALESCE(i.completed_at,CURRENT_TIMESTAMP) ELSE NULL END,i.is_completed=? WHERE i.id=? AND p.user_id=? AND p.status='ACTIVE'",done,done,item,user)==0 && db.queryForObject("SELECT COUNT(*) FROM study_plan_items i JOIN study_plans p ON p.id=i.plan_id WHERE i.id=? AND p.user_id=? AND p.status='ACTIVE'",Integer.class,item,user)==0) throw new IllegalArgumentException("Không tìm thấy nhiệm vụ thuộc lộ trình đang hoạt động của bạn.");
    }
    @Transactional public int syncCompleted(long user) {
        return db.update("UPDATE study_plan_items i JOIN study_plans p ON p.id=i.plan_id SET i.is_completed=1,i.completed_at=CURRENT_TIMESTAMP WHERE p.user_id=? AND p.status='ACTIVE' AND i.is_completed=0 AND ("+ROADMAP_EVIDENCE+")",user);
    }
    private static boolean truth(Object value){return Boolean.TRUE.equals(value)||value instanceof Number n&&n.intValue()!=0;}
    public int suggestedScore(long user){Integer score=db.query("SELECT target_toeic_score FROM user_profiles WHERE user_id=?",(rs,i)->rs.getObject(1,Integer.class),user).stream().filter(Objects::nonNull).findFirst().orElse(600);return score>=10&&score<=990&&score%5==0?score:600;}
    private int period(int days) {return days==7||days==30?days:0;}
    private String activityFilter(int days) { return period(days)==0?"":" AND a.submitted_at >= ?"; }
    private Object[] params(Long user,int days) { List<Object> args=new ArrayList<>(); if(user!=null)args.add(user); if(period(days)>0)args.add(java.sql.Timestamp.valueOf(LocalDate.now().minusDays(days-1L).atStartOfDay())); return args.toArray(); }
    public Map<String,Object> totals(Long user,int days) { return db.queryForMap("SELECT "+COUNTS+" FROM ("+ACTIVITIES+") a JOIN users u ON u.id=a.user_id WHERE u.role='STUDENT'"+(user==null?"":" AND u.id=?")+activityFilter(days),params(user,days)); }
    public List<Map<String,Object>> skills(Long user,int days) { return db.queryForList("SELECT a.skill,"+COUNTS+" FROM ("+ACTIVITIES+") a JOIN users u ON u.id=a.user_id WHERE u.role='STUDENT'"+(user==null?"":" AND u.id=?")+activityFilter(days)+" GROUP BY a.skill ORDER BY a.skill",params(user,days)); }
    public List<Map<String,Object>> byStudent(int days,String query,int page) {
        List<Object> args=new ArrayList<>(); if(period(days)>0)args.add(java.sql.Timestamp.valueOf(LocalDate.now().minusDays(days-1L).atStartOfDay()));
        String q="%"+(query==null?"":query.strip())+"%"; args.add(q);args.add(q);args.add(Math.max(0,Math.min(page,100000))*25L);
        return db.queryForList("SELECT u.id,u.email,COALESCE(p.full_name,u.email) full_name,"+COUNTS+" FROM users u LEFT JOIN user_profiles p ON p.user_id=u.id LEFT JOIN ("+ACTIVITIES+") a ON a.user_id=u.id"+activityFilter(days)+" WHERE u.role='STUDENT' AND (u.email LIKE ? OR p.full_name LIKE ?) GROUP BY u.id,u.email,p.full_name ORDER BY attempts DESC,u.id LIMIT 25 OFFSET ?",args.toArray());
    }
    public long studentCount() {return db.queryForObject("SELECT COUNT(*) FROM users WHERE role='STUDENT'",Long.class);}
    public long studentCount(String query) {
        String q="%"+(query==null?"":query.strip())+"%";
        return db.queryForObject("SELECT COUNT(*) FROM users u LEFT JOIN user_profiles p ON p.user_id=u.id WHERE u.role='STUDENT' AND (u.email LIKE ? OR p.full_name LIKE ?)",Long.class,q,q);
    }
    public long mastered(long user) {return db.queryForObject("SELECT COUNT(*) FROM user_vocabulary_progress WHERE user_id=? AND learning_status='MASTERED'",Long.class,user);}
    public List<Map<String,Object>> daily(Long user) {return db.queryForList("SELECT DATE(a.submitted_at) day,COUNT(*) attempts FROM ("+ACTIVITIES+") a JOIN users u ON u.id=a.user_id WHERE u.role='STUDENT'"+(user==null?"":" AND u.id=?")+activityFilter(7)+" GROUP BY DATE(a.submitted_at) ORDER BY day",params(user,7));}
}
