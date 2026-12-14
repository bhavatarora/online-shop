-- LLD section 4: orders. "(order, account)" is a foreign key on (order_id, account_id) to
-- customer_order (id, account_id), so a record cannot belong to a different customer from its order.

CREATE TABLE orders.customer_order (
  id                    uuid PRIMARY KEY,
  order_number          varchar(20) NOT NULL UNIQUE,
  account_id            uuid NOT NULL REFERENCES customer.account,
  source                orders.order_source NOT NULL,
  status                orders.order_status NOT NULL,
  payment_method        payments.payment_method NOT NULL,
  items_total_paise     bigint NOT NULL CHECK (items_total_paise >= 0),
  discount_paise        bigint NOT NULL DEFAULT 0 CHECK (discount_paise >= 0),
  delivery_charge_paise bigint NOT NULL CHECK (delivery_charge_paise >= 0),
  total_paise           bigint NOT NULL CHECK (total_paise >= 0),
  discount_reason       varchar(200),
  ship_name             varchar(100) NOT NULL,
  ship_phone            varchar(15) NOT NULL,
  ship_line1            varchar(150) NOT NULL,
  ship_line2            varchar(150),
  ship_landmark         varchar(100),
  ship_city             varchar(80) NOT NULL,
  ship_state            customer.indian_state NOT NULL,
  ship_pin_code         char(6) NOT NULL,
  returns_accepted      boolean NOT NULL,
  return_days           smallint NOT NULL,
  return_reasons        orders.return_reason[] NOT NULL,
  return_policy_text    text NOT NULL,
  reservation_id        uuid NOT NULL,
  payment_id            uuid,
  restocked             boolean NOT NULL DEFAULT false,
  expires_at            timestamptz,
  cancel_reason         orders.cancel_reason,
  delivered_on          date,
  not_delivered_at      timestamptz,
  campaign_source       varchar(100),
  checkout_key          uuid NOT NULL UNIQUE,
  created_by            uuid,
  created_at            timestamptz NOT NULL DEFAULT now(),
  updated_at            timestamptz NOT NULL DEFAULT now(),
  UNIQUE (id, account_id),
  CHECK (total_paise = items_total_paise - discount_paise + delivery_charge_paise)
);
CREATE UNIQUE INDEX customer_order_one_unpaid_idx ON orders.customer_order (account_id) WHERE status = 'AWAITING_PAYMENT';
CREATE INDEX customer_order_account_idx ON orders.customer_order (account_id, id DESC);
CREATE INDEX customer_order_status_idx ON orders.customer_order (status, id DESC);
CREATE INDEX customer_order_expiry_idx ON orders.customer_order (expires_at)
  WHERE status IN ('AWAITING_PAYMENT', 'AWAITING_CONFIRMATION');

CREATE TABLE orders.order_item (
  id               uuid PRIMARY KEY,
  order_id         uuid NOT NULL,
  account_id       uuid NOT NULL,
  variant_id       uuid NOT NULL REFERENCES catalogue.product_variant,
  product_name     varchar(150) NOT NULL,
  size             varchar(40),
  colour           varchar(40),
  sku              varchar(40),
  mrp_paise        bigint NOT NULL,
  unit_price_paise bigint NOT NULL,
  quantity         integer NOT NULL CHECK (quantity BETWEEN 1 AND 1000),
  created_at       timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (order_id, account_id) REFERENCES orders.customer_order (id, account_id),
  UNIQUE (order_id, variant_id),
  UNIQUE (id, order_id)
);

-- A note without a status change repeats the status.
CREATE TABLE orders.order_history (
  id         uuid PRIMARY KEY,
  order_id   uuid NOT NULL REFERENCES orders.customer_order,
  old_status orders.order_status,
  new_status orders.order_status NOT NULL,
  note       varchar(500),
  actor_type orders.actor_type NOT NULL,
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX order_history_order_idx ON orders.order_history (order_id, id);

CREATE TABLE orders.return_case (
  id               uuid PRIMARY KEY,
  order_id         uuid NOT NULL,
  account_id       uuid NOT NULL,
  status           orders.return_status NOT NULL,
  reason           orders.return_reason NOT NULL,
  description      varchar(500),
  reported_on      date NOT NULL,
  rejection_reason varchar(300),
  created_by       uuid NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (order_id, account_id) REFERENCES orders.customer_order (id, account_id),
  UNIQUE (id, order_id)
);
CREATE INDEX return_case_order_idx ON orders.return_case (order_id);

-- Both foreign keys include order_id, so the return and the item are always of the same order.
CREATE TABLE orders.return_item (
  return_id     uuid NOT NULL,
  order_item_id uuid NOT NULL,
  order_id      uuid NOT NULL,
  quantity      integer NOT NULL CHECK (quantity > 0),
  created_at    timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (return_id, order_item_id),
  FOREIGN KEY (return_id, order_id) REFERENCES orders.return_case (id, order_id),
  FOREIGN KEY (order_item_id, order_id) REFERENCES orders.order_item (id, order_id)
);

CREATE TABLE orders.return_history (
  id         uuid PRIMARY KEY,
  return_id  uuid NOT NULL REFERENCES orders.return_case,
  old_status orders.return_status,
  new_status orders.return_status NOT NULL,
  note       varchar(500),
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX return_history_return_idx ON orders.return_history (return_id, id);
