ALTER TABLE users ADD COLUMN verification_code_tries INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN password_code_tries INT NOT NULL DEFAULT 0;
