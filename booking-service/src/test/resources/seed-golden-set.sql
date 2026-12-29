-- Seed data for src/test/resources/golden-set.jsonl
-- 6 services, ids 11..16, open 09:00-18:00, no bookings on them.
-- Safe to run more than one time: ids already present are not changed.

INSERT INTO booking_service.service_category (id, name) VALUES
    (11, 'Hair'),
    (12, 'Beard'),
    (13, 'Massage')
ON CONFLICT (id) DO NOTHING;

INSERT INTO booking_service.service
    (id, user_id, name, duration, price, category_id, description, start_time, end_time, available, created_at)
VALUES
    (11, 1, 'Classic Haircut', 'MIN_30', 150, 11, 'Classic cut, wash and style.',      '09:00', '18:00', true, now()),
    (12, 1, 'Beard Trim',      'MIN_15',  80, 12, 'Beard trim and shape.',            '09:00', '18:00', true, now()),
    (13, 1, 'Full Massage',    'HOUR_1', 250, 13, 'Full body massage, one hour.',     '09:00', '18:00', true, now()),
    (14, 1, 'Quick Haircut',   'MIN_15',  90, 11, 'Fast haircut for busy days.',      '09:00', '18:00', true, now()),
    (15, 1, 'Hair Wash',       'MIN_15',  50, 11, 'Wash and dry only.',               '09:00', '18:00', true, now()),
    (16, 1, 'Kids Haircut',    'MIN_30', 100, 11, 'Haircut for children.',            '09:00', '18:00', true, now())
ON CONFLICT (id) DO NOTHING;

-- keep the identity sequences above the seeded ids
SELECT setval(pg_get_serial_sequence('booking_service.service', 'id'),
              (SELECT max(id) FROM booking_service.service));
SELECT setval(pg_get_serial_sequence('booking_service.service_category', 'id'),
              (SELECT max(id) FROM booking_service.service_category));
