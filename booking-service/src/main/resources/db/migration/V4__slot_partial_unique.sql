ALTER TABLE appointment DROP CONSTRAINT appointment_slot_unique;
 
CREATE UNIQUE INDEX appointment_slot_active_unique
    ON appointment (service_id, date, time)
    WHERE status NOT IN ('CANCELLED', 'EXPIRED');
