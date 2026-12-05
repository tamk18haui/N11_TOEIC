package com.toeic.nhom11.dao;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProfileDao {
    private final JdbcTemplate db;
    public ProfileDao(JdbcTemplate db){this.db=db;}
    public Map<String,Object> profile(String email){
        return db.queryForList("""
            SELECT u.id,u.email,u.role,COALESCE(p.full_name,'') full_name,
                   COALESCE(p.phone,'') phone,p.target_toeic_score
            FROM users u LEFT JOIN user_profiles p ON p.user_id=u.id
            WHERE u.email=? AND u.status='ACTIVE'
            """,email).stream().findFirst().orElseThrow(()->new IllegalArgumentException("Tài khoản không còn hoạt động."));
    }
    public Map<String,Object> lockedUser(String email){
        return db.queryForList("SELECT id,password_hash FROM users WHERE email=? AND status='ACTIVE' FOR UPDATE",email)
            .stream().findFirst().orElseThrow(()->new IllegalArgumentException("Tài khoản không còn hoạt động."));
    }
    public void updateProfile(long id,String name,String phone,Integer target){
        db.update("""
            INSERT INTO user_profiles(user_id,full_name,phone,target_toeic_score) VALUES(?,?,?,?)
            ON DUPLICATE KEY UPDATE full_name=VALUES(full_name),phone=VALUES(phone),target_toeic_score=VALUES(target_toeic_score)
            """,id,name,phone,target);
    }
    public void changePassword(long id,String hash){
        db.update("UPDATE users SET password_hash=? WHERE id=? AND status='ACTIVE'",hash,id);
        db.update("UPDATE password_reset_tokens SET used_at=CURRENT_TIMESTAMP WHERE user_id=? AND used_at IS NULL",id);
    }
    public java.util.List<Map<String,Object>> history(long id){
        return db.queryForList("""
            SELECT * FROM (
              SELECT 'Từ vựng' skill, t.title, a.submitted_at, a.correct_count correct_count,a.question_count total_count,
                     NULL scaled_score, '/vocabulary/history' link
              FROM vocabulary_quiz_attempts a JOIN vocabulary_topics t ON t.id=a.topic_id WHERE a.user_id=?
              UNION ALL SELECT 'Ngữ pháp',g.title,a.submitted_at,a.correct_count,a.total_questions,NULL,'/grammar/history'
              FROM grammar_attempts a JOIN grammar_lessons g ON g.id=a.lesson_id WHERE a.user_id=?
              UNION ALL SELECT s.skill,s.title,a.submitted_at,a.correct_count,a.total_questions,NULL,
                     CASE WHEN s.skill='LISTENING' THEN '/listening' ELSE '/reading' END
              FROM practice_attempts a JOIN practice_sets s ON s.id=a.practice_set_id WHERE a.user_id=? AND a.submitted_at IS NOT NULL
              UNION ALL SELECT 'Thi thử',p.title,a.submitted_at,COALESCE(a.listening_correct,0)+COALESCE(a.reading_correct,0),
                     (SELECT COUNT(*) FROM exam_paper_questions x WHERE x.exam_paper_id=p.id),a.total_scaled,CONCAT('/exams/attempts/',a.id,'/result')
              FROM exam_attempts a JOIN exam_papers p ON p.id=a.exam_paper_id WHERE a.user_id=? AND a.status IN ('SUBMITTED','EXPIRED') AND a.submitted_at IS NOT NULL
            ) activities ORDER BY submitted_at DESC LIMIT 100
            """,id,id,id,id);
    }
}
