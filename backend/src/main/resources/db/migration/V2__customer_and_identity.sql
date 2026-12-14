-- LLD section 4. Notation: columns without "?" are NOT NULL. Every table has created_at, and updated_at where
-- rows change. IDs are UUID version 7, made by the application.

-- customer -------------------------------------------------------------------------------------------------

CREATE TABLE customer.account (
  id            uuid PRIMARY KEY,
  name          varchar(100),
  contact_email varchar(254),
  phone         varchar(15),
  source        customer.account_source NOT NULL,
  created_by    uuid,
  deleted_at    timestamptz,
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX account_phone_idx ON customer.account (phone);
CREATE INDEX account_email_idx ON customer.account (lower(contact_email));

CREATE TABLE customer.address (
  id             uuid PRIMARY KEY,
  account_id     uuid NOT NULL REFERENCES customer.account,
  recipient_name varchar(100) NOT NULL,
  phone          varchar(15) NOT NULL,
  line1          varchar(150) NOT NULL,
  line2          varchar(150),
  landmark       varchar(100),
  city           varchar(80) NOT NULL,
  state          customer.indian_state NOT NULL,
  pin_code       char(6) NOT NULL,
  is_default     boolean NOT NULL,
  created_at     timestamptz NOT NULL DEFAULT now(),
  updated_at     timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX address_account_idx ON customer.address (account_id);
CREATE UNIQUE INDEX address_one_default_idx ON customer.address (account_id) WHERE is_default;

-- identity -------------------------------------------------------------------------------------------------

CREATE TABLE identity.app_user (
  id            uuid PRIMARY KEY,
  account_id    uuid NOT NULL REFERENCES customer.account,
  role          identity.user_role NOT NULL,
  status        identity.user_status NOT NULL,
  last_login_at timestamptz,
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX app_user_account_idx ON identity.app_user (account_id);

CREATE TABLE identity.login_method (
  id               uuid PRIMARY KEY,
  user_id          uuid NOT NULL REFERENCES identity.app_user,
  provider         identity.login_provider NOT NULL,
  provider_subject varchar(255) NOT NULL,
  email            varchar(254) NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider, provider_subject)
);

CREATE TABLE identity.user_history (
  id         uuid PRIMARY KEY,
  user_id    uuid NOT NULL REFERENCES identity.app_user,
  action     identity.user_action NOT NULL,
  reason     varchar(200),
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX user_history_user_idx ON identity.user_history (user_id, id);
