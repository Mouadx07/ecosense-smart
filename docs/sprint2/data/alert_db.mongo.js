// environment-alert-service : MongoDB 7 -- collections et index
db.createCollection("alert_rules");
db.alert_rules.createIndex({ sensorId: 1, variableCode: 1, enabled: 1 });

db.createCollection("alerts");
db.alerts.createIndex({ status: 1, raisedAt: -1 });
db.alerts.createIndex({ sensorId: 1, eventTime: -1 });

db.createCollection("forecast_snapshots");
db.forecast_snapshots.createIndex(
  { sensorId: 1, variableCode: 1, targetTime: 1, horizonHours: 1 }, { unique: true });
// suppression automatique 2 jours après l'instant prévu
db.forecast_snapshots.createIndex({ targetTime: 1 }, { expireAfterSeconds: 172800 });

db.createCollection("processed_events");
db.processed_events.createIndex({ processedAt: 1 }, { expireAfterSeconds: 604800 });

db.createCollection("residual_points");
db.residual_points.createIndex({ sensorId: 1, variableCode: 1, modelType: 1, time: -1 });
// résidus +1 h conservés 30 jours pour le suivi de dérive (fenêtre glissante de 72 h)
db.residual_points.createIndex({ time: 1 }, { expireAfterSeconds: 2592000 });
