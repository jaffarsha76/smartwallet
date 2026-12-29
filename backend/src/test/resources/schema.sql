CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL DEFAULT '',
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE categories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(60) NOT NULL UNIQUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE incomes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    source VARCHAR(120) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    income_date DATE NOT NULL,
    description VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_test_incomes_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE expenses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    expense_date DATE NOT NULL,
    payment_method VARCHAR(60) NOT NULL,
    notes VARCHAR(2000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_test_expenses_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_test_expenses_category FOREIGN KEY (category_id) REFERENCES categories (id)
);

CREATE TABLE daily_limits (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    effective_date DATE NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_test_daily_limits_user_date UNIQUE (user_id, effective_date),
    CONSTRAINT fk_test_daily_limits_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE savings_goals (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(160) NOT NULL,
    target_amount DECIMAL(19, 2) NOT NULL,
    saved_amount DECIMAL(19, 2) NOT NULL DEFAULT 0.00,
    target_date DATE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_test_savings_goals_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE savings_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    savings_goal_id BIGINT NOT NULL,
    transaction_type VARCHAR(12) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    transaction_date DATE NOT NULL,
    note VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_test_savings_transactions_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_test_savings_transactions_goal FOREIGN KEY (savings_goal_id) REFERENCES savings_goals (id)
);

INSERT INTO categories (name) VALUES
    ('Food'),
    ('Transport'),
    ('Shopping'),
    ('Other'),
    ('Travel'),
    ('Rent'),
    ('Electricity'),
    ('Medical'),
    ('Education'),
    ('Entertainment'),
    ('Utilities'),
    ('Health'),
    ('Salary'),
    ('Savings'),
    ('Others');
