-- V6: 3 sprintas – atskirai (ne iš paketo) rezervuotų pamokų apmokėjimas
-- per mokėjimų sistemos imitaciją (US-M09, FR-23 – FR-26).
-- Mokėjimas dabar gali būti susietas arba su paketo pirkimu, arba su viena pamoka.

ALTER TABLE payments ALTER COLUMN package_purchase_id DROP NOT NULL;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS lesson_id BIGINT REFERENCES lessons (id);
ALTER TABLE lessons ADD COLUMN IF NOT EXISTS paid_at TIMESTAMP(6);

CREATE INDEX IF NOT EXISTS ix_payments_lesson ON payments (lesson_id);
