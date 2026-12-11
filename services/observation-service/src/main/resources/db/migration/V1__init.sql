-- observation-service : PostgreSQL 16 + TimescaleDB
CREATE EXTENSION IF NOT EXISTS timescaledb;

CREATE TABLE station (
  id          UUID PRIMARY KEY,
  code        VARCHAR(32)  NOT NULL UNIQUE,
  name        VARCHAR(100) NOT NULL,
  dataset     VARCHAR(20)  NOT NULL CHECK (dataset IN ('JENA_CLIMATE', 'UCI_AIR_QUALITY')),
  latitude    DOUBLE PRECISION,
  longitude   DOUBLE PRECISION,
  active      BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE sensor (
  id            UUID PRIMARY KEY,
  station_id    UUID NOT NULL REFERENCES station(id),
  code          VARCHAR(32)  NOT NULL UNIQUE,
  name          VARCHAR(100) NOT NULL,
  status        VARCHAR(16)  NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE', 'MAINTENANCE')),
  installed_at  TIMESTAMPTZ
);

CREATE TABLE variable (
  id            UUID PRIMARY KEY,
  code          VARCHAR(16)  NOT NULL UNIQUE,
  label         VARCHAR(100) NOT NULL,
  unit          VARCHAR(16)  NOT NULL,
  min_valid     DOUBLE PRECISION,
  max_valid     DOUBLE PRECISION,
  missing_code  DOUBLE PRECISION
);

-- position = index de la variable dans l'entrée (W, F) du modèle
CREATE TABLE sensor_variable (
  sensor_id    UUID NOT NULL REFERENCES sensor(id),
  variable_id  UUID NOT NULL REFERENCES variable(id),
  position     SMALLINT NOT NULL,
  PRIMARY KEY (sensor_id, variable_id),
  UNIQUE (sensor_id, position)
);

CREATE TABLE import_job (
  id             UUID PRIMARY KEY,
  file_name      VARCHAR(255) NOT NULL,
  status         VARCHAR(16)  NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED')),
  total_rows     INTEGER,
  accepted_rows  INTEGER,
  flagged_rows   INTEGER,
  created_by     VARCHAR(100) NOT NULL,
  started_at     TIMESTAMPTZ,
  finished_at    TIMESTAMPTZ
);

CREATE TABLE measurement (
  time           TIMESTAMPTZ NOT NULL,
  sensor_id      UUID NOT NULL REFERENCES sensor(id),
  variable_id    UUID NOT NULL REFERENCES variable(id),
  value          DOUBLE PRECISION,
  quality        VARCHAR(16) NOT NULL CHECK (quality IN ('VALID', 'OUT_OF_RANGE', 'MISSING')),
  source         VARCHAR(16) NOT NULL CHECK (source IN ('STREAM', 'CSV_IMPORT')),
  import_job_id  UUID REFERENCES import_job(id),
  ingested_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (time, sensor_id, variable_id)
);
SELECT create_hypertable('measurement', 'time');
CREATE INDEX ix_measurement_sensor_time ON measurement (sensor_id, time DESC);
