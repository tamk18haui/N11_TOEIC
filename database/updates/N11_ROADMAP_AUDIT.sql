-- READ ONLY: select the database the actual application uses before running.
SELECT DATABASE() AS current_database;
SELECT p.id,p.user_id,p.title,p.status,p.target_score,p.start_date,p.target_date,
 COUNT(i.id) AS items,COALESCE(SUM(i.is_completed=1),0) AS stored_completed
FROM study_plans p LEFT JOIN study_plan_items i ON i.plan_id=p.id
GROUP BY p.id,p.user_id,p.title,p.status,p.target_score,p.start_date,p.target_date
ORDER BY p.id DESC;
SELECT u.id,u.email,COUNT(p.id) AS active_plans FROM users u JOIN study_plans p ON p.user_id=u.id AND p.status='ACTIVE' GROUP BY u.id,u.email HAVING COUNT(p.id)>1;
SELECT i.id,i.plan_id,i.item_type,i.due_date,p.start_date,p.target_date FROM study_plan_items i JOIN study_plans p ON p.id=i.plan_id WHERE i.due_date NOT BETWEEN p.start_date AND p.target_date;
SELECT s.id,s.title,s.skill,s.part_no,s.instructions,COUNT(q.id) AS questions
FROM practice_sets s LEFT JOIN practice_questions q ON q.practice_set_id=s.id WHERE s.is_published=1
GROUP BY s.id,s.title,s.skill,s.part_no,s.instructions HAVING COUNT(q.id)=0;
WITH RECURSIVE lv AS (SELECT 1 AS n UNION ALL SELECT n+1 FROM lv WHERE n<5)
SELECT s.part_no,lv.n AS level_no,COUNT(*) AS published_sets
FROM practice_sets s JOIN lv ON s.instructions LIKE CONCAT('[READING_PART',s.part_no,'_LEVEL:',lv.n,']%')
WHERE s.is_published=1 AND s.skill='READING' AND s.part_no BETWEEN 5 AND 7
GROUP BY s.part_no,lv.n HAVING COUNT(*)>1;
