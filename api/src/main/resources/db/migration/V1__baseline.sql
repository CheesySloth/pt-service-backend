-- Baseline schema (PT-E01-S05, S48, S51). Postgres holds users, auth, payment status and scheduling only.
-- Conventions: UUID primary keys, timestamptz stored in UTC, money as amount_minor + currency,
-- snake_case names, every tenant-owned table has tenant_id UUID NOT NULL with a foreign key and
-- tenant-scoped unique constraints (ADR-0003). Documentation and ERD: docs/database.md.

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Keeps updated_at honest without every query having to remember it.
CREATE FUNCTION set_updated_at() RETURNS trigger AS $$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------- tenancy

CREATE TABLE tenant (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  slug              TEXT        NOT NULL,
  display_name      TEXT        NOT NULL,
  status            TEXT        NOT NULL DEFAULT 'ACTIVE',
  time_zone         TEXT        NOT NULL DEFAULT 'Europe/London',
  currency          CHAR(3)     NOT NULL DEFAULT 'GBP',
  stripe_account_id TEXT,                       -- null until Stripe Connect is used
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT tenant_slug_unique UNIQUE (slug),
  CONSTRAINT tenant_slug_format CHECK (slug ~ '^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$'),
  CONSTRAINT tenant_status_valid CHECK (status IN ('ACTIVE', 'SUSPENDED')),
  CONSTRAINT tenant_currency_gbp_only CHECK (currency = 'GBP')
);

-- ---------------------------------------------------------------- identity

-- One global login per person. Per-trainer data lives on tenant_membership.
CREATE TABLE account (
  id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  email                 TEXT        NOT NULL,
  password_hash         TEXT        NOT NULL,   -- salted slow hash only, never a password
  is_email_verified     BOOLEAN     NOT NULL DEFAULT FALSE,
  is_two_factor_enabled BOOLEAN     NOT NULL DEFAULT FALSE,
  two_factor_secret     TEXT,                   -- encrypted at field level (PT-E01-S16)
  failed_login_count    INTEGER     NOT NULL DEFAULT 0,
  locked_until          TIMESTAMPTZ,
  created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT account_failed_login_count_valid CHECK (failed_login_count >= 0)
);
CREATE UNIQUE INDEX account_email_unique ON account (lower(email));

CREATE TABLE tenant_membership (
  id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id     UUID        NOT NULL REFERENCES tenant (id),
  account_id    UUID        NOT NULL REFERENCES account (id),
  role          TEXT        NOT NULL,
  status        TEXT        NOT NULL DEFAULT 'ACTIVE',
  name          TEXT        NOT NULL,
  phone         TEXT,
  gender        TEXT,
  birthday      DATE,
  weight_kg     NUMERIC(5, 2),                 -- canonical metric units
  height_m      NUMERIC(4, 2),
  weight_unit   TEXT        NOT NULL DEFAULT 'KG',   -- display preference only
  height_unit   TEXT        NOT NULL DEFAULT 'CM',
  location      TEXT,
  gym_address   TEXT,
  photo_key     TEXT,                          -- S3 object key
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT tenant_membership_unique UNIQUE (tenant_id, account_id),
  CONSTRAINT tenant_membership_id_tenant_unique UNIQUE (id, tenant_id),
  CONSTRAINT tenant_membership_role_valid CHECK (role IN ('CLIENT', 'TRAINER')),
  CONSTRAINT tenant_membership_status_valid CHECK (status IN ('ACTIVE', 'DISABLED')),
  CONSTRAINT tenant_membership_gender_valid CHECK
    (gender IS NULL OR gender IN ('MALE', 'FEMALE', 'NON_BINARY', 'OTHER', 'PREFER_NOT_TO_SAY')),
  CONSTRAINT tenant_membership_weight_unit_valid CHECK (weight_unit IN ('KG', 'LB', 'ST')),
  CONSTRAINT tenant_membership_height_unit_valid CHECK (height_unit IN ('CM', 'FT_IN')),
  CONSTRAINT tenant_membership_name_length CHECK (char_length(name) BETWEEN 1 AND 25)
);
CREATE INDEX tenant_membership_account_idx ON tenant_membership (account_id);

-- ---------------------------------------------------------------- billing (payment status only)

CREATE TABLE plan (
  id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id          UUID        NOT NULL REFERENCES tenant (id),
  name               TEXT        NOT NULL,
  description        TEXT        NOT NULL DEFAULT '',
  price_amount_minor BIGINT      NOT NULL,
  price_currency     CHAR(3)     NOT NULL DEFAULT 'GBP',
  sessions_per_month INTEGER     NOT NULL,
  other_services     TEXT,
  status             TEXT        NOT NULL DEFAULT 'ACTIVE',
  stripe_price_id    TEXT,
  created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT plan_id_tenant_unique UNIQUE (id, tenant_id),
  CONSTRAINT plan_name_unique UNIQUE (tenant_id, name),
  CONSTRAINT plan_price_valid CHECK (price_amount_minor >= 0),
  CONSTRAINT plan_sessions_valid CHECK (sessions_per_month >= 0),
  CONSTRAINT plan_status_valid CHECK (status IN ('ACTIVE', 'ARCHIVED'))
);

