-- prediction-service : PostgreSQL 16
CREATE TABLE prediction_schedule (
  id               UUID PRIMARY KEY,
  sensor_id        UUID NOT NULL,
  model_type       VARCHAR(16) NOT NULL CHECK (model_type IN ('GRU', 'TRANSFORMER', 'TRANSFORMER_MT')),
  cron_expression  VARCHAR(64) NOT NULL,
  active           BOOLEAN NOT NULL DEFAULT TRUE,
  created_by       VARCHAR(100) NOT NULL
);

CREATE TABLE prediction_request (
  id             UUID PRIMARY KEY,
  sensor_id      UUID NOT NULL,
  dataset        VARCHAR(20) NOT NULL,
  model_type     VARCHAR(16) NOT NULL CHECK (model_type IN ('GRU', 'TRANSFORMER', 'TRANSFORMER_MT')),
  trigger_type   VARCHAR(16) NOT NULL CHECK (trigger_type IN ('MANUAL', 'SCHEDULED')),
  schedule_id    UUID REFERENCES prediction_schedule(id),
  requested_by   VARCHAR(100) NOT NULL,
  requested_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
  status         VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
  error_message  TEXT
);

CREATE TABLE prediction (
  id             UUID PRIMARY KEY,
  request_id     UUID NOT NULL UNIQUE REFERENCES prediction_request(id),
  model_version  VARCHAR(32) NOT NULL,
  window_start   TIMESTAMPTZ NOT NULL,
  window_end     TIMESTAMPTZ NOT NULL,
  latency_ms     DOUBLE PRECISION NOT NULL,
  exceedance_probability DOUBLE PRECISION
                 CHECK (exceedance_probability IS NULL OR exceedance_probability BETWEEN 0 AND 1),
  created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE predicted_value (
  id             BIGSERIAL PRIMARY KEY,
  prediction_id  UUID NOT NULL REFERENCES prediction(id) ON DELETE CASCADE,
  horizon_hours  SMALLINT NOT NULL CHECK (horizon_hours IN (1, 6, 24)),
  target_time    TIMESTAMPTZ NOT NULL,
  variable_code  VARCHAR(16) NOT NULL,
  value          DOUBLE PRECISION NOT NULL,
  lower_bound    DOUBLE PRECISION,              -- intervalle conforme 90 % (variable cible)
  upper_bound    DOUBLE PRECISION
);
CREATE INDEX ix_pv_target ON predicted_value (target_time, variable_code);

CREATE TABLE forecast_evaluation (
  id                  BIGSERIAL PRIMARY KEY,
  predicted_value_id  BIGINT NOT NULL UNIQUE REFERENCES predicted_value(id) ON DELETE CASCADE,
  observed_value      DOUBLE PRECISION NOT NULL,
  absolute_error      DOUBLE PRECISION NOT NULL,
  evaluated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE processed_event (
  event_id      UUID PRIMARY KEY,
  processed_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
