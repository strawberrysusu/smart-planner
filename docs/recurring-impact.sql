-- MySQL 8 / SELECT 전용. 개인 달력 기준, 전체 합계 한 행만 출력한다.
-- series_key는 최초 일정 ID다. 이동 이후에도 현재 시작일의 날짜 라벨을 사용한다.
-- 최초 라벨 스냅샷과 사용자 의도는 없어 피해 확정 수는 NULL(산출 불가)이다.
-- 생성 이후의 정상 변경도 후보가 될 수 있다. 삭제된 원본을 첫 생존 회차로 대체하지 않는다.
WITH active_slots AS (
    SELECT r.series_key, s.id, s.user_id, s.schedule_date,
           NULLIF(s.event_color, '') AS own_color,
           CASE WHEN d.label_id = -1 OR l.id IS NOT NULL THEN d.label_id END AS label_key,
           CAST(COALESCE(TRIM(d.custom_name), '') AS BINARY) AS custom_tag,
           CASE WHEN d.label_id = -1 OR l.id IS NOT NULL
                THEN COALESCE(NULLIF(TRIM(d.custom_color), ''), l.color, 'gray')
                ELSE 'gray' END AS day_color
    FROM repeat_slots r
    JOIN schedules s ON s.id = r.schedule_id AND s.deleted_at IS NULL
    LEFT JOIN day_labels d ON d.user_id = s.user_id AND d.label_date = s.schedule_date
    LEFT JOIN labels l ON l.user_id = s.user_id AND l.id = d.label_id
), compared AS (
    SELECT c.series_key, c.user_id, c.schedule_date, c.own_color,
           CASE WHEN o.id IS NULL THEN 'unknown_origin'
                WHEN o.label_key IS NULL THEN 'unlabeled_origin'
                WHEN c.label_key IS NULL THEN 'missing'
                WHEN c.label_key <> o.label_key OR c.custom_tag <> o.custom_tag
                     OR c.day_color <> o.day_color THEN 'different'
                ELSE 'same' END AS label_state,
           COALESCE(c.own_color, c.day_color) <> COALESCE(o.own_color, o.day_color) AS color_diff
    FROM active_slots c
    LEFT JOIN active_slots o ON o.id = c.series_key AND o.series_key = c.series_key
                            AND o.user_id = c.user_id
    WHERE c.id <> c.series_key
)
SELECT NULL AS confirmed_harm_count,
       (SELECT COUNT(*) FROM active_slots) AS active_slots_including_origins,
       (SELECT COUNT(DISTINCT series_key) FROM active_slots) AS active_series,
       COUNT(*) AS active_copies,
       -- 아래 5개는 상호 배타적이며 합이 active_copies다.
       COUNT(CASE WHEN label_state = 'unknown_origin' THEN 1 END) AS unavailable_origin_copies,
       COUNT(CASE WHEN label_state = 'unlabeled_origin' THEN 1 END) AS unlabeled_origin_copies,
       COUNT(CASE WHEN label_state = 'same' THEN 1 END) AS matching_labeled_copies,
       COUNT(CASE WHEN label_state = 'missing' THEN 1 END) AS missing_label_candidates,
       COUNT(CASE WHEN label_state = 'different' THEN 1 END) AS different_label_candidates,
       -- 후보 합계와 중복을 제거한 규모. 서로 더하지 않는다.
       COUNT(CASE WHEN label_state IN ('missing','different') THEN 1 END) AS candidate_copies,
       COUNT(DISTINCT CASE WHEN label_state IN ('missing','different') THEN series_key END) AS candidate_series,
       COUNT(DISTINCT CASE WHEN label_state IN ('missing','different') THEN user_id END) AS candidate_users,
       -- 개별 지정색이 있으면 카드 색은 날짜 라벨보다 우선한다. 색 차이만으로 피해를 확정할 수 없다.
       COUNT(CASE WHEN label_state IN ('missing','different') AND color_diff THEN 1 END) AS candidates_with_color_difference,
       COUNT(CASE WHEN label_state = 'missing' AND own_color IS NULL THEN 1 END) AS missing_without_own_color
FROM compared;
