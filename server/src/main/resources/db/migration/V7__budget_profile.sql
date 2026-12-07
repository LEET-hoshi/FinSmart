CREATE TABLE budget_profiles (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    income_type TEXT CHECK (income_type IN ('regular','variable')),
    age_group TEXT CHECK (age_group IN ('under18','adult')),
    income NUMERIC(14,2) CHECK (income >= 0),
    expenses NUMERIC(14,2) CHECK (expenses >= 0),
    reserve NUMERIC(14,2) CHECK (reserve >= 0)
);
