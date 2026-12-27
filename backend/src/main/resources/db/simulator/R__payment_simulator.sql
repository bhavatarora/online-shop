-- What the simulated payment provider remembers. Only in databases that run with the simulator.
-- References are unique within the tenant that started the payment.

CREATE TABLE IF NOT EXISTS payments.simulator_payment (
  tenant_id    uuid NOT NULL DEFAULT tenant.current_tenant_id() REFERENCES tenant.tenant (id),
  ref          varchar(100) NOT NULL,
  amount_paise bigint NOT NULL,
  return_url   text NOT NULL,
  status       varchar(10) NOT NULL CHECK (status IN ('OPEN', 'PAID', 'FAILED')),
  PRIMARY KEY (tenant_id, ref)
);

CREATE TABLE IF NOT EXISTS payments.simulator_refund (
  tenant_id    uuid NOT NULL DEFAULT tenant.current_tenant_id() REFERENCES tenant.tenant (id),
  ref          varchar(100) NOT NULL,
  amount_paise bigint NOT NULL,
  status       varchar(10) NOT NULL CHECK (status IN ('PROCESSING', 'SENT')),
  PRIMARY KEY (tenant_id, ref)
);

ALTER TABLE payments.simulator_payment ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation ON payments.simulator_payment;
CREATE POLICY tenant_isolation ON payments.simulator_payment
  USING (tenant_id = tenant.current_tenant_id()) WITH CHECK (tenant_id = tenant.current_tenant_id());

ALTER TABLE payments.simulator_refund ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation ON payments.simulator_refund;
CREATE POLICY tenant_isolation ON payments.simulator_refund
  USING (tenant_id = tenant.current_tenant_id()) WITH CHECK (tenant_id = tenant.current_tenant_id());
