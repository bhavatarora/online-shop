-- What the simulated payment provider remembers. Only in databases that run with the simulator.

CREATE TABLE IF NOT EXISTS payments.simulator_payment (
  ref          varchar(100) PRIMARY KEY,
  amount_paise bigint NOT NULL,
  return_url   text NOT NULL,
  status       varchar(10) NOT NULL CHECK (status IN ('OPEN', 'PAID', 'FAILED'))
);

CREATE TABLE IF NOT EXISTS payments.simulator_refund (
  ref          varchar(100) PRIMARY KEY,
  amount_paise bigint NOT NULL,
  status       varchar(10) NOT NULL CHECK (status IN ('PROCESSING', 'SENT'))
);
