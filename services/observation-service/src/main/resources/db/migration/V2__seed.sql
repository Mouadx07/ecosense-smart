-- Reference data for the two datasets. T and RH are shared by both sensors.
INSERT INTO station (id, code, name, dataset, latitude, longitude) VALUES
  ('10000000-0000-0000-0000-000000000001', 'JENA', 'Max Planck Institute, Jena', 'JENA_CLIMATE', 50.9271, 11.5892),
  ('10000000-0000-0000-0000-000000000002', 'AIRQ', 'Air Quality, Italian city', 'UCI_AIR_QUALITY', NULL, NULL);

INSERT INTO sensor (id, station_id, code, name, status) VALUES
  ('20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'JENA-01', 'Jena weather station', 'ACTIVE'),
  ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000002', 'AIRQ-01', 'Air quality multisensor', 'ACTIVE');

INSERT INTO variable (id, code, label, unit, min_valid, max_valid, missing_code) VALUES
  ('30000000-0000-0000-0000-000000000001', 'p',       'Pression atmosphérique',       'mbar',   850,   1100, NULL),
  ('30000000-0000-0000-0000-000000000002', 'T',       'Température',                  'degC',   -40,     60, -200),
  ('30000000-0000-0000-0000-000000000003', 'RH',      'Humidité relative',            '%',        0,    100, -200),
  ('30000000-0000-0000-0000-000000000004', 'wv',      'Vitesse du vent',              'm/s',      0,     40, -9999),
  ('30000000-0000-0000-0000-000000000005', 'sh',      'Humidité spécifique',          'g/kg',     0,     40, NULL),
  ('30000000-0000-0000-0000-000000000006', 'rho',     'Densité de l''air',            'g/m3',   900,   1500, NULL),
  ('30000000-0000-0000-0000-000000000007', 'CO',      'Monoxyde de carbone',          'mg/m3',    0,     20, -200),
  ('30000000-0000-0000-0000-000000000008', 'PT08.S1', 'Réponse capteur CO (PT08.S1)', 'raw',      0,   3000, -200),
  ('30000000-0000-0000-0000-000000000009', 'C6H6',    'Benzène',                      'ug/m3',    0,    100, -200),
  ('30000000-0000-0000-0000-000000000010', 'NOx',     'Oxydes d''azote',              'ppb',      0,   2000, -200),
  ('30000000-0000-0000-0000-000000000011', 'NO2',     'Dioxyde d''azote',             'ug/m3',    0,    500, -200),
  ('30000000-0000-0000-0000-000000000012', 'AH',      'Humidité absolue',             'g/m3',     0,      5, -200);

-- position = column order of the model input
INSERT INTO sensor_variable (sensor_id, variable_id, position)
SELECT s.id, v.id, x.position
FROM (VALUES
  ('JENA-01', 'p', 0), ('JENA-01', 'T', 1), ('JENA-01', 'RH', 2),
  ('JENA-01', 'wv', 3), ('JENA-01', 'sh', 4), ('JENA-01', 'rho', 5),
  ('AIRQ-01', 'CO', 0), ('AIRQ-01', 'PT08.S1', 1), ('AIRQ-01', 'C6H6', 2), ('AIRQ-01', 'NOx', 3),
  ('AIRQ-01', 'NO2', 4), ('AIRQ-01', 'T', 5), ('AIRQ-01', 'RH', 6), ('AIRQ-01', 'AH', 7)
) AS x(sensor_code, variable_code, position)
JOIN sensor s ON s.code = x.sensor_code
JOIN variable v ON v.code = x.variable_code;
