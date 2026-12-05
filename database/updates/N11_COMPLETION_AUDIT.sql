-- READ ONLY. Run on the database currently used by the application.
SELECT DATABASE() AS active_database;
SELECT p.id,p.title,p.exam_type,p.is_published,
       (SELECT COUNT(*) FROM exam_paper_questions x WHERE x.exam_paper_id=p.id) AS questions,
       SUM(CASE WHEN s.skill='LISTENING' THEN 1 ELSE 0 END) AS listening_scales,
       SUM(CASE WHEN s.skill='READING' THEN 1 ELSE 0 END) AS reading_scales
FROM exam_papers p LEFT JOIN exam_score_scales s ON p.id=s.exam_paper_id
GROUP BY p.id,p.title,p.exam_type,p.is_published ORDER BY p.id;
SELECT p.id,p.title,COUNT(*) AS attempts_missing_scale
FROM exam_attempts a JOIN exam_papers p ON p.id=a.exam_paper_id
WHERE p.exam_type='LR_FULL' AND a.status IN ('SUBMITTED','EXPIRED') AND a.total_scaled IS NULL
GROUP BY p.id,p.title;
SELECT skill,part_no,COUNT(*) AS sets,SUM(is_published=1) AS published_sets
FROM practice_sets GROUP BY skill,part_no ORDER BY skill,part_no;
SELECT q.id,q.practice_set_id,s.skill,s.part_no,COUNT(o.id) AS options_count,
       SUM(CASE WHEN o.is_correct=1 THEN 1 ELSE 0 END) AS correct_options
FROM practice_questions q JOIN practice_sets s ON s.id=q.practice_set_id
LEFT JOIN practice_options o ON o.question_id=q.id
WHERE s.is_published=1 GROUP BY q.id,q.practice_set_id,s.skill,s.part_no
HAVING options_count<>CASE WHEN s.skill='LISTENING' AND s.part_no=2 THEN 3 ELSE 4 END OR correct_options<>1;
SELECT q.id,q.practice_set_id,s.part_no,q.audio_media_id,p.audio_media_id AS passage_audio_id,
       q.image_media_id,p.image_media_id AS passage_image_id
FROM practice_questions q JOIN practice_sets s ON s.id=q.practice_set_id
LEFT JOIN practice_passages p ON p.id=q.passage_id
LEFT JOIN media_assets qa ON qa.id=q.audio_media_id AND qa.media_type='AUDIO'
LEFT JOIN media_assets pa ON pa.id=p.audio_media_id AND pa.media_type='AUDIO'
LEFT JOIN media_assets qi ON qi.id=q.image_media_id AND qi.media_type='IMAGE'
LEFT JOIN media_assets pi ON pi.id=p.image_media_id AND pi.media_type='IMAGE'
WHERE s.skill='LISTENING' AND s.is_published=1 AND
 ((COALESCE(NULLIF(qa.file_url,''),NULLIF(pa.file_url,'')) IS NULL) OR
  (s.part_no=1 AND COALESCE(NULLIF(qi.file_url,''),NULLIF(pi.file_url,'')) IS NULL));
SELECT u.id,u.email FROM users u LEFT JOIN user_profiles p ON u.id=p.user_id WHERE p.user_id IS NULL;

-- Published exercises with missing explanations.
SELECT s.skill,s.part_no,COUNT(*) AS missing_explanations
FROM practice_questions q JOIN practice_sets s ON s.id=q.practice_set_id
WHERE s.is_published=1 AND TRIM(COALESCE(q.explanation,''))=''
GROUP BY s.skill,s.part_no;
-- Listening levels tagged in instructions; confirm all five per part.
WITH RECURSIVE levels AS (SELECT 1 AS lv UNION ALL SELECT lv+1 FROM levels WHERE lv<5),
parts AS (SELECT 1 AS part_no UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4)
SELECT parts.part_no,levels.lv,COUNT(s.id) AS published_sets
FROM parts CROSS JOIN levels LEFT JOIN practice_sets s
ON s.skill='LISTENING' AND s.part_no=parts.part_no AND s.is_published=1
AND INSTR(COALESCE(s.instructions,''),CONCAT('[LISTENING_LEVEL:',levels.lv,']'))>0
GROUP BY parts.part_no,levels.lv ORDER BY parts.part_no,levels.lv;
-- Practice sources flagged by the offline import: review before publication.
SELECT id,skill,part_no,title,is_published FROM practice_sets
WHERE INSTR(COALESCE(instructions,''),'[N11_OFFLINE_REVIEW_REQUIRED]')>0;
