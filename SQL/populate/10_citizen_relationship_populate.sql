WITH ranked AS (
    SELECT id, row_number() OVER (ORDER BY random()) AS rn
    FROM citizen WHERE status = 'alive'
)
INSERT INTO citizen_relationship (citizen_id_1, citizen_id_2, relationship_type, start_date)
SELECT a.id, b.id,
       CASE WHEN a.rn <= 300 THEN 'marriage' ELSE 'parent_child' END,
       date '2005-01-01' + (random() * 6000)::int
FROM ranked a
         JOIN ranked b ON b.rn = a.rn + 1
WHERE a.rn % 2 = 1 AND a.rn <= 600;