CREATE TABLE tenant_pricing (
  tenant_id                       UUID PRIMARY KEY REFERENCES tenant (id),
  pay_per_session_amount_minor    BIGINT      NOT NULL,
  pay_per_session_currency        CHAR(3)     NOT NULL DEFAULT 'GBP',
  updated_at                      TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT tenant_pricing_valid CHECK (pay_per_session_amount_minor >= 0)
);

CREATE TABLE subscription (
  id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id              UUID        NOT NULL REFERENCES tenant (id),
  membership_id          UUID        NOT NULL,
  plan_id                UUID        NOT NULL,
  status                 TEXT        NOT NULL,
  stripe_customer_id     TEXT,
  stripe_subscription_id TEXT,
  current_period_start   TIMESTAMPTZ NOT NULL,
  current_period_end     TIMESTAMPTZ NOT NULL,
  sessions_remaining     INTEGER     NOT NULL DEFAULT 0,
  card_brand             TEXT,
  card_last4             CHAR(4),
  created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT subscription_id_tenant_unique UNIQUE (id, tenant_id),
  CONSTRAINT subscription_membership_fk FOREIGN KEY (membership_id, tenant_id)
    REFERENCES tenant_membership (id, tenant_id),
  CONSTRAINT subscription_plan_fk FOREIGN KEY (plan_id, tenant_id) REFERENCES plan (id, tenant_id),
  CONSTRAINT subscription_status_valid CHECK (status IN ('ACTIVE', 'PAST_DUE', 'CANCELLING', 'CANCELLED')),
  CONSTRAINT subscription_period_valid CHECK (current_period_end > current_period_start),
  CONSTRAINT subscription_sessions_valid CHECK (sessions_remaining >= 0),
  CONSTRAINT subscription_last4_valid CHECK (card_last4 IS NULL OR card_last4 ~ '^[0-9]{4}$')
);
CREATE UNIQUE INDEX subscription_stripe_unique ON subscription (stripe_subscription_id)
  WHERE stripe_subscription_id IS NOT NULL;
-- One live subscription per client per trainer.
CREATE UNIQUE INDEX subscription_one_live_per_membership ON subscription (tenant_id, membership_id)
  WHERE status IN ('ACTIVE', 'PAST_DUE', 'CANCELLING');

CREATE TABLE payment (
  id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id          UUID        NOT NULL REFERENCES tenant (id),
  membership_id      UUID        NOT NULL,
  subscription_id    UUID,
  stripe_payment_id  TEXT        NOT NULL,        -- invoice or payment intent id; makes webhooks idempotent
  amount_minor       BIGINT      NOT NULL,
  currency           CHAR(3)     NOT NULL DEFAULT 'GBP',
  status             TEXT        NOT NULL,
  paid_at            TIMESTAMPTZ,
  created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT payment_membership_fk FOREIGN KEY (membership_id, tenant_id)
    REFERENCES tenant_membership (id, tenant_id),
  CONSTRAINT payment_subscription_fk FOREIGN KEY (subscription_id, tenant_id)
    REFERENCES subscription (id, tenant_id),
  CONSTRAINT payment_stripe_unique UNIQUE (tenant_id, stripe_payment_id),
  CONSTRAINT payment_amount_valid CHECK (amount_minor >= 0),
  CONSTRAINT payment_status_valid CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED'))
);

-- ---------------------------------------------------------------- scheduling

CREATE TABLE availability_rule (
  id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id      UUID        NOT NULL REFERENCES tenant (id),
  kind           TEXT        NOT NULL,
  days_of_week   TEXT[]      NOT NULL,
  start_time     TIME        NOT NULL,                 -- wall-clock in the tenant's time zone
  end_time       TIME        NOT NULL,
  is_end_of_day  BOOLEAN     NOT NULL DEFAULT FALSE,   -- true when the rule ends at 24:00
  week_starting  DATE,
  valid_from     DATE,
  valid_to       DATE,
  created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT availability_rule_kind_valid CHECK (kind IN ('WEEK_ONLY', 'RECURRING', 'DATE_RANGE')),
  CONSTRAINT availability_rule_days_valid CHECK (
    cardinality(days_of_week) >= 1 AND
    days_of_week <@ ARRAY['MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY']),
  CONSTRAINT availability_rule_time_valid CHECK (is_end_of_day OR end_time > start_time),
  CONSTRAINT availability_rule_kind_fields CHECK (
    (kind = 'WEEK_ONLY' AND week_starting IS NOT NULL) OR
    (kind = 'DATE_RANGE' AND valid_from IS NOT NULL AND valid_to IS NOT NULL AND valid_to >= valid_from) OR
    (kind = 'RECURRING'))
);

