-- Bendras DI naudojimo biudžetas nepriklausomas nuo naudotojų limitų.
CREATE TABLE ai_daily_budget (
    day_bucket DATE NOT NULL,
    lane VARCHAR(20) NOT NULL CHECK (lane IN ('INTERACTIVE','INDEX')),
    calls BIGINT NOT NULL CHECK (calls >= 0),
    input_chars BIGINT NOT NULL CHECK (input_chars >= 0),
    PRIMARY KEY (day_bucket,lane)
);
