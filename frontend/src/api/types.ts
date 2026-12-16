import type { components as AlertComponents } from './generated/alert'
import type { components as GatewayComponents } from './generated/gateway'
import type { components as ObservationComponents } from './generated/observation'
import type { components as PredictionComponents } from './generated/prediction'

type AlertSchemas = AlertComponents['schemas']
type GatewaySchemas = GatewayComponents['schemas']
type ObservationSchemas = ObservationComponents['schemas']
type PredictionSchemas = PredictionComponents['schemas']

export type ErrorResponse = AlertSchemas['ErrorResponse']

export type SensorDto = ObservationSchemas['SensorDto']
export type VariableDto = ObservationSchemas['VariableDto']
export type MeasurementResponse = ObservationSchemas['MeasurementResponse']
export type MeasurementValue = ObservationSchemas['MeasurementValue']
export type TrendResponse = ObservationSchemas['TrendResponse']
export type TrendPoint = ObservationSchemas['TrendPoint']
export type ImportJobResponse = ObservationSchemas['ImportJobResponse']

export type ModelInfo = PredictionSchemas['ModelInfo']
export type PredictionResponse = PredictionSchemas['PredictionResponse']
export type PredictedValueDto = PredictionSchemas['PredictedValueDto']
export type PredictionCreateRequest = PredictionSchemas['PredictionCreateRequest']
export type EvaluationResponse = PredictionSchemas['EvaluationResponse']
export type ScheduleDto = PredictionSchemas['ScheduleDto']

export type AlertResponse = AlertSchemas['AlertResponse']
export type AlertRuleRequest = AlertSchemas['AlertRuleRequest']
export type AlertRuleResponse = AlertSchemas['AlertRuleResponse']
export type AcknowledgeRequest = AlertSchemas['AcknowledgeRequest']
export type StatusChangeDto = AlertSchemas['StatusChangeDto']
export type ActivityEvent = AlertSchemas['ActivityEvent']

export type PlatformOverview = GatewaySchemas['PlatformOverview']
export type ComponentStatus = GatewaySchemas['ComponentStatus']
export type KafkaTopicFlow = GatewaySchemas['KafkaTopicFlow']
export type Resilience = GatewaySchemas['Resilience']
export type TraceSummary = GatewaySchemas['TraceSummary']
export type TraceSpan = GatewaySchemas['TraceSpan']

export type ModelType = 'GRU' | 'TRANSFORMER' | 'TRANSFORMER_MT'
export type AlertType = 'THRESHOLD' | 'EARLY_WARNING' | 'OUTLIER' | 'MODEL_DRIFT'
export type AlertStatus = 'OPEN' | 'ACKNOWLEDGED' | 'RESOLVED'
export type Severity = 'INFO' | 'WARNING' | 'CRITICAL'