CREATE TABLE training_session (
  id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id         UUID        NOT NULL REFERENCES tenant (id),
  client_id         UUID        NOT NULL,              -- tenant_membership.id of the client
  starts_at         TIMESTAMPTZ NOT NULL,
  ends_at           TIMESTAMPTZ NOT NULL,
  status            TEXT        NOT NULL,
  paid_with         TEXT,
  video_url         TEXT,
  thumbnail_key     TEXT,
  google_event_id   TEXT,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT training_session_id_tenant_unique UNIQUE (id, tenant_id),
  CONSTRAINT training_session_client_fk FOREIGN KEY (client_id, tenant_id)
    REFERENCES tenant_membership (id, tenant_id),
  CONSTRAINT training_session_time_valid CHECK (ends_at > starts_at),
  CONSTRAINT training_session_status_valid CHECK
    (status IN ('CONFIRMED', 'PENDING', 'REJECTED', 'CANCELLED', 'COMPLETED')),
  CONSTRAINT training_session_paid_with_valid CHECK
    (paid_with IS NULL OR paid_with IN ('ALLOWANCE', 'PAY_PER_SESSION', 'CREDIT')),
  -- Two active sessions can never overlap in the same trainer's calendar (PT-E01-S05 criterion 4).
  CONSTRAINT training_session_no_double_booking EXCLUDE USING gist (
    tenant_id WITH =,
    tstzrange(starts_at, ends_at) WITH &&
  ) WHERE (status IN ('CONFIRMED', 'PENDING'))
);
CREATE INDEX training_session_client_idx ON training_session (tenant_id, client_id, starts_at);
CREATE INDEX training_session_time_idx ON training_session (tenant_id, starts_at);

CREATE TABLE credit_ledger_entry (
  id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id      UUID        NOT NULL REFERENCES tenant (id),
  membership_id  UUID        NOT NULL,
  type           TEXT        NOT NULL,
  amount_minor   BIGINT      NOT NULL,
  currency       CHAR(3)     NOT NULL DEFAULT 'GBP',
  session_id     UUID,
  expires_at     TIMESTAMPTZ,
  created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT credit_ledger_membership_fk FOREIGN KEY (membership_id, tenant_id)
    REFERENCES tenant_membership (id, tenant_id),
  CONSTRAINT credit_ledger_session_fk FOREIGN KEY (session_id, tenant_id)
    REFERENCES training_session (id, tenant_id),
  CONSTRAINT credit_ledger_type_valid CHECK (type IN ('EARNED', 'SPENT', 'EXPIRED', 'REVERSED')),
  -- The ledger is append-only: balance = sum of signed amounts. Spent and expired are negative.
  CONSTRAINT credit_ledger_sign_valid CHECK (
    (type IN ('EARNED', 'REVERSED') AND amount_minor > 0) OR
    (type IN ('SPENT', 'EXPIRED') AND amount_minor < 0))
);
CREATE INDEX credit_ledger_membership_idx ON credit_ledger_entry (tenant_id, membership_id, created_at);

-- ---------------------------------------------------------------- consent and integrations

CREATE TABLE consent_record (
  id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id       UUID        NOT NULL REFERENCES tenant (id),
  account_id      UUID        NOT NULL REFERENCES account (id),
  purpose         TEXT        NOT NULL,
  is_granted      BOOLEAN     NOT NULL,
  notice_version  TEXT        NOT NULL,
  recorded_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT consent_record_purpose_valid CHECK
    (purpose IN ('TERMS', 'PRIVACY_NOTICE', 'HEALTH_DATA', 'MARKETING'))
);
-- Append-only history: the latest row per (account, purpose) is the current state.
CREATE INDEX consent_record_lookup_idx ON consent_record (tenant_id, account_id, purpose, recorded_at DESC);

CREATE TABLE google_connection (
  id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  tenant_id             UUID        NOT NULL REFERENCES tenant (id),
  membership_id         UUID        NOT NULL,
  google_account_email  TEXT        NOT NULL,
  refresh_token         TEXT        NOT NULL,          -- encrypted at field level (PT-E01-S16)
  calendar_id           TEXT        NOT NULL DEFAULT 'primary',
  status                TEXT        NOT NULL DEFAULT 'CONNECTED',
  created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT google_connection_membership_fk FOREIGN KEY (membership_id, tenant_id)
    REFERENCES tenant_membership (id, tenant_id),
  CONSTRAINT google_connection_unique UNIQUE (tenant_id, membership_id),
  CONSTRAINT google_connection_status_valid CHECK (status IN ('CONNECTED', 'REVOKED', 'ERROR'))
);

-- ---------------------------------------------------------------- updated_at triggers

CREATE TRIGGER tenant_updated BEFORE UPDATE ON tenant FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER account_updated BEFORE UPDATE ON account FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER tenant_membership_updated BEFORE UPDATE ON tenant_membership FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER plan_updated BEFORE UPDATE ON plan FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER tenant_pricing_updated BEFORE UPDATE ON tenant_pricing FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER subscription_updated BEFORE UPDATE ON subscription FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER payment_updated BEFORE UPDATE ON payment FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER availability_rule_updated BEFORE UPDATE ON availability_rule FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER training_session_updated BEFORE UPDATE ON training_session FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER google_connection_updated BEFORE UPDATE ON google_connection FOR EACH ROW EXECUTE FUNCTION set_updated_at();
