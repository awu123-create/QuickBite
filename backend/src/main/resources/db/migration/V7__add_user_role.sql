-- Normalize multi-valued user roles into user_role(user_id, role) and drop app_user.role.

CREATE TABLE user_role (
    user_id BIGINT NOT NULL,
    role VARCHAR(32) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE user_role
    ADD CONSTRAINT pk_user_role PRIMARY KEY (user_id, role),
    ADD CONSTRAINT ck_user_role_role
        CHECK (role IN ('CUSTOMER', 'MERCHANT', 'COURIER')),
    ADD CONSTRAINT fk_user_role_user
        FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE CASCADE;

INSERT INTO user_role (user_id, role)
SELECT user_id, role
  FROM app_user;

ALTER TABLE app_user
    DROP CHECK ck_app_user_role,
    DROP COLUMN role;